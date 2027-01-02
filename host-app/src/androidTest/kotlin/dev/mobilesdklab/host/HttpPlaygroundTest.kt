package dev.mobilesdklab.host

import android.content.pm.ApplicationInfo
import android.os.Build
import android.os.SystemClock
import android.security.NetworkSecurityPolicy
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.performTextInput
import androidx.test.espresso.Espresso.pressBack
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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
    fun nonJsonWhitespaceReceiptKeepsPayloadLockedUntilRetryAndClose() {
        assumeTrue(Build.VERSION.SDK_INT >= 24)
        tap("Loopback HTTP (debug)")
        tap("Invalid whitespace receipt after record")
        await("Starting the loopback server…", expected = 0)
        tap("Open feedback")
        tap("5 out of 5")
        compose.onNode(hasSetTextAction()).performTextInput("Synthetic locked")
        tap("Submit")
        await("Delivery could not be confirmed.")
        compose.onNodeWithText("5 out of 5").assertIsNotEnabled()
        compose.onNodeWithText("Synthetic locked").assertIsNotEnabled()
        compose.onNodeWithText("Attempts: 1 · Callbacks: 0").assertIsDisplayed()
        compose.onNodeWithText("Latest outcome: Submitted").assertDoesNotExist()
        tap("Retry")
        await("Feedback sent.")
        compose.onNodeWithText("Latest outcome: Submitted").assertDoesNotExist()
        compose.onNodeWithText("Attempts: 2 · Callbacks: 0").assertIsDisplayed()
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

    @Test
    fun slowSuccessShowsPendingAndReturnsOneOutcomeOnClose() {
        openFixture("Slow success (1.5 seconds)")
        tap("Submit")
        await("Sending feedback…")
        compose.onNodeWithText("Attempts: 1 · Callbacks: 0").assertIsDisplayed()
        await("Feedback sent.")
        compose.onNodeWithText("Attempts: 1 · Callbacks: 0").assertIsDisplayed()
        tap("Close")
        compose.onNodeWithText("Latest outcome: Submitted").assertIsDisplayed()
        compose.onNodeWithText("Attempts: 1 · Callbacks: 1").assertIsDisplayed()
    }

    @Test
    fun definitiveHttpFailuresKeepDraftEditableAndReportFailureOnce() {
        val fixtures = mapOf(
            "400 Bad request" to "HTTP 400. Edit your feedback or retry.",
            "401 Unauthorized" to "HTTP 401. The demo server rejected authorization.",
            "500 Server error" to "HTTP 500. The demo server rejected the submission.",
        )
        for ((index, entry) in fixtures.entries.withIndex()) {
            val (fixture, error) = entry
            openFixture(fixture)
            compose.onNode(hasSetTextAction()).performTextInput("Synthetic initial")
            tap("Submit")
            awaitFailure(fixture, error)
            compose.onNode(hasSetTextAction()).assertTextContains("Synthetic initial")
                .performTextReplacement("Synthetic edited")
            tap("Retry")
            awaitFailure(fixture, error)
            compose.onNode(hasSetTextAction()).assertTextContains("Synthetic edited")
            tap("Close")
            compose.onNodeWithText("Latest outcome: Failed").assertIsDisplayed()
            compose.onNodeWithText("Results received: ${index + 1}").assertIsDisplayed()
            // The playground is scrollable; verify the exact diagnostic is reachable
            // even when the viewport is still settling after closing the form.
            compose.onNodeWithText("Attempts: 2 · Callbacks: 1").performScrollTo().assertIsDisplayed()
        }
    }

    @Test
    fun rateLimitRequiresWaitingAndManualRetry() {
        openFixture("429 Rate limited once")
        val submittedAt = SystemClock.elapsedRealtime()
        tap("Submit")
        await("HTTP 429. Retry will be available after the server wait.")
        compose.onNodeWithText("Retry").assertIsNotEnabled()
        await("HTTP 429. You can now retry.")
        assertTrue(SystemClock.elapsedRealtime() - submittedAt >= 2_000)
        compose.onNodeWithText("Attempts: 1 · Callbacks: 0").assertIsDisplayed()
        compose.onNodeWithText("Retry").assertIsEnabled()
        tap("Retry")
        await("Feedback sent.")
        tap("Close")
        compose.onNodeWithText("Attempts: 2 · Callbacks: 1").assertIsDisplayed()
    }

    @Test
    fun disconnectReplaysAndTimelineOmitsSyntheticDraft() {
        openFixture("Connection lost after record")
        val marker = "SyntheticStageFourMarker917"
        compose.onNode(hasSetTextAction()).performTextInput(marker)
        tap("Submit")
        await("Delivery could not be confirmed.")
        compose.onNodeWithText(marker).assertIsNotEnabled()
        tap("Retry")
        await("Feedback sent.")
        tap("Close")
        tap("Show timeline")
        compose.onNodeWithText("9. Attempt 2 succeeded").assertExists()
        compose.onNodeWithText(marker, substring = true).assertDoesNotExist()
        compose.onNodeWithText("Attempts: 2 · Callbacks: 1").assertExists()
    }

    @Test
    fun cleartextPolicyAllowsOnlyConfiguredLoopbackWithoutSendingExternalTraffic() {
        assumeTrue(Build.VERSION.SDK_INT >= 24)
        val policy = NetworkSecurityPolicy.getInstance()
        assertTrue(policy.isCleartextTrafficPermitted("127.0.0.1"))
        assertFalse(policy.isCleartextTrafficPermitted("192.0.2.1"))
        assertFalse(policy.isCleartextTrafficPermitted("example.invalid"))
        assertFalse(policy.isCleartextTrafficPermitted)
    }

    @Test
    fun buildsWithoutHttpCapabilityOfferWorkingLocalFallback() {
        val debug = compose.activity.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
        assumeTrue(Build.VERSION.SDK_INT == 23 || !debug)
        compose.onNodeWithText("Loopback HTTP (debug)").assertDoesNotExist()
        tap("Always succeed")
        tap("Open feedback")
        tap("5 out of 5")
        tap("Submit")
        await("Feedback sent.")
        tap("Close")
        compose.onNodeWithText("Latest outcome: Submitted").assertIsDisplayed()
    }

    private fun openFixture(fixture: String) {
        assumeTrue(Build.VERSION.SDK_INT >= 24)
        tap("Loopback HTTP (debug)")
        tap(fixture)
        compose.onNodeWithText(fixture).assertIsSelected()
        await("Starting the loopback server…", expected = 0)
        tap("Open feedback")
        tap("5 out of 5")
    }

    private fun awaitFailure(fixture: String, text: String) {
        try {
            await(text)
        } catch (error: androidx.compose.ui.test.ComposeTimeoutException) {
            throw AssertionError("$fixture expected failure message: $text", error)
        }
    }

    private fun tap(text: String) = compose.onNodeWithText(text).performScrollTo().performClick()

    private fun await(text: String, expected: Int = 1) {
        compose.waitUntil(10_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().size == expected }
    }
}
