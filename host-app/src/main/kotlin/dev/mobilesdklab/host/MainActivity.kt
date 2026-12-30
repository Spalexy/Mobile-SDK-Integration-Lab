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
import dev.mobilesdklab.feedback.FeedbackInteraction
import dev.mobilesdklab.feedback.FeedbackPreset
import dev.mobilesdklab.feedback.FeedbackResult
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
    var interaction by remember { mutableStateOf<FeedbackInteraction?>(null) }
    var preset by remember { mutableStateOf(FeedbackPreset.Success) }
    var lastResult by remember { mutableStateOf<FeedbackResult?>(null) }
    var resultCount by remember { mutableIntStateOf(0) }

    val current = interaction
    if (current != null) {
        FeedbackContent(current, modifier = modifier, preset = preset)
        return
    }

    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineSmall)
        Button(onClick = {
            sdk.open { result ->
                lastResult = result
                resultCount++
                interaction = null
            }?.let { opened ->
                lastResult = null
                interaction = opened
            }
        }) {
            Text(stringResource(R.string.open_feedback))
        }

        lastResult?.let { outcome ->
            val label = when (outcome) {
                FeedbackResult.Submitted -> R.string.outcome_submitted
                FeedbackResult.Cancelled -> R.string.outcome_cancelled
                FeedbackResult.Failed -> R.string.outcome_failed
            }
            Text(stringResource(R.string.latest_outcome, stringResource(label)))
        }
        Text(stringResource(R.string.result_count, resultCount))

        Text(stringResource(R.string.simulation_mode), style = MaterialTheme.typography.titleMedium)
        Column(Modifier.selectableGroup()) {
            for (option in FeedbackPreset.entries) {
                val selected = preset == option
                val label = when (option) {
                    FeedbackPreset.Success -> R.string.preset_success
                    FeedbackPreset.FailOnceThenSucceed -> R.string.preset_fail_once
                }
                Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .selectable(selected, role = Role.RadioButton) { preset = option },
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = selected, onClick = null)
                    Text(stringResource(label))
                }
            }
        }
    }
}
