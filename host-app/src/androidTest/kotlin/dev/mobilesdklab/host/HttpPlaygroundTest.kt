package dev.mobilesdklab.host

import android.os.Build
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.performTextInput
import androidx.test.espresso.Espresso.pressBack
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

class HttpPlaygroundTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun invalidReceiptKeepsDraftAndReplayReportsOneResult() {
        assumeTrue(Build.VERSION.SDK_INT >= 24)
        tap("Loopback HTTP (debug)")
        tap("Invalid JSON after record")
        await("Starting the loopback server…", expected = 0)
        tap("Open feedback")
        tap("5 out of 5")
        tap("Submit")
        await("Delivery could not be confirmed.")
        compose.onNodeWithText("5 out of 5").assertIsNotEnabled()
        compose.onNodeWithText("Attempts: 1 · Callbacks: 0").assertIsDisplayed()
        tap("Retry")
        await("Feedback sent.")
        tap("Close")
        compose.onNodeWithText("Latest outcome: Submitted").assertIsDisplayed()
        compose.onNodeWithText("Results received: 1").assertIsDisplayed()
        compose.onNodeWithText("Attempts: 2 · Callbacks: 1").assertIsDisplayed()
    }

    @Test
    fun pendingTimeoutBlocksDuplicateTapAndBackThenRetriesSameDraft() {
        assumeTrue(Build.VERSION.SDK_INT >= 24)
        tap("Loopback HTTP (debug)")
        tap("Timeout after record")
        await("Starting the loopback server…", expected = 0)
        tap("Open feedback")
        tap("4 out of 5")
        compose.onNode(hasSetTextAction()).performTextInput("Synthetic timeout")
        tap("Submit")
        await("Sending feedback…")
        compose.onNodeWithText("Submit").assertIsNotEnabled().performClick()
        pressBack()
        compose.onNodeWithText("Attempts: 1 · Callbacks: 0").assertIsDisplayed()
        await("Delivery could not be confirmed.")
        compose.onNodeWithText("Synthetic timeout").assertIsNotEnabled()
        tap("Retry")
        await("Feedback sent.")
        tap("Close")
        compose.onNodeWithText("Results received: 1").assertIsDisplayed()
        compose.onNodeWithText("Attempts: 2 · Callbacks: 1").assertIsDisplayed()
    }

    private fun tap(text: String) = compose.onNodeWithText(text).performScrollTo().performClick()

    private fun await(text: String, expected: Int = 1) {
        compose.waitUntil(10_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().size == expected }
    }
}
