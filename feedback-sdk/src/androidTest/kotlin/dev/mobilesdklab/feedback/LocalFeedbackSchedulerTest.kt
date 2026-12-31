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
            val simulator = LocalFeedbackSimulator(SimulationPreset.Success)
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

    @Test
    fun configuredDelaysApplyToInitialAttemptAndRetryOnMainLooper() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        for ((delay, minimumMillis) in listOf(
            FeedbackDelay.Short to 250L,
            FeedbackDelay.Standard to 1_000L,
            FeedbackDelay.Extended to 5_000L,
        )) {
            lateinit var interaction: FeedbackInteraction
            lateinit var simulator: LocalFeedbackSimulator
            instrumentation.runOnMainSync {
                interaction = checkNotNull(FeedbackSdk().open(
                    FeedbackScenario(SimulationPreset.FailOnceThenSucceed, delay),
                    onDiagnostic = {},
                    onResult = {},
                ))
                simulator = interaction.bindSimulator(FeedbackPreset.Success)
                interaction.selectRating(4)
            }

            for (expectedSuccess in listOf(false, true)) {
                val mainLooper = Looper.getMainLooper()
                val callbacks = AtomicInteger()
                val observed = CountDownLatch(1)
                lateinit var attempt: SubmissionAttempt
                var delivery: Delivery? = null
                var stateAfterCompletion: FeedbackState? = null
                instrumentation.runOnMainSync {
                    attempt = checkNotNull(interaction.submit())
                    val acceptedAt = SystemClock.uptimeMillis()
                    simulator.submit(attempt) { completed, succeeded ->
                        if (callbacks.incrementAndGet() == 1) {
                            delivery = Delivery(
                                completed, succeeded, Looper.myLooper(),
                                SystemClock.uptimeMillis() - acceptedAt,
                            )
                            interaction.complete(completed, succeeded)
                            stateAfterCompletion = interaction.state
                            Handler(mainLooper).postDelayed({ observed.countDown() }, 250L)
                        }
                    }
                }

                val label = "$delay ${if (expectedSuccess) "retry" else "initial attempt"}"
                assertTrue("$label timed out", observed.await(10, TimeUnit.SECONDS))
                val result = checkNotNull(delivery)
                assertEquals(label, 1, callbacks.get())
                assertSame(label, attempt, result.attempt)
                assertSame(label, mainLooper, result.looper)
                assertEquals(label, expectedSuccess, result.succeeded)
                assertEquals(
                    label,
                    if (expectedSuccess) FeedbackState.Succeeded else FeedbackState.Failed,
                    stateAfterCompletion,
                )
                assertTrue(
                    "$label completed in ${result.elapsedMillis} ms, expected at least $minimumMillis ms",
                    result.elapsedMillis >= minimumMillis,
                )
            }
        }
    }

    private data class Delivery(
        val attempt: SubmissionAttempt,
        val succeeded: Boolean,
        val looper: Looper?,
        val elapsedMillis: Long,
    )
}
