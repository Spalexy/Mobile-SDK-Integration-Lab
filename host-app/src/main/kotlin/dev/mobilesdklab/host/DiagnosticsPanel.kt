package dev.mobilesdklab.host

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.mobilesdklab.feedback.FeedbackDiagnostic
import dev.mobilesdklab.feedback.FeedbackResult
import dev.mobilesdklab.feedback.FeedbackState

@Composable
internal fun DiagnosticsPanel(
    diagnostics: PlaygroundDiagnostics?,
    onClear: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val summary = diagnostics?.summary ?: PlaygroundDiagnostics.Summary()
    var expanded by remember(diagnostics) { mutableStateOf(false) }
    Column(modifier) {
        Text(stringResource(R.string.diagnostics_counts, summary.attempts, summary.callbacks))
        val latestState = summary.entries.asReversed().firstNotNullOfOrNull {
            ((it.event as? PlaygroundDiagnostics.Event.Sdk)?.diagnostic
                as? FeedbackDiagnostic.StateChanged)?.state
        }
        if (latestState != null) Text(stringResource(R.string.diagnostics_state, stateLabel(latestState)))
        if (diagnostics != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { expanded = !expanded }) {
                    Text(stringResource(if (expanded) R.string.hide_timeline else R.string.show_timeline))
                }
                if (onClear != null) {
                    TextButton(onClick = onClear) { Text(stringResource(R.string.clear_diagnostics)) }
                }
            }
            if (expanded) {
                if (summary.dropped > 0) Text(stringResource(R.string.diagnostics_dropped, summary.dropped))
                Column(Modifier.heightIn(max = 144.dp).verticalScroll(rememberScrollState())) {
                    summary.entries.forEach { entry ->
                        Text(stringResource(R.string.diagnostics_entry, entry.sequence, eventLabel(entry.event)))
                    }
                }
            }
        }
    }
}

@Composable
private fun eventLabel(event: PlaygroundDiagnostics.Event): String = when (event) {
    is PlaygroundDiagnostics.Event.HostResult ->
        stringResource(R.string.event_result, resultLabel(event.result))
    is PlaygroundDiagnostics.Event.Sdk -> when (val diagnostic = event.diagnostic) {
        FeedbackDiagnostic.Opened -> stringResource(R.string.event_opened)
        FeedbackDiagnostic.FormClosed -> stringResource(R.string.event_closed)
        is FeedbackDiagnostic.StateChanged -> stringResource(R.string.diagnostics_state, stateLabel(diagnostic.state))
        is FeedbackDiagnostic.AttemptStarted -> stringResource(R.string.event_attempt_started, diagnostic.number)
        is FeedbackDiagnostic.AttemptCompleted -> stringResource(
            if (diagnostic.succeeded) R.string.event_attempt_succeeded else R.string.event_attempt_failed,
            diagnostic.number,
        )
    }
}

@Composable
private fun stateLabel(state: FeedbackState): String = stringResource(
    when (state) {
        FeedbackState.Editing -> R.string.state_editing
        FeedbackState.Pending -> R.string.state_pending
        FeedbackState.Failed -> R.string.state_failed
        FeedbackState.Succeeded -> R.string.state_succeeded
        FeedbackState.Closed -> R.string.state_closed
    },
)

@Composable
internal fun resultLabel(result: FeedbackResult): String = stringResource(
    when (result) {
        FeedbackResult.Submitted -> R.string.outcome_submitted
        FeedbackResult.Cancelled -> R.string.outcome_cancelled
        FeedbackResult.Failed -> R.string.outcome_failed
    },
)
