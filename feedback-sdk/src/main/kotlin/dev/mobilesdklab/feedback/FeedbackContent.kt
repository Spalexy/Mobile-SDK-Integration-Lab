package dev.mobilesdklab.feedback

import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier

/** Local submission behavior for the demo. The preset is fixed for each interaction. */
enum class FeedbackPreset {
    Success,
    FailOnceThenSucceed,
}

/** Presents an open interaction. Remove this content when the result callback fires. */
@Composable
fun FeedbackContent(
    interaction: FeedbackInteraction,
    modifier: Modifier = Modifier,
    preset: FeedbackPreset = FeedbackPreset.Success,
) {
    val endpoint = interaction.endpoint
    val simulator = remember(interaction) { if (endpoint == null) interaction.bindSimulator(preset) else null }
    val main = remember { Handler(Looper.getMainLooper()) }
    FeedbackForm(
        interaction = interaction,
        onSubmit = { attempt ->
            if (endpoint == null) {
                checkNotNull(simulator).submit(attempt, interaction::complete)
            } else {
                LoopbackFeedback.submit(endpoint, attempt) { result ->
                    main.post { interaction.completeHttp(attempt, result) }
                }
            }
        },
        modifier = modifier,
    )
}
