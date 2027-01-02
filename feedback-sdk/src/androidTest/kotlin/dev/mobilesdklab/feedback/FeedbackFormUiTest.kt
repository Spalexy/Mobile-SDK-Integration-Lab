package dev.mobilesdklab.feedback

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.AnnotatedString
import androidx.test.espresso.Espresso.pressBack
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class FeedbackFormUiTest {
    @get:Rule
    val compose = createComposeRule()

    private val results = mutableListOf<FeedbackResult>()
    private val interaction = checkNotNull(FeedbackSdk().open { results.add(it) })
    private val attempts = mutableListOf<SubmissionAttempt>()
    private val clipboard = InMemoryClipboardManager()
    private val setClipboard: (String) -> Unit = { clipboard.setText(AnnotatedString(it)) }

    @Test
    fun changedRatingSubmitsOnceAndBackKeepsPendingFormOpen() {
        showForm()
        compose.onNodeWithText("1 out of 5").performClick()
        compose.onNodeWithText("5 out of 5").performClick().assertIsSelected()
        val draft = "Pending draft"
        comment().performTextInput(draft)
        val submit = compose.onNodeWithText("Submit")
        submit.performScrollTo().performClick()
        submit.assertIsNotEnabled().performClick()
        compose.onNodeWithText("Close").assertIsNotEnabled()
        comment()
            .assertIsDisplayed()
            .assertIsNotEnabled()
            .assertTextContains(draft)
            .assert(SemanticsMatcher.keyNotDefined(SemanticsActions.SetText))
        pressBack()
        compose.onNodeWithText("Sending feedback…").assertIsDisplayed()
        comment().assertTextContains(draft)
        compose.runOnIdle {
            val attempt = attempts.single()
            assertEquals(5, attempt.rating)
            assertEquals(draft, attempt.comment)
            assertEquals(emptyList<FeedbackResult>(), results)
            interaction.complete(attempt, succeeded = true)
        }
        compose.onNodeWithText("Feedback sent.").assertIsDisplayed()
        compose.onNodeWithText("Close").performClick()
        compose.runOnIdle { assertEquals(listOf(FeedbackResult.Submitted), results) }
    }

    @Test
    fun commentWithoutRatingCannotSubmitAndBackCancelsWithoutAttempt() {
        showForm(selectRating = false)
        comment().performTextInput("Demo")
        compose.onNodeWithText("Submit").assertIsNotEnabled()
        // The first Back can dismiss the keyboard before the form gets Back.
        pressBack()
        if (compose.runOnIdle { results.isEmpty() }) pressBack()
        compose.runOnIdle {
            assertEquals(0, attempts.size)
            assertEquals(listOf(FeedbackResult.Cancelled), results)
        }
    }

    @Test
    fun retryUsesEditedCommentAndDeliversOnlySuccessOnClose() {
        showForm()
        compose.onNodeWithText("2 out of 5").performClick()
        comment().performTextInput("Demo A")
        compose.onNodeWithText("Submit").performClick()
        compose.runOnIdle { interaction.complete(attempts.single(), succeeded = false) }
        compose.onNodeWithText("2 out of 5").assertIsSelected()
        comment().assertTextContains("Demo A").performTextReplacement("Demo B")
        compose.onNodeWithText("Retry").performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(listOf(2, 2), attempts.map { it.rating })
            assertEquals(listOf("Demo A", "Demo B"), attempts.map { it.comment })
            assertEquals(emptyList<FeedbackResult>(), results)
            interaction.complete(attempts.last(), succeeded = true)
        }
        compose.onNodeWithText("Close").performClick()
        compose.runOnIdle { assertEquals(listOf(FeedbackResult.Submitted), results) }
    }

    @Test
    fun compositeEmojiFitsAtLimitAndNextEditIsRejected() {
        showForm()
        val letters = "a".repeat(999)
        val emoji = "👩🏽‍💻"
        comment().performTextInput(letters)
        compose.onNodeWithText("999 of 1000 characters").assertExists()
        compose.onNodeWithText("Submit").assertIsEnabled()

        paste(emoji)
        compose.onNodeWithText("1000 of 1000 characters").assertExists()
        comment().assertTextContains(letters + emoji)
        compose.onNodeWithText("Submit").assertIsEnabled()

        comment().performTextInput("b")
        compose.onNodeWithText("This edit would exceed the character limit.").assertExists()
        comment().assertTextContains(letters + emoji)
        // The focused comment and its limit message can put Submit below the visible form.
        compose.onNodeWithText("Submit")
            .performScrollTo()
            .assertIsDisplayed()
            .assertIsEnabled()
            .performTouchInput { click() }
        compose.runOnIdle {
            assertEquals("Tapping the visible Submit starts one attempt", 1, attempts.size)
            assertEquals(FeedbackState.Pending, interaction.state)
            assertEquals(4, attempts.single().rating)
            assertEquals(letters + emoji, attempts.single().comment)
        }
    }

    @Test
    fun oversizedPasteIsRejectedAndRetryUsesAcceptedPaste() {
        showForm()
        compose.onNodeWithText("Submit").performClick()
        compose.runOnIdle {
            val attempt = attempts.single()
            assertEquals("", attempt.comment)
            interaction.complete(attempt, succeeded = false)
        }
        compose.onNodeWithText("Could not send feedback. You can edit it or try again.")
            .assertIsDisplayed()
        comment().performClick()

        paste("e\u0301".repeat(1_001))
        compose.onNodeWithText("0 of 1000 characters").assertExists()
        compose.onNodeWithText("This edit would exceed the character limit.").assertExists()

        val accepted = "e\u0301".repeat(1_000)
        paste(accepted)
        compose.onNodeWithText("1000 of 1000 characters").assertExists()
        compose.onNodeWithText("Retry").performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(2, attempts.size)
            assertEquals("", attempts.first().comment)
            assertEquals(accepted, attempts.last().comment)
        }
    }

    private fun showForm(selectRating: Boolean = true) {
        compose.setContent {
            @Suppress("DEPRECATION")
            CompositionLocalProvider(LocalClipboardManager provides clipboard) {
                MaterialTheme {
                    FeedbackForm(interaction, onSubmit = { attempts.add(it) })
                }
            }
        }
        if (selectRating) compose.onNodeWithText("4 out of 5").performClick()
    }

    private fun paste(value: String) {
        compose.runOnIdle { setClipboard(value) }
        comment().performSemanticsAction(SemanticsActions.PasteText)
    }

    private fun comment() = compose.onNodeWithTag(FEEDBACK_COMMENT_TAG)

    private class InMemoryClipboardManager : ClipboardManager {
        private var text: AnnotatedString? = null

        override fun setText(annotatedString: AnnotatedString) {
            text = annotatedString
        }

        override fun getText(): AnnotatedString? = text

        override fun hasText(): Boolean = text != null
    }
}
