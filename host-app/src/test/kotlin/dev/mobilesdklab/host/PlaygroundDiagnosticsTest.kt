package dev.mobilesdklab.host

import dev.mobilesdklab.feedback.FeedbackDiagnostic
import dev.mobilesdklab.feedback.FeedbackResult
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaygroundDiagnosticsTest {
    @Test
    fun timelineDropsOldestEntriesWithoutResettingCountersOrSequence() {
        val diagnostics = PlaygroundDiagnostics()
        diagnostics.record(FeedbackDiagnostic.Opened)
        repeat(30) { index ->
            diagnostics.record(FeedbackDiagnostic.AttemptStarted(index + 1))
            diagnostics.record(FeedbackDiagnostic.AttemptCompleted(index + 1, succeeded = false))
        }
        diagnostics.record(FeedbackResult.Failed)

        val summary = diagnostics.summary
        assertEquals((13..62).toList(), summary.entries.map { it.sequence })
        assertEquals(12, summary.dropped)
        assertEquals(30, summary.attempts)
        assertEquals(1, summary.callbacks)
        assertEquals(PlaygroundDiagnostics.Event.HostResult(FeedbackResult.Failed), summary.entries.last().event)
        assertEquals(PlaygroundDiagnostics.Summary(), PlaygroundDiagnostics().summary)
    }
}
