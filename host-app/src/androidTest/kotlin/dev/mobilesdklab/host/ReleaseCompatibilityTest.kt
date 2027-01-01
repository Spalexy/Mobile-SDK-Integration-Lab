package dev.mobilesdklab.host

import android.os.Build
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ReleaseCompatibilityTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun bundledSdkVersionOpensFormAndReturnsOneSubmittedResult() {
        val arguments = InstrumentationRegistry.getArguments()
        val expectedSdkVersion = checkNotNull(arguments.getString("expectedSdkVersion")) {
            "Pass -e expectedSdkVersion <version>"
        }
        val expectedHostVersion = checkNotNull(arguments.getString("expectedHostVersion")) {
            "Pass -e expectedHostVersion <version>"
        }
        val expectedHostVersionCode = checkNotNull(arguments.getString("expectedHostVersionCode")) {
            "Pass -e expectedHostVersionCode <code>"
        }.toLong()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        @Suppress("DEPRECATION")
        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        assertEquals(expectedHostVersion, packageInfo.versionName)
        val hostVersionCode = if (Build.VERSION.SDK_INT >= 28) packageInfo.longVersionCode
            else @Suppress("DEPRECATION") packageInfo.versionCode.toLong()
        assertEquals(expectedHostVersionCode, hostVersionCode)

        text("Results received: 0").assertIsDisplayed()
        tap("Integration controls")
        text("SDK version: $expectedSdkVersion").assertIsDisplayed()
        tap("Return to feedback")
        tap("Open feedback")
        tap("4 out of 5")
        tap("Submit")
        await("Feedback sent.")
        tap("Close")
        text("Latest outcome: Submitted").assertIsDisplayed()
        text("Results received: 1").assertIsDisplayed()
        text("Attempts: 1 · Callbacks: 1").assertIsDisplayed()
    }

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
