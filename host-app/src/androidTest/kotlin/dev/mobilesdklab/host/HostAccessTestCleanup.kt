package dev.mobilesdklab.host

import androidx.test.platform.app.InstrumentationRegistry

/** Explicit fixture restoration for the tests that modify process-wide access. */
internal fun restoreSyntheticAccessForTest() {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    val host = instrumentation.targetContext.applicationContext as HostApplication
    instrumentation.runOnMainSync {
        host.integration.switchUser(DemoUser.A)
        host.integration.applyConfig(ConfigFixture.Enabled)
    }
}
