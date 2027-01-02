package dev.mobilesdklab.host

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import dev.mobilesdklab.feedback.FeedbackContent
import dev.mobilesdklab.feedback.FeedbackDelay
import dev.mobilesdklab.feedback.SimulationPreset

internal class HostUiState : ViewModel() {
    var controlsVisible by mutableStateOf(false)
}

class MainActivity : ComponentActivity() {
    private lateinit var integration: MobileIntegration
    private lateinit var ui: HostUiState

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        route(intent)
    }

    private fun route(intent: Intent) {
        if (intent.action != Intent.ACTION_VIEW) return
        val previous = integration.interaction
        integration.receiveLink(intent.dataString)
        // Only an accepted new interaction should replace this Activity's controls.
        // Rejected and duplicate links preserve the current local destination;
        // the process-wide integration state is shared but UI navigation is not.
        if (previous == null && integration.interaction != null) ui.controlsVisible = false
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val host = application as HostApplication
        host.attach(this)
        integration = host.integration
        ui = ViewModelProvider(this)[HostUiState::class.java]
        // Restored activities keep the task launch Intent but do not route it again.
        if (savedInstanceState == null) route(intent)
        enableEdgeToEdge()
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    FeedbackHost(integration, ui, Modifier.systemBarsPadding().displayCutoutPadding())
                }
            }
        }
    }

    override fun onDestroy() {
        (application as HostApplication).detach(this)
        super.onDestroy()
    }
}

@Composable
internal fun FeedbackHost(model: MobileIntegration, ui: HostUiState, modifier: Modifier = Modifier) {
    val current = model.interaction
    if (ui.controlsVisible) {
        BackHandler { ui.controlsVisible = false }
        IntegrationControls(model, onLeave = { ui.controlsVisible = false }, modifier = modifier)
        return
    }
    if (current != null) {
        // Consume the IME inset for both panes; FeedbackContent's own imePadding then
        // sees the remaining inset rather than shrinking its scroll viewport twice.
        BoxWithConstraints(modifier.fillMaxSize().imePadding()) {
            if (maxWidth >= 600.dp) {
                // A landscape/wide viewport gets two independently scrollable panes.
                // Width, not keyboard visibility, determines the layout so focus is stable.
                Row(Modifier.fillMaxSize()) {
                    ActiveFeedbackChrome(model, ui, Modifier.weight(2f).fillMaxHeight())
                    FeedbackContent(current, modifier = Modifier.weight(3f).fillMaxHeight())
                }
            } else {
                // Constrain the Host chrome before it can consume the form's viewport.
                // Diagnostics, notice and controls remain reachable within their own scroll.
                val chromeMaxHeight = maxHeight / 3
                Column(Modifier.fillMaxSize()) {
                    ActiveFeedbackChrome(model, ui, Modifier.fillMaxWidth().heightIn(max = chromeMaxHeight))
                    FeedbackContent(current, modifier = Modifier.weight(1f).fillMaxWidth())
                }
            }
        }
        return
    }

    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(stringResource(R.string.playground_title), style = MaterialTheme.typography.headlineSmall)
        val endpoint = if (model.httpEnabled) model.http.endpoint(model.fixture) else null
        Button(
            enabled = model.canEnter && (!model.httpEnabled || endpoint != null),
            onClick = { model.open(EntryOrigin.Button) },
        ) { Text(stringResource(R.string.open_feedback)) }
        model.notice?.let { Text(stringResource(it.label)) }

        model.lastResult?.let { outcome ->
            Text(stringResource(R.string.latest_outcome, resultLabel(outcome)))
        }
        Text(stringResource(R.string.result_count, model.resultCount))
        DiagnosticsPanel(model.diagnostics, onClear = model::clearDiagnostics)
        TextButton(onClick = { ui.controlsVisible = true }) {
            Text(stringResource(R.string.integration_controls))
        }

        if (model.http.available) {
            Text(stringResource(R.string.transport), style = MaterialTheme.typography.titleMedium)
            ScenarioOptions(listOf(false, true), model.httpEnabled, model::chooseTransport) { if (it) R.string.transport_http else R.string.transport_local }
        }
        if (model.httpEnabled) {
            if (endpoint == null) Text(stringResource(if (model.http.failed) R.string.http_start_failed else R.string.http_starting))
            Text(stringResource(R.string.http_fixture), style = MaterialTheme.typography.titleMedium)
            ScenarioOptions(HttpFixture.entries, model.fixture, { model.fixture = it }) { it.label }
            return@Column
        }
        Text(stringResource(R.string.simulation_mode), style = MaterialTheme.typography.titleMedium)
        ScenarioOptions(SimulationPreset.entries, model.setup.preset, { model.setup = model.setup.copy(preset = it) }) {
            when (it) {
                SimulationPreset.Success -> R.string.preset_success
                SimulationPreset.AlwaysFail -> R.string.preset_always_fail
                SimulationPreset.FailOnceThenSucceed -> R.string.preset_fail_once
            }
        }
        Text(stringResource(R.string.simulation_delay), style = MaterialTheme.typography.titleMedium)
        ScenarioOptions(FeedbackDelay.entries, model.setup.delay, { model.setup = model.setup.copy(delay = it) }) {
            when (it) {
                FeedbackDelay.Short -> R.string.delay_short
                FeedbackDelay.Standard -> R.string.delay_standard
                FeedbackDelay.Extended -> R.string.delay_extended
            }
        }
    }
}

@Composable
private fun ActiveFeedbackChrome(model: MobileIntegration, ui: HostUiState, modifier: Modifier) {
    Column(modifier.verticalScroll(rememberScrollState())) {
        DiagnosticsPanel(model.diagnostics, onClear = null, modifier = Modifier.padding(horizontal = 24.dp))
        model.notice?.let { Text(stringResource(it.label), Modifier.padding(horizontal = 24.dp)) }
        TextButton(onClick = { ui.controlsVisible = true }) {
            Text(stringResource(R.string.integration_controls))
        }
    }
}

@Composable
internal fun <T> ScenarioOptions(options: List<T>, selected: T, select: (T) -> Unit, label: (T) -> Int) {
    Column(Modifier.selectableGroup()) {
        for (option in options) {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .selectable(option == selected, role = Role.RadioButton) { select(option) },
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = option == selected, onClick = null)
                Text(stringResource(label(option)))
            }
        }
    }
}
