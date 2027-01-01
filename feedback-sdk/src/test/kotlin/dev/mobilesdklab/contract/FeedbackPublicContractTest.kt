package dev.mobilesdklab.contract

import dev.mobilesdklab.feedback.FeedbackDiagnostic
import dev.mobilesdklab.feedback.FeedbackResult
import dev.mobilesdklab.feedback.FeedbackScenario
import dev.mobilesdklab.feedback.FeedbackSdk
import dev.mobilesdklab.feedback.LoopbackFeedbackEndpoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedbackPublicContractTest {
    @Test
    fun sdkReportsItsBuildVersion() {
        assertTrue(FeedbackSdk.VERSION.matches(Regex("""\d+\.\d+\.\d+""")))
    }

    @Test
    fun allOpenOverloadsShareOneSlotWithoutNotifyingRejectedCallers() {
        val endpoint = LoopbackFeedbackEndpoint(1234, "success")
        val scenario = FeedbackScenario()
        val events = mutableListOf<FeedbackDiagnostic>()
        val outcomes = mutableListOf<FeedbackResult>()
        val observer: (FeedbackDiagnostic) -> Unit = { events.add(it) }
        val onResult: (FeedbackResult) -> Unit = { outcomes.add(it) }

        val localSdk = FeedbackSdk()
        assertNotNull(localSdk.open(onResult))
        assertNull(localSdk.open(endpoint, observer, onResult))
        assertNull(localSdk.open(scenario, observer, onResult))
        assertTrue(events.isEmpty())

        val httpSdk = FeedbackSdk()
        assertNotNull(httpSdk.open(endpoint, observer, onResult))
        val acceptedEvents = events.toList()
        assertTrue(acceptedEvents.isNotEmpty())
        assertNull(httpSdk.open(onResult))
        assertNull(httpSdk.open(scenario, observer, onResult))
        assertEquals(acceptedEvents, events)
        assertTrue(outcomes.isEmpty())
    }
}
