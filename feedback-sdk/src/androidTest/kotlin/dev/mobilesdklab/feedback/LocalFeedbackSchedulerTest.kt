package dev.mobilesdklab.feedback

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalFeedbackSchedulerTest {
    @Test
    fun defaultSchedulerDeliversOneResultOnMainLooperAfterDelay() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val mainLooper = Looper.getMainLooper()
        val attempt = SubmissionAttempt(4, "Demo")
        val callbacks = AtomicInteger()
        val observed = CountDownLatch(1)
        var delivery: Delivery? = null

        instrumentation.runOnMainSync {
            val simulator = LocalFeedbackSimulator(LocalFeedbackProfile.Success)
            val start = SystemClock.uptimeMillis()
            simulator.submit(attempt) { completed, succeeded ->
                if (callbacks.incrementAndGet() == 1) {
                    delivery = Delivery(
                        completed, succeeded, Looper.myLooper(), SystemClock.uptimeMillis() - start,
                    )
                    // Leave a short observation window for any duplicate dispatch.
                    Handler(mainLooper).postDelayed({ observed.countDown() }, 250L)
                }
            }
        }

        assertTrue("Timed out waiting for the simulator", observed.await(10, TimeUnit.SECONDS))
        val result = checkNotNull(delivery)
        assertEquals(1, callbacks.get())
        assertSame(attempt, result.attempt)
        assertTrue(result.succeeded)
        assertSame(mainLooper, result.looper)
        assertTrue("Callback arrived early: ${result.elapsedMillis} ms", result.elapsedMillis >= 1_000L)
    }

    private data class Delivery(
        val attempt: SubmissionAttempt,
        val succeeded: Boolean,
        val looper: Looper?,
        val elapsedMillis: Long,
    )
}
