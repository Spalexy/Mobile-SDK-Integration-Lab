package dev.mobilesdklab.feedback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedbackDiagnosticsTest {
    @Test
    fun observerExceptionsAtEveryBoundaryStillAllowRetryCloseAndReopen() {
        val sdk = FeedbackSdk()
        val diagnostics = mutableListOf<FeedbackDiagnostic>()
        val results = mutableListOf<FeedbackResult>()
        val interaction = checkNotNull(sdk.open(FeedbackScenario(), {
            diagnostics.add(it)
            throw IllegalStateException("Observer failed")
        }) { results.add(it) })
        interaction.selectRating(3)
        val first = checkNotNull(interaction.submit())
        interaction.complete(first, succeeded = false)
        assertEquals(FeedbackState.Failed, interaction.state)
        val retry = checkNotNull(interaction.submit())
        interaction.complete(retry, succeeded = true)
        assertTrue(results.isEmpty())
        assertTrue(interaction.close())
        assertFalse(interaction.close())
        assertEquals(listOf(FeedbackResult.Submitted), results)
        assertEquals(FeedbackDiagnostic.Opened, diagnostics.first())
        assertEquals(FeedbackDiagnostic.FormClosed, diagnostics.last())
        assertEquals(listOf(1, 2), diagnostics.filterIsInstance<FeedbackDiagnostic.AttemptStarted>().map { it.number })
        assertEquals(listOf(false, true), diagnostics.filterIsInstance<FeedbackDiagnostic.AttemptCompleted>().map { it.succeeded })
        val reopened = checkNotNull(sdk.open { results.add(it) })
        assertTrue(reopened.close())
        assertEquals(listOf(FeedbackResult.Submitted, FeedbackResult.Cancelled), results)
    }

    @Test
    fun diagnosticsTrackAcceptedAttemptsAndIgnoreStaleCompletion() {
        val sdk = FeedbackSdk()
        val events = mutableListOf<FeedbackDiagnostic>()
        val results = mutableListOf<FeedbackResult>()
        val interaction = checkNotNull(sdk.open(FeedbackScenario(), { events.add(it) }) {
            assertEquals(FeedbackDiagnostic.FormClosed, events.last())
            results.add(it)
        })
        assertNull(sdk.open(FeedbackScenario(), { error("Unexpected open event") }) {})
        interaction.selectRating(3)
        val first = checkNotNull(interaction.submit())
        assertNull(interaction.submit())
        assertFalse(interaction.close())
        interaction.complete(first, succeeded = false)
        val second = checkNotNull(interaction.submit())
        interaction.complete(first, succeeded = true)
        assertEquals(FeedbackState.Pending, interaction.state)
        interaction.complete(second, succeeded = true)
        assertTrue(results.isEmpty())
        assertTrue(interaction.close())
        assertFalse(interaction.close())
        interaction.complete(second, succeeded = false)

        assertEquals(listOf(FeedbackResult.Submitted), results)
        assertEquals(listOf(
            FeedbackDiagnostic.Opened,
            FeedbackDiagnostic.StateChanged(FeedbackState.Editing),
            FeedbackDiagnostic.StateChanged(FeedbackState.Pending),
            FeedbackDiagnostic.AttemptStarted(1),
            FeedbackDiagnostic.AttemptCompleted(1, false),
            FeedbackDiagnostic.StateChanged(FeedbackState.Failed),
            FeedbackDiagnostic.StateChanged(FeedbackState.Pending),
            FeedbackDiagnostic.AttemptStarted(2),
            FeedbackDiagnostic.AttemptCompleted(2, true),
            FeedbackDiagnostic.StateChanged(FeedbackState.Succeeded),
            FeedbackDiagnostic.StateChanged(FeedbackState.Closed),
            FeedbackDiagnostic.FormClosed,
        ), events)
    }

    @Test
    fun simulatorUsesConfiguredDelayAndAlwaysFailsEachRetry() {
        assertEquals(listOf(250L, 1_000L, 5_000L), FeedbackDelay.entries.map { it.millis })
        for (delay in FeedbackDelay.entries) {
            val outcomes = mutableListOf<Boolean>()
            val delays = mutableListOf<Long>()
            val scheduled = mutableListOf<() -> Unit>()
            val scheduler = LocalFeedbackScheduler { millis, task ->
                delays.add(millis)
                scheduled.add(task)
            }
            val simulator = LocalFeedbackSimulator(SimulationPreset.AlwaysFail, scheduler, delay.millis)
            repeat(3) {
                simulator.submit(SubmissionAttempt(3, "")) { _, succeeded -> outcomes.add(succeeded) }
            }
            assertTrue(outcomes.isEmpty())
            assertEquals(List(3) { delay.millis }, delays)
            scheduled.forEach { it() }
            assertEquals(List(3) { false }, outcomes)
        }
    }
}
