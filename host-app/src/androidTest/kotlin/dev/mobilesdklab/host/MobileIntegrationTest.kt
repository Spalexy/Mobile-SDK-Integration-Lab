package dev.mobilesdklab.host

import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.net.Uri
import android.os.SystemClock
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.test.espresso.Espresso.pressBack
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
    fun warmLinkFromControlsOpensVisibleFormOnlyWhenEntryIsAccepted() {
        launch().use { scenario ->
            var receiver: MainActivity? = null
            scenario.onActivity { receiver = it }
            controls()

            // Make each delivery observable even when a fixture change already set
            // its corresponding notice: first replace the notice with Invalid.
            sendLink("$FEEDBACK_LINK&rating=5")
            awaitNotice(scenario, EntryNotice.Invalid)
            reveal(text("Return to feedback"))
            text("Feedback").assertDoesNotExist()

            tap("Feedback disabled")
            sendLink("$FEEDBACK_LINK&rating=5")
            awaitNotice(scenario, EntryNotice.Invalid)
            sendLink()
            awaitNotice(scenario, EntryNotice.Disabled)
            reveal(text("Return to feedback"))
            text("Feedback").assertDoesNotExist()

            tap("Feedback enabled")
            tap("Sign out")
            sendLink("$FEEDBACK_LINK&rating=5")
            awaitNotice(scenario, EntryNotice.Invalid)
            sendLink()
            awaitNotice(scenario, EntryNotice.SignedOut)
            reveal(text("Return to feedback"))
            text("Feedback").assertDoesNotExist()

            tap("User A")
            sendLink()
            await("Feedback")
            reveal(text("Feedback"))
            text("Return to feedback").assertDoesNotExist()
            scenario.onActivity { check(it === receiver) }
            touch("4 out of 5")
            compose.onNode(hasSetTextAction()).performTextInput("Synthetic warm link draft")

            var opened: dev.mobilesdklab.feedback.FeedbackInteraction? = null
            scenario.onActivity { opened = (it.application as HostApplication).integration.interaction }
            controls()
            sendLink()
            awaitNotice(scenario, EntryNotice.AlreadyOpen)
            reveal(text("Return to feedback"))
            text("Feedback").assertDoesNotExist()
            scenario.onActivity {
                check((it.application as HostApplication).integration.interaction === opened)
            }
            backFromControls()
            reveal(text("Synthetic warm link draft"))
            touch("Close")
            text("Results received: 1").assertExists()
        }
    }

    private fun awaitNotice(scenario: ActivityScenario<MainActivity>, notice: EntryNotice) {
        compose.waitUntil(12_000) {
            var observed = false
            scenario.onActivity { observed = (it.application as HostApplication).integration.notice == notice }
            observed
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

    @Test
    fun compactViewportExpandedDiagnosticsKeepsFeedbackActionsReachable() {
        // Model narrow viewport/font constraints inside the real Host Activity; no global
        // device settings are changed by this automated test.
        launch().use { scenario ->
            tap("5 s")
            tap("Fail once, then succeed")
            scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
            awaitOrientation(scenario, Configuration.ORIENTATION_LANDSCAPE)
            installCompactHost(scenario, width = 640, height = 245)
            touch("Open feedback")
            touch("Show timeline")
            sendLink()
            await("Feedback is already open.")
            reveal(text("Feedback is already open."))
            reveal(text("Hide timeline"))

            touch("4 out of 5")
            val comment = compose.onNode(hasSetTextAction())
            reveal(comment).performTouchInput { click() }
            comment.performTextInput("Synthetic compact viewport")
            // Touch the actual controls after scrolling, rather than invoking semantics
            // for actions with no displayed viewport pixels.
            touch("Submit")
            await("Sending feedback…")
            reveal(text("Submit")).assertIsNotEnabled()
            reveal(text("Close")).assertIsNotEnabled()
            pressBack()
            text("Attempts: 1 · Callbacks: 0").assertExists()
            await("Retry")
            reveal(text("Retry"))
            touch("Retry")
            await("Feedback sent.")
            reveal(text("Feedback sent."))
            reveal(text("Close"))
            touch("Integration controls")
            reveal(text("Return to feedback"))
            touch("Return to feedback")
            touch("Close")
            reveal(text("Results received: 1"))
            reveal(text("Latest outcome: Submitted"))
        }

        launch().use { scenario ->
            scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
            awaitOrientation(scenario, Configuration.ORIENTATION_PORTRAIT)
            installCompactHost(scenario, width = 320, height = 245)
            touch("Open feedback")
            touch("Show timeline")
            sendLink()
            await("Feedback is already open.")
            reveal(text("Feedback is already open."))
            touch("5 out of 5")
            reveal(compose.onNode(hasSetTextAction()))
            reveal(text("Submit"))
            touch("Integration controls")
            touch("Return to feedback")
            touch("Close")
            reveal(text("Latest outcome: Cancelled"))
        }
    }

    private fun awaitOrientation(scenario: ActivityScenario<MainActivity>, orientation: Int) {
        compose.waitUntil(10_000) {
            var matches = false
            scenario.onActivity { matches = it.resources.configuration.orientation == orientation }
            matches
        }
    }

    private fun installCompactHost(scenario: ActivityScenario<MainActivity>, width: Int, height: Int) {
        scenario.onActivity { activity ->
            val model = (activity.application as HostApplication).integration
            val ui = HostUiState()
            activity.setContent {
                val physicalDensity = LocalDensity.current.density
                CompositionLocalProvider(LocalDensity provides Density(physicalDensity, fontScale = 2f)) {
                    MaterialTheme {
                        Box(Modifier.systemBarsPadding().size(width.dp, height.dp)) {
                            FeedbackHost(model, ui, Modifier.fillMaxSize())
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun reveal(node: SemanticsNodeInteraction): SemanticsNodeInteraction {
        if (!node.isDisplayed()) node.performScrollTo()
        return node.assertIsDisplayed()
    }

    private fun touch(value: String) {
        reveal(text(value)).performTouchInput { click() }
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
