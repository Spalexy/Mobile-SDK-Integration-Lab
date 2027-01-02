package dev.mobilesdklab.host

import android.app.Activity
import android.app.ActivityManager
import android.app.Application
import android.content.Intent
import android.content.ComponentName
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.Process
import android.os.SystemClock
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import java.util.concurrent.atomic.AtomicReference
import org.junit.After
import org.junit.Rule
import org.junit.Test

class MobileIntegrationAccessTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @After
    fun restoreAccessFixture() = restoreSyntheticAccessForTest()

    @Test
    fun newTaskLinkCannotBypassLogout() {
        launchHost().use { host ->
            controls()
            tap("Sign out")
            backFromControls()
            await("Select a synthetic user first.")
            text("Open feedback").assertIsNotEnabled()

            launchLinkTask(host).use {
                await("Select a synthetic user first.")
                text("Feedback").assertDoesNotExist()
                text("Open feedback").assertIsNotEnabled()
            }

            moveTaskToFront(host)
            await("Select a synthetic user first.")
            text("Open feedback").assertIsNotEnabled()
        }
    }

    @Test
    fun newTaskLinkCannotBypassDisabledConfig() {
        launchHost().use { host ->
            controls()
            tap("Feedback disabled")
            backFromControls()
            await("Feedback is disabled.")
            text("Open feedback").assertIsNotEnabled()

            launchLinkTask(host).use {
                await("Feedback is disabled.")
                text("Feedback").assertDoesNotExist()
                text("Open feedback").assertIsNotEnabled()
            }

            moveTaskToFront(host)
            await("Feedback is disabled.")
            text("Open feedback").assertIsNotEnabled()
        }
    }

    @Test
    fun newTaskLinkCannotBypassLogoutAndDisabledTogether() {
        launchHost().use { host ->
            controls()
            tap("Feedback disabled")
            tap("Sign out")
            backFromControls()
            await("Select a synthetic user first.")
            text("Open feedback").assertIsNotEnabled()

            launchLinkTask(host).use {
                await("Select a synthetic user first.")
                text("Feedback").assertDoesNotExist()
                text("Open feedback").assertIsNotEnabled()
            }

            moveTaskToFront(host)
            await("Select a synthetic user first.")
            text("Open feedback").assertIsNotEnabled()
        }
    }

    @Test
    fun newTaskSharesActiveFormAndRepeatedViewKeepsDraftAfterReturn() {
        launchHost().use { host ->
            val pid = Process.myPid()
            tap("Open feedback")
            await("Feedback")
            tap("4 out of 5")
            compose.onNode(hasSetTextAction()).performTextInput("Synthetic shared draft")

            launchLinkTask(host).use { linked ->
                linked.onActivity { check(Process.myPid() == pid) }
                await("Feedback is already open.")
                text("Synthetic shared draft").assertExists()
                compose.onAllNodesWithText("Feedback").also { nodes ->
                    check(nodes.fetchSemanticsNodes().size == 1)
                }
                sendLink()
                compose.waitForIdle()
                await("Feedback is already open.")
                text("Synthetic shared draft").assertExists()
                tap("Close")
                text("Results received: 1").assertExists()
                text("Latest outcome: Cancelled").assertExists()
            }

            moveTaskToFront(host)
            await("Results received: 1")
            text("Latest outcome: Cancelled").assertExists()
            tap("Open feedback")
            await("Feedback")
            text("0 of 1000 characters").assertExists()
            text("Synthetic shared draft").assertDoesNotExist()
        }
    }

    @Test
    fun disablingPendingRequestInAnotherTaskRevokesSharedFormAndIgnoresCompletion() {
        launchHost().use { host ->
            tap("5 s")
            tap("Open feedback")
            tap("5 out of 5")
            compose.onNode(hasSetTextAction()).performTextInput("Synthetic pending draft")
            dismissIme(host)
            tap("Submit")
            await("Sending feedback…")
            val pendingAt = SystemClock.elapsedRealtime()

            launchLinkTask(host).use { linked ->
                await("Feedback is already open.")
                text("Synthetic pending draft").assertExists()
                controls()
                tap("Feedback disabled")
                await("Feedback access revoked")
                text("Recorded events: 3").assertExists()
                backFromControls()
                await("Feedback is disabled.")
                text("Feedback").assertDoesNotExist()
                text("Open feedback").assertIsNotEnabled()
                text("Results received: 0").assertExists()

                SystemClock.sleep((5_200 - (SystemClock.elapsedRealtime() - pendingAt)).coerceAtLeast(0))
                compose.waitForIdle()
                text("Feedback sent.").assertDoesNotExist()
                text("Sending feedback…").assertDoesNotExist()
                text("Feedback").assertDoesNotExist()
                text("Results received: 0").assertExists()

                moveTaskToFront(host, linked)
                await("Feedback is disabled.")
                text("Open feedback").assertIsNotEnabled()
                text("Feedback").assertDoesNotExist()
                text("Sending feedback…").assertDoesNotExist()
                text("Feedback sent.").assertDoesNotExist()
                text("Results received: 0").assertExists()
            }
        }
    }

    @Test
    fun logoutInAnotherTaskRevokesPendingRequestAndClearsSharedSession() {
        launchHost().use { host ->
            tap("5 s")
            tap("Open feedback")
            tap("5 out of 5")
            compose.onNode(hasSetTextAction()).performTextInput("Synthetic private draft")
            dismissIme(host)
            tap("Submit")
            await("Sending feedback…")
            val pendingAt = SystemClock.elapsedRealtime()

            launchLinkTask(host).use { linked ->
                await("Feedback is already open.")
                text("Synthetic private draft").assertExists()
                controls()
                tap("Sign out")
                await("Recorded events: 0")
                backFromControls()
                await("Select a synthetic user first.")
                text("Feedback").assertDoesNotExist()
                text("Open feedback").assertIsNotEnabled()
                text("Results received: 0").assertExists()

                SystemClock.sleep((5_200 - (SystemClock.elapsedRealtime() - pendingAt)).coerceAtLeast(0))
                compose.waitForIdle()
                text("Feedback sent.").assertDoesNotExist()
                text("Sending feedback…").assertDoesNotExist()
                text("Feedback").assertDoesNotExist()
                text("Results received: 0").assertExists()

                moveTaskToFront(host, linked)
                await("Select a synthetic user first.")
                text("Open feedback").assertIsNotEnabled()
                text("Feedback").assertDoesNotExist()
                text("Sending feedback…").assertDoesNotExist()
                text("Feedback sent.").assertDoesNotExist()
                text("Results received: 0").assertExists()
            }
        }
    }

    @Test
    fun restoringSessionAndConfigAllowsNewTaskLinkAgain() {
        launchHost().use { host ->
            controls()
            tap("Feedback disabled")
            tap("Sign out")
            backFromControls()

            launchLinkTask(host).use { linked ->
                await("Select a synthetic user first.")
                text("Feedback").assertDoesNotExist()

                controls()
                tap("User A")
                backFromControls()
                await("Feedback is disabled.")
                text("Open feedback").assertIsNotEnabled()
                sendLink()
                compose.waitForIdle()
                text("Feedback is disabled.")
                text("Feedback").assertDoesNotExist()

                controls()
                tap("Feedback enabled")
                backFromControls()
            }

            launchLinkTask(host).use { reopened ->
                await("Feedback")
                text("0 of 1000 characters").assertExists()
                tap("Close")
                text("Results received: 1").assertExists()
            }

            moveTaskToFront(host)
            await("Results received: 1")
            text("Latest outcome: Cancelled").assertExists()
        }
    }

    @Test
    fun integrationControlsStayWithTheirTaskAndShareTheActiveForm() {
        launchHost().use { host ->
            tap("Open feedback")
            await("Feedback")
            tap("4 out of 5")
            compose.onNode(hasSetTextAction()).performTextInput("Synthetic task draft")
            controls()
            await("Return to feedback")

            launchLinkTask(host).use { linked ->
                await("Feedback is already open.")
                text("Synthetic task draft").assertExists()
                text("Return to feedback").assertDoesNotExist()
            }

            moveTaskToFront(host)
            await("Return to feedback")
            backFromControls()
            text("Synthetic task draft").assertExists()
            text("0 of 1000 characters").assertDoesNotExist()
        }
    }

    @Test
    fun newLinkInAnotherTaskOpensFormWithoutChangingOriginalControls() {
        launchHost().use { host ->
            controls()
            text("Return to feedback").assertIsDisplayed()
            text("Feedback").assertDoesNotExist()

            launchLinkTask(host).use {
                await("Feedback")
                text("Feedback").performScrollTo().assertIsDisplayed()
                text("Return to feedback").assertDoesNotExist()
                tap("4 out of 5")
                compose.onNode(hasSetTextAction()).performTextInput("Synthetic new task draft")
            }

            moveTaskToFront(host)
            text("Return to feedback").performScrollTo().assertIsDisplayed()
            text("Feedback").assertDoesNotExist()
            backFromControls()
            compose.onNodeWithText("Synthetic new task draft").performScrollTo().assertIsDisplayed()
            tap("Close")
            text("Results received: 1").assertExists()
        }
    }

    @Test
    fun lastActivityDestroyedInSameProcessLinkCannotBypassLogout() =
        checkAccessAfterLastActivityDestroyed(disable = false, logout = true)

    @Test
    fun lastActivityDestroyedInSameProcessLinkCannotBypassDisabledConfig() =
        checkAccessAfterLastActivityDestroyed(disable = true, logout = false)

    @Test
    fun lastActivityDestroyedInSameProcessLinkCannotBypassBothGates() =
        checkAccessAfterLastActivityDestroyed(disable = true, logout = true)

    private fun checkAccessAfterLastActivityDestroyed(disable: Boolean, logout: Boolean) {
        val originalPid = Process.myPid()
        val originalApplication = context.applicationContext
        // NO_HISTORY | NEW_TASK | CLEAR_TASK: leaving via Home destroys the sole Host Activity.
        launchTask("am start -f 0x50008000 -n ${context.packageName}/.MainActivity").use { host ->
            controls()
            if (disable) tap("Feedback disabled")
            if (logout) tap("Sign out")
            backFromControls()
            val blocked = if (logout) "Select a synthetic user first." else "Feedback is disabled."
            await(blocked)
            text("Open feedback").assertIsNotEnabled()

            shell("input keyevent KEYCODE_HOME")
            compose.waitUntil(10_000) { host.isDestroyed }
            assertNoLiveHostActivities()

            launchTask("am start -f 0x18000000 -a android.intent.action.VIEW " +
                "-d $FEEDBACK_LINK -p ${context.packageName}").use { linked ->
                linked.onActivity {
                    check(Process.myPid() == originalPid)
                    check(it.application === originalApplication)
                }
                await(blocked)
                text("Feedback").assertDoesNotExist()
                text("Open feedback").assertIsNotEnabled()

                controls()
                if (logout) tap("User A")
                if (logout && disable) {
                    backFromControls()
                    await("Feedback is disabled.")
                    text("Open feedback").assertIsNotEnabled()
                    controls()
                }
                if (disable) tap("Feedback enabled")
                backFromControls()
                sendLink()
                await("Feedback")
                text("0 of 1000 characters").assertExists()
            }
        }
    }

    private fun assertNoLiveHostActivities() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            val monitor = ActivityLifecycleMonitorRegistry.getInstance()
            check(Stage.values().filter { it != Stage.DESTROYED }.all { stage ->
                monitor.getActivitiesInStage(stage).none { it is MainActivity }
            }) { "Expected no live Host Activity before the next deep link" }
        }
    }

    private fun launchHost(): ActivityScenario<MainActivity> =
        ActivityScenario.launch(Intent(context, MainActivity::class.java))

    private fun launchLinkTask(
        host: ActivityScenario<MainActivity>,
        uri: String = FEEDBACK_LINK,
    ): HostTask {
        if (host.state == Lifecycle.State.RESUMED) {
            host.onActivity { check(it.moveTaskToBack(true)) }
        }
        compose.waitUntil(10_000) { host.state != Lifecycle.State.RESUMED }

        return launchTask("am start -f 0x18000000 -a android.intent.action.VIEW " +
            "-d $uri -p ${context.packageName}")
    }

    private fun shell(command: String) {
        shellOutput(command)
    }

    private fun shellOutput(command: String): String {
        val pipe = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command)
        return ParcelFileDescriptor.AutoCloseInputStream(pipe).bufferedReader().use { it.readText() }
    }

    private fun launchTask(command: String): HostTask {
        val launched = AtomicReference<MainActivity?>()
        val callback = object : Application.ActivityLifecycleCallbacks {
            override fun onActivityResumed(activity: Activity) {
                if (activity is MainActivity) launched.set(activity)
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: android.os.Bundle?) = Unit
            override fun onActivityStarted(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivityStopped(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: android.os.Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        }
        val application = context.applicationContext as Application
        application.registerActivityLifecycleCallbacks(callback)
        try {
            shell(command)
            compose.waitUntil(10_000) { launched.get() != null }
        } finally {
            application.unregisterActivityLifecycleCallbacks(callback)
        }
        return HostTask(checkNotNull(launched.get()))
    }

    private inner class HostTask(
        private val activity: MainActivity,
    ) : AutoCloseable {
        val isDestroyed get() = activity.isDestroyed
        fun onActivity(block: (MainActivity) -> Unit) = block(activity)

        override fun close() {
            val instrumentation = InstrumentationRegistry.getInstrumentation()
            instrumentation.runOnMainSync {
                if (!activity.isFinishing) activity.finishAndRemoveTask()
            }
            compose.waitUntil(10_000) { activity.isDestroyed }
        }
    }

    private fun link(uri: String = FEEDBACK_LINK): Intent =
        Intent(Intent.ACTION_VIEW, Uri.parse(uri)).setPackage(context.packageName)

    private fun sendLink(uri: String = FEEDBACK_LINK) {
        context.startActivity(link(uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun moveTaskToFront(scenario: ActivityScenario<MainActivity>, linked: HostTask? = null) {
        var taskId = -1
        var original: MainActivity? = null
        var componentNames = emptySet<String>()
        var matchedTask: ActivityManager.AppTask? = null
        scenario.onActivity { activity ->
            original = activity
            taskId = activity.taskId
            componentNames = setOf(activity.componentName.flattenToString(), activity.componentName.flattenToShortString())
            val manager = activity.getSystemService(ActivityManager::class.java)
            @Suppress("DEPRECATION")
            matchedTask = manager.appTasks.firstOrNull {
                val info = it.taskInfo
                val id = if (Build.VERSION.SDK_INT >= 29) info.taskId
                    else if (info.id >= 0) info.id else info.persistentId
                id == taskId
            }
        }
        check(taskId > 0 && componentNames.isNotEmpty())
        val task = matchedTask
        if (task != null) {
            task.moveToFront()
        } else {
            // Some pre-29 instrumentation contexts (observed on API 23) expose
            // no appTasks even though the stopped Activity still owns its task.
            // Verify the exact existing task and component in the shell stack list.
            // The legacy Host UID lacks REORDER_TASKS; an AndroidX Test APK helper
            // with its existing test-only permission moves the numeric task ID.
            check(Build.VERSION.SDK_INT < 29) { "Host task $taskId is not present" }
            val stackPattern = Regex("""^Stack id=(\d+)\s+.*$""")
            val taskPattern = Regex("""^\s*taskId=(\d+):\s+(\S+)(?:\s+.*)?$""")
            var stackId: Int? = null
            val records = mutableListOf<Pair<Int, Pair<Int, String>>>()
            for (line in shellOutput("am stack list").lineSequence()) {
                stackPattern.matchEntire(line)?.let { stackId = it.groupValues[1].toInt() }
                taskPattern.matchEntire(line)?.let {
                    records += Pair(checkNotNull(stackId), Pair(it.groupValues[1].toInt(), it.groupValues[2]))
                }
            }
            fun stackFor(id: Int): Int {
                val matches = records.filter { it.second.first == id && it.second.second in componentNames }
                check(matches.size == 1) { "Expected one legacy stack for Host task $id" }
                return matches.single().first
            }
            val stack = stackFor(taskId)
            android.util.Log.i("MobileAccessOracle", "Verified legacy Host task $taskId in stack $stack")
            if (linked != null) {
                var linkedId = -1
                InstrumentationRegistry.getInstrumentation().runOnMainSync {
                    linked.onActivity { activity ->
                        check(activity in ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED))
                        check(activity.componentName.flattenToString() in componentNames)
                        linkedId = activity.taskId
                    }
                }
                check(linkedId > 0 && linkedId != taskId)
                stackFor(linkedId)
            }
            val testContext = InstrumentationRegistry.getInstrumentation().context
            val service = ComponentName(testContext, LegacyTaskReturnService::class.java).flattenToString()
            check(service == "${context.packageName}.test/dev.mobilesdklab.host.LegacyTaskReturnService")
            val result = shellOutput("am startservice -n $service -a ${LegacyTaskReturnService.RETURN_TASK_ACTION} --ei taskId $taskId")
            check(result.startsWith("Starting service:") && !result.contains("Error:") && !result.contains("Exception")) {
                "Legacy test task return helper failed: $result"
            }
        }
        compose.waitUntil(10_000) { scenario.state == Lifecycle.State.RESUMED }
        scenario.onActivity {
            check(it === original && it.taskId == taskId && it.componentName.flattenToString() in componentNames) {
                "Unexpected Host task after return"
            }
        }
        check(linked?.isDestroyed != true) { "Linked task unexpectedly destroyed during task return" }
        compose.waitForIdle()
    }

    private fun dismissIme(scenario: ActivityScenario<MainActivity>) {
        // These tests exercise cross-task Pending revocation, not IME behavior.
        // Stabilize the scroll viewport before the Submit touch without delivering
        // SDK Back or increasing any of the Pending/revocation wait times.
        compose.waitForIdle()
        scenario.onActivity { activity ->
            WindowCompat.getInsetsController(activity.window, activity.window.decorView)
                .hide(WindowInsetsCompat.Type.ime())
        }
        compose.waitUntil(5_000) {
            var hidden = false
            scenario.onActivity {
                hidden = ViewCompat.getRootWindowInsets(it.window.decorView)
                    ?.isVisible(WindowInsetsCompat.Type.ime()) == false
            }
            hidden
        }
        compose.waitForIdle()
    }

    private fun controls() = tap("Integration controls")
    private fun backFromControls() = tap("Return to feedback")
    private fun text(value: String) = compose.onNodeWithText(value)
    private fun tap(value: String) {
        // The active form and Host chrome now scroll independently. A partially
        // displayed node is not a reliable click target: bring it into view before
        // injecting the touch, and fail at the action if it is not enabled/displayed.
        text(value).performScrollTo().assertIsDisplayed().assertIsEnabled().performTouchInput { click() }
    }

    private fun await(value: String) {
        compose.waitUntil(12_000) { compose.onAllNodesWithText(value).fetchSemanticsNodes().size == 1 }
    }
}
