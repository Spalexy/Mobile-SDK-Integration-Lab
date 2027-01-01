package dev.mobilesdklab.host

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.espresso.Espresso.pressBack
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class PlaygroundTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun delayedSuccessBlocksDuplicateSubmitAndBackUntilOneResultOnClose() {
        text("Always succeed").assertIsSelected()
        text("1 s").assertIsSelected()
        tap("5 s")
        openForm()
        text("5 s").assertDoesNotExist()
        tap("5 out of 5")
        tap("Submit")
        text("State: Pending").assertIsDisplayed()
        text("Attempts: 1 · Callbacks: 0").assertIsDisplayed()
        text("Submit").assertIsNotEnabled().performClick()
        text("Close").assertIsNotEnabled()
        pressBack()
        text("Sending feedback…").assertExists()
        await("Feedback sent.")
        text("Attempts: 1 · Callbacks: 0").assertIsDisplayed()
        tap("Close")
        assertResult("Submitted", 1, 1)
        tap("Show timeline")
        for (entry in listOf(
            "1. Interaction opened", "2. State: Editing", "3. State: Pending",
            "4. Attempt 1 started", "5. Attempt 1 succeeded", "6. State: Succeeded",
            "7. State: Closed", "8. Form closed", "9. Host received Submitted",
        )) {
            text(entry).assertExists()
        }
    }

    @Test
    fun alwaysFailFailsBothAttemptsThenReportsFailureOnce() {
        tap("Always fail")
        tap("250 ms")
        openForm()
        tap("2 out of 5")
        tap("Submit")
        await("Retry")
        tap("Retry")
        await("State: Failed")
        text("Attempts: 2 · Callbacks: 0").assertIsDisplayed()
        tap("Close")
        assertResult("Failed", 1, 2)
        tap("Show timeline")
        text("5. Attempt 1 failed").assertExists()
        text("9. Attempt 2 failed").assertExists()
    }

    @Test
    fun failOnceReplayResetsScenarioAndClearKeepsOutcomeAndHostCount() {
        tap("Fail once, then succeed")
        tap("250 ms")
        val expectedTimeline = arrayOf(
            "1. Interaction opened", "2. State: Editing", "3. State: Pending",
            "4. Attempt 1 started", "5. Attempt 1 failed", "6. State: Failed",
            "7. State: Pending", "8. Attempt 2 started", "9. Attempt 2 succeeded",
            "10. State: Succeeded", "11. State: Closed", "12. Form closed",
            "13. Host received Submitted",
        )
        for (count in 1..2) {
            openForm()
            text("Latest outcome: Submitted").assertDoesNotExist()
            text("Attempts: 0 · Callbacks: 0").assertIsDisplayed()
            text("State: Editing").assertIsDisplayed()
            assertBlankForm()
            tap("3 out of 5")
            if (count == 1) compose.onNode(hasSetTextAction()).performTextInput("Synthetic draft")
            tap("Submit")
            await("Retry")
            text("State: Failed").assertIsDisplayed()
            text("Attempts: 1 · Callbacks: 0").assertIsDisplayed()
            tap("Retry")
            await("Feedback sent.")
            text("State: Succeeded").assertIsDisplayed()
            text("Attempts: 2 · Callbacks: 0").assertIsDisplayed()
            tap("Close")
            assertResult("Submitted", count, 2)
            text("State: Closed").assertIsDisplayed()
            tap("Show timeline")
            assertTimeline(*expectedTimeline)
            compose.onNodeWithText("Synthetic draft", substring = true).assertDoesNotExist()
        }
        text("Results received: 2").assertIsDisplayed()
        text("Latest outcome: Submitted").assertIsDisplayed()
        tap("Clear diagnostics")
        text("Attempts: 0 · Callbacks: 0").assertIsDisplayed()
        text("Show timeline").assertDoesNotExist()
        text("Hide timeline").assertDoesNotExist()
        text("Clear diagnostics").assertDoesNotExist()
        text("State:", substring = true).assertDoesNotExist()
        text("Interaction opened", substring = true).assertDoesNotExist()
        text("Host received", substring = true).assertDoesNotExist()
        text("Latest outcome: Submitted").assertIsDisplayed()
        text("Results received: 2").assertIsDisplayed()
        text("Fail once, then succeed").assertIsSelected()
        text("250 ms").assertIsSelected()

        openForm()
        text("Latest outcome: Submitted").assertDoesNotExist()
        text("Attempts: 0 · Callbacks: 0").assertIsDisplayed()
        text("State: Editing").assertIsDisplayed()
        assertBlankForm()
        text("Show timeline").assertExists()
        text("Hide timeline").assertDoesNotExist()
        text("Clear diagnostics").assertDoesNotExist()
        text("Show timeline").performClick()
        assertTimeline("1. Interaction opened", "2. State: Editing")
        compose.onNodeWithText("Synthetic draft", substring = true).assertDoesNotExist()
    }

    @Test
    fun backBeforeSubmitReportsCancellationWithoutAttempt() {
        openForm()
        text("Submit").assertIsNotEnabled()
        pressBack()
        assertResult("Cancelled", 1, 0)
        tap("Show timeline")
        text("5. Host received Cancelled").assertExists()
    }

    private fun openForm() = tap("Open feedback")

    private fun text(value: String, substring: Boolean = false) =
        compose.onNodeWithText(value, substring = substring)

    private fun tap(value: String) = text(value).performScrollTo().performClick()

    private fun await(value: String) {
        compose.waitUntil(12_000) { compose.onAllNodesWithText(value).fetchSemanticsNodes().size == 1 }
    }

    private fun assertBlankForm() {
        text("0 of 1000 characters").assertExists()
        text("Submit").assertIsNotEnabled()
        for (value in 1..5) text("$value out of 5").assertIsNotSelected()
    }

    private fun assertTimeline(vararg expected: String) {
        val actual = compose.onAllNodes(TIMELINE_ENTRY)
            .fetchSemanticsNodes()
            .map { node ->
                node.config.getOrNull(SemanticsProperties.Text)
                    .orEmpty()
                    .joinToString(separator = "") { it.text }
            }
        assertEquals(expected.toList(), actual)
    }

    private fun assertResult(result: String, hostCount: Int, attempts: Int) {
        text("Latest outcome: $result").assertIsDisplayed()
        text("Results received: $hostCount").assertIsDisplayed()
        text("Attempts: $attempts · Callbacks: 1").assertIsDisplayed()
    }

    private companion object {
        val TIMELINE_ENTRY = SemanticsMatcher("timeline entry") { node ->
            node.config.getOrNull(SemanticsProperties.Text)
                ?.any { it.text.matches(Regex("""^\d+\. .+""")) } == true
        }
    }
}
