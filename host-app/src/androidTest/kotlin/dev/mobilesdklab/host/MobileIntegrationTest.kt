package dev.mobilesdklab.host

import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.net.Uri
import android.os.SystemClock
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Rule
import org.junit.Test

class MobileIntegrationTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @After
    fun restoreAccessFixture() = restoreSyntheticAccessForTest()

    @Test
    fun coldLinkOpensAndWarmDuplicateKeepsTheDraft() {
        ActivityScenario.launch<MainActivity>(link()).use {
            await("Feedback")
            compose.onNode(hasSetTextAction()).performTextInput("Synthetic linked draft")
            sendLink()
            await("Feedback is already open.")
            text("Synthetic linked draft").assertExists()
            tap("Close")
            text("Results received: 1").assertExists()
            sendLink("$FEEDBACK_LINK&rating=5")
            await("Unsupported feedback link.")
            text("Feedback").assertDoesNotExist()
            sendLink()
            await("Feedback")
            text("0 of 1000 characters").assertExists()
            text("Synthetic linked draft").assertDoesNotExist()
        }
    }

    @Test
    fun disablingRevokesOpenFormAndUnavailableUsesTheDefaultForBothEntries() {
        launch().use {
            tap("Open feedback")
            controls()
            tap("Feedback disabled")
            text("Feedback access revoked").assertExists()
            backFromControls()
            text("Feedback").assertDoesNotExist()
            text("Open feedback").assertIsNotEnabled()
            sendLink()
            await("Feedback is disabled.")
            text("Results received: 0").assertExists()
            controls()
            tap("Config unavailable (default enabled)")
            backFromControls()
            sendLink()
            await("Feedback")
            text("0 of 1000 characters").assertExists()
            tap("Close")
            tap("Open feedback")
            await("Feedback")
        }
    }

    @Test
    fun switchDuringPendingAndLogoutClearTheSessionAndIgnoreDelayedWork() {
        launch().use {
            tap("5 s")
            tap("Open feedback")
            tap("5 out of 5")
            compose.onNode(hasSetTextAction()).performTextInput("Synthetic private draft")
            tap("Submit")
            await("Sending feedback…")
            val pendingAt = SystemClock.elapsedRealtime()
            controls()
            tap("User B")
            text("Recorded events: 0").assertExists()
            backFromControls()
            tap("Open feedback")
            await("0 of 1000 characters")
            SystemClock.sleep((5_200 - (SystemClock.elapsedRealtime() - pendingAt)).coerceAtLeast(0))
            text("State: Editing").assertExists()
            text("Attempts: 0 · Callbacks: 0").assertExists()
            text("Synthetic private draft").assertDoesNotExist()
            controls()
            text("Recorded events: 1").assertExists()
            tap("Sign out")
            text("Recorded events: 0").assertExists()
            backFromControls()
            text("Results received: 0").assertExists()
            sendLink()
            await("Select a synthetic user first.")
            text("Open feedback").assertIsNotEnabled()
        }
    }

    @Test
    fun rotationAndBackgroundRetainDraftAndDoNotRestartPending() {
        launch().use { scenario ->
            tap("5 s")
            tap("Open feedback")
            tap("4 out of 5")
            compose.onNode(hasSetTextAction()).performTextInput("Synthetic lifecycle")
            scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
            compose.waitUntil(10_000) {
                var landscape = false
                scenario.onActivity { landscape = it.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE }
                landscape
            }
            text("Synthetic lifecycle").assertExists()
            tap("Submit")
            await("Sending feedback…")
            scenario.moveToState(Lifecycle.State.CREATED)
            scenario.moveToState(Lifecycle.State.RESUMED)
            await("Feedback sent.")
            text("Attempts: 1 · Callbacks: 0").assertExists()
            tap("Close")
            text("Results received: 1").assertExists()
        }
    }

    @Test
    fun analyticsIsOrderedAndFailureDoesNotAffectSubmission() {
        launch().use {
            tap("250 ms")
            tap("Fail once, then succeed")
            tap("Open feedback")
            tap("5 out of 5")
            compose.onNode(hasSetTextAction()).performTextInput("Synthetic analytics draft")
            tap("Submit")
            await("Retry")
            tap("Retry")
            await("Feedback sent.")
            tap("Close")
            controls()
            val events = listOf(
                "Opened from button", "Analytics attempt 1 started", "Analytics attempt 1 failed",
                "Analytics attempt 2 started", "Analytics attempt 2 succeeded", "Analytics result: Submitted",
            )
            val y = events.map { text(it).fetchSemanticsNode().positionInRoot.y }
            check(y.zipWithNext().all { (first, next) -> first < next })
            text("Recorded events: 6").assertExists()
            compose.onNodeWithText("Synthetic analytics draft", substring = true).assertDoesNotExist()
            tap("Analytics unavailable")
            backFromControls()
            tap("Always succeed")
            tap("Open feedback")
            tap("5 out of 5")
            tap("Submit")
            await("Feedback sent.")
            tap("Close")
            text("Results received: 2").assertExists()
            controls()
            text("Recorded events: 6").assertExists()
        }
    }

    private fun launch(): ActivityScenario<MainActivity> =
        ActivityScenario.launch(Intent(context, MainActivity::class.java))

    private fun link(uri: String = FEEDBACK_LINK): Intent =
        Intent(Intent.ACTION_VIEW, Uri.parse(uri)).setPackage(context.packageName)

    private fun sendLink(uri: String = FEEDBACK_LINK) {
        context.startActivity(link(uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun controls() = tap("Integration controls")
    private fun backFromControls() = tap("Return to feedback")
    private fun text(value: String) = compose.onNodeWithText(value)
    private fun tap(value: String) {
        val node = text(value)
        if (!node.isDisplayed()) node.performScrollTo()
        node.performClick()
    }

    private fun await(value: String) {
        compose.waitUntil(12_000) { compose.onAllNodesWithText(value).fetchSemanticsNodes().size == 1 }
    }
}
