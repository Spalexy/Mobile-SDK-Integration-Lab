package dev.mobilesdklab.host

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MobileIntegrationPolicyTest {
    @Test
    fun acceptsOnlyTheExactVersionedLink() {
        assertTrue(acceptsFeedbackLink(FEEDBACK_LINK))
        listOf(null, "mobilesdklab://feedback/open", "$FEEDBACK_LINK&version=1",
            "$FEEDBACK_LINK#extra", "$FEEDBACK_LINK&rating=5", "mobilesdklab://feedback/open?version=2")
            .forEach { assertFalse(acceptsFeedbackLink(it)) }
    }

    @Test
    fun failedAnalyticsDeliveryDoesNotReplayAndLedgerIsBounded() {
        val ledger = AnalyticsLedger()
        ledger.record(AnalyticsEvent.Opened(EntryOrigin.Link)) { error("Fixture failure") }
        for (attempt in 1..52) ledger.record(AnalyticsEvent.Started(attempt))
        assertEquals((3..52).map { AnalyticsEvent.Started(it) }, ledger.events)
        ledger.clear()
        assertTrue(ledger.events.isEmpty())
    }
}
