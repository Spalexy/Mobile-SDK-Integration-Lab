package dev.mobilesdklab.feedback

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
    val simulator = remember(interaction) {
        val profile = when (preset) {
            FeedbackPreset.Success -> LocalFeedbackProfile.Success
            FeedbackPreset.FailOnceThenSucceed -> LocalFeedbackProfile.FailOnceThenSucceed
        }
        LocalFeedbackSimulator(profile)
    }
    FeedbackForm(
        interaction = interaction,
        onSubmit = { simulator.submit(it, interaction::complete) },
        modifier = modifier,
    )
}
