package dev.mobilesdklab.host

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.mobilesdklab.feedback.FeedbackContent
import dev.mobilesdklab.feedback.FeedbackDelay
import dev.mobilesdklab.feedback.FeedbackInteraction
import dev.mobilesdklab.feedback.SimulationPreset
import dev.mobilesdklab.feedback.FeedbackResult
import dev.mobilesdklab.feedback.FeedbackScenario
import dev.mobilesdklab.feedback.FeedbackSdk

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    FeedbackHost(Modifier.systemBarsPadding().displayCutoutPadding())
                }
            }
        }
    }
}

@Composable
private fun FeedbackHost(modifier: Modifier = Modifier) {
    val sdk = remember { FeedbackSdk() }
    val http = remember { HttpDemo() }
    DisposableEffect(http) { onDispose { http.close() } }
    var httpEnabled by remember { mutableStateOf(false) }
    var fixture by remember { mutableStateOf(HttpFixture.Success) }
    var interaction by remember { mutableStateOf<FeedbackInteraction?>(null) }
    var setup by remember { mutableStateOf(FeedbackScenario()) }
    var diagnostics by remember { mutableStateOf<PlaygroundDiagnostics?>(null) }
    var lastResult by remember { mutableStateOf<FeedbackResult?>(null) }
    var resultCount by remember { mutableIntStateOf(0) }

    val current = interaction
    if (current != null) {
        Column(modifier.fillMaxSize()) {
            DiagnosticsPanel(diagnostics, onClear = null, modifier = Modifier.padding(horizontal = 24.dp))
            FeedbackContent(current, modifier = Modifier.weight(1f))
        }
        return
    }

    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(stringResource(R.string.playground_title), style = MaterialTheme.typography.headlineSmall)
        val endpoint = if (httpEnabled) http.endpoint(fixture) else null
        Button(enabled = !httpEnabled || endpoint != null, onClick = {
            val session = PlaygroundDiagnostics()
            val onResult: (FeedbackResult) -> Unit = { result ->
                session.record(result)
                lastResult = result
                resultCount++
                interaction = null
            }
            val opened = if (endpoint == null) sdk.open(setup, session::record, onResult)
                else sdk.open(endpoint, session::record, onResult)
            opened?.let {
                lastResult = null
                diagnostics = session
                interaction = opened
            }
        }) {
            Text(stringResource(R.string.open_feedback))
        }

        lastResult?.let { outcome ->
            Text(stringResource(R.string.latest_outcome, resultLabel(outcome)))
        }
        Text(stringResource(R.string.result_count, resultCount))
        DiagnosticsPanel(diagnostics, onClear = { diagnostics = null })

        if (http.available) {
            Text(stringResource(R.string.transport), style = MaterialTheme.typography.titleMedium)
            ScenarioOptions(listOf(false, true), httpEnabled, {
                httpEnabled = it
                if (it) http.start()
            }) { if (it) R.string.transport_http else R.string.transport_local }
        }
        if (httpEnabled) {
            if (endpoint == null) Text(stringResource(if (http.failed) R.string.http_start_failed else R.string.http_starting))
            Text(stringResource(R.string.http_fixture), style = MaterialTheme.typography.titleMedium)
            ScenarioOptions(HttpFixture.entries, fixture, { fixture = it }) { it.label }
            return@Column
        }
        Text(stringResource(R.string.simulation_mode), style = MaterialTheme.typography.titleMedium)
        ScenarioOptions(SimulationPreset.entries, setup.preset, { setup = setup.copy(preset = it) }) {
            when (it) {
                SimulationPreset.Success -> R.string.preset_success
                SimulationPreset.AlwaysFail -> R.string.preset_always_fail
                SimulationPreset.FailOnceThenSucceed -> R.string.preset_fail_once
            }
        }
        Text(stringResource(R.string.simulation_delay), style = MaterialTheme.typography.titleMedium)
        ScenarioOptions(FeedbackDelay.entries, setup.delay, { setup = setup.copy(delay = it) }) {
            when (it) {
                FeedbackDelay.Short -> R.string.delay_short
                FeedbackDelay.Standard -> R.string.delay_standard
                FeedbackDelay.Extended -> R.string.delay_extended
            }
        }
    }
}

@Composable
private fun <T> ScenarioOptions(options: List<T>, selected: T, select: (T) -> Unit, label: (T) -> Int) {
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
