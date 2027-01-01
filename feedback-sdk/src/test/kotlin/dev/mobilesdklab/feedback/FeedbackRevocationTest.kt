package dev.mobilesdklab.feedback

import org.junit.Assert.*
import org.junit.Test

class FeedbackRevocationTest {
    @Test
    fun revocationCancelsPendingTransportAndRejectsStaleCompletion() {
        val sdk = FeedbackSdk()
        val results = mutableListOf<FeedbackResult>()
        val events = mutableListOf<FeedbackDiagnostic>()
        val form = checkNotNull(sdk.open(FeedbackScenario(), { events.add(it) }) { results.add(it) })
        form.selectRating(4)
        form.updateComment("Synthetic revoked draft")
        val attempt = checkNotNull(form.submit())
        var cancelled = false
        form.trackTransport(attempt) { cancelled = true }
        val before = events.toList()

        assertTrue(sdk.abandon(form))
        assertTrue(cancelled)
        assertEquals("", form.comment)
        assertNull(form.rating)
        assertFalse(form.close())
        val second = checkNotNull(sdk.open { results.add(it) })
        assertFalse(sdk.abandon(form))
        form.complete(attempt, true)
        assertEquals(FeedbackState.Editing, second.state)
        assertEquals(before, events)
        assertTrue(results.isEmpty())
        assertTrue(second.close())
        assertEquals(listOf(FeedbackResult.Cancelled), results)
    }
}
