package dev.mobilesdklab.feedback

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

internal const val FEEDBACK_COMMENT_TAG = "feedback-comment"

/** The SDK adapter receives attempts on the main thread and completes each on that thread. */
@Composable
internal fun FeedbackForm(
    interaction: FeedbackInteraction,
    onSubmit: (SubmissionAttempt) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state = interaction.state
    if (state == FeedbackState.Closed) return

    val pending = state == FeedbackState.Pending
    val failed = state == FeedbackState.Failed
    val succeeded = state == FeedbackState.Succeeded
    val editable = interaction.isEditable
    LaunchedEffect(interaction, interaction.retryBlocked, state) {
        if (failed && interaction.retryBlocked) {
            while (interaction.retryBlocked) {
                val remaining = interaction.retryWaitMillis() ?: break
                delay(remaining)
                interaction.refreshRetry()
            }
        }
    }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    var field by remember(interaction) { mutableStateOf(TextFieldValue(interaction.comment)) }
    var limitExceeded by remember(interaction) { mutableStateOf(false) }
    val count = interaction.commentCount

    BackHandler { interaction.close() }

    Column(
        modifier = modifier.imePadding().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.feedback_title), style = MaterialTheme.typography.headlineSmall)

        if (succeeded) {
            FeedbackStatus(R.string.feedback_success)
        } else {
            Text(stringResource(R.string.feedback_rating))
            Column(Modifier.selectableGroup()) {
                for (value in 1..5) {
                    val selected = interaction.rating == value
                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .selectable(selected, enabled = editable, role = Role.RadioButton) {
                                interaction.selectRating(value)
                            },
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = selected, onClick = null, enabled = editable)
                        Text(stringResource(R.string.feedback_rating_value, value))
                    }
                }
            }

            OutlinedTextField(
                value = field,
                onValueChange = { proposed ->
                    if (editable) {
                        if (proposed.text == interaction.comment) {
                            field = proposed
                        } else if (interaction.updateComment(proposed.text)) {
                            field = proposed
                            limitExceeded = false
                        } else {
                            limitExceeded = true
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().testTag(FEEDBACK_COMMENT_TAG),
                enabled = editable,
                maxLines = 4,
                isError = limitExceeded,
                label = { Text(stringResource(R.string.feedback_comment)) },
                supportingText = {
                    Column {
                        Text(stringResource(R.string.feedback_count, count, COMMENT_LIMIT))
                        if (limitExceeded) FeedbackStatus(R.string.feedback_comment_limit)
                    }
                },
            )

            if (pending) {
                FeedbackStatus(R.string.feedback_pending)
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            if (failed) {
                FeedbackStatus(when (interaction.httpFailure) {
                    null -> R.string.feedback_error
                    HttpFeedbackStatus.Rejected -> R.string.feedback_http_rejected
                    HttpFeedbackStatus.Unauthorized -> R.string.feedback_http_unauthorized
                    HttpFeedbackStatus.RateLimited -> when {
                        !interaction.retryBlocked -> R.string.feedback_http_rate_ready
                        interaction.retryWaitMillis() == null -> R.string.feedback_http_rate_unavailable
                        else -> R.string.feedback_http_rate_wait
                    }
                    HttpFeedbackStatus.ServerError -> R.string.feedback_http_server_error
                    HttpFeedbackStatus.Uncertain -> R.string.feedback_http_uncertain
                    HttpFeedbackStatus.Accepted -> R.string.feedback_error
                })
                if (interaction.draftLocked) FeedbackStatus(R.string.feedback_http_draft_locked)
            }

            Button(
                onClick = {
                    interaction.submit()?.let { attempt ->
                        focusManager.clearFocus()
                        keyboardController?.hide()
                        onSubmit(attempt)
                    }
                },
                enabled = !pending && !interaction.retryBlocked && interaction.rating != null,
            ) {
                Text(stringResource(if (failed) R.string.feedback_retry else R.string.feedback_submit))
            }
        }

        TextButton(onClick = { interaction.close() }, enabled = !pending) {
            Text(stringResource(R.string.feedback_close))
        }
    }
}

@Composable
private fun FeedbackStatus(message: Int) {
    Text(
        text = stringResource(message),
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}
