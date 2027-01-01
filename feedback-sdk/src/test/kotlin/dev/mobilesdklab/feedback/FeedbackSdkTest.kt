package dev.mobilesdklab.feedback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedbackSdkTest {
    private val sdk = FeedbackSdk()
    private val results = mutableListOf<FeedbackResult>()
    private val interaction = checkNotNull(sdk.open { results.add(it) })

    @Test
    fun openWithInitialRatingSeedsRatingAndValidatesRange() {
        val versionedSdk = FeedbackSdk()
        val opened = mutableListOf<FeedbackResult>()
        val interaction = checkNotNull(versionedSdk.openWithInitialRating(
            scenario = FeedbackScenario(),
            initialRating = 4,
            onDiagnostic = {},
            onResult = { opened.add(it) },
        ))
        assertEquals(4, interaction.rating)
        assertEquals(FeedbackState.Editing, interaction.state)
        assertNull(versionedSdk.open { error("A second interaction was opened") })
        assertTrue(interaction.close())
        assertEquals(listOf(FeedbackResult.Cancelled), opened)
        assertThrows(IllegalArgumentException::class.java) {
            versionedSdk.openWithInitialRating(FeedbackScenario(), 0, {}, {})
        }
        assertThrows(IllegalArgumentException::class.java) {
            versionedSdk.openWithInitialRating(FeedbackScenario(), 6, {}, {})
        }
        val reopened = checkNotNull(versionedSdk.open { opened.add(it) })
        assertNull(reopened.rating)
        assertTrue(reopened.close())
        assertEquals(listOf(FeedbackResult.Cancelled, FeedbackResult.Cancelled), opened)
    }

    @Test
    fun diagnosticObserverCannotReopenUntilResultCallbackReleasesSlot() {
        val sdk = FeedbackSdk()
        val diagnostics = mutableListOf<FeedbackDiagnostic>()
        val diagnosticOpens = mutableListOf<FeedbackInteraction?>()
        val diagnosticsAtResult = mutableListOf<FeedbackDiagnostic>()
        val originalResults = mutableListOf<FeedbackResult>()
        val nextResults = mutableListOf<FeedbackResult>()
        var reopened: FeedbackInteraction? = null
        val original = checkNotNull(sdk.open(FeedbackScenario(), onDiagnostic = { event ->
            diagnostics.add(event)
            diagnosticOpens.add(sdk.open { error("Unexpected diagnostic interaction result") })
        }) { result ->
            diagnosticsAtResult.addAll(diagnostics)
            originalResults.add(result)
            reopened = sdk.open { nextResults.add(it) }
        })
        original.selectRating(2)
        val originalAttempt = checkNotNull(original.submit())
        original.complete(originalAttempt, succeeded = true)
        assertTrue(original.close())

        assertEquals(
            listOf(
                FeedbackDiagnostic.Opened,
                FeedbackDiagnostic.StateChanged(FeedbackState.Editing),
                FeedbackDiagnostic.StateChanged(FeedbackState.Pending),
                FeedbackDiagnostic.AttemptStarted(1),
                FeedbackDiagnostic.AttemptCompleted(1, true),
                FeedbackDiagnostic.StateChanged(FeedbackState.Succeeded),
                FeedbackDiagnostic.StateChanged(FeedbackState.Closed),
                FeedbackDiagnostic.FormClosed,
            ),
            diagnosticsAtResult,
        )
        assertEquals(List(diagnosticsAtResult.size) { null }, diagnosticOpens)
        assertEquals(listOf(FeedbackResult.Submitted), originalResults)
        val next = checkNotNull(reopened)
        assertEquals(FeedbackState.Editing, next.state)
        assertNull(next.rating)
        next.selectRating(5)
        val nextAttempt = checkNotNull(next.submit())

        assertFalse(original.close())
        original.complete(originalAttempt, succeeded = false)
        next.complete(originalAttempt, succeeded = false)
        assertNull(sdk.open {})
        assertEquals(FeedbackState.Pending, next.state)
        assertTrue(nextResults.isEmpty())
        next.complete(nextAttempt, succeeded = true)
        assertTrue(next.close())
        assertEquals(diagnosticsAtResult, diagnostics)
        assertEquals(listOf(FeedbackResult.Submitted), originalResults)
        assertEquals(listOf(FeedbackResult.Submitted), nextResults)
    }

    @Test
    fun repeatedOpenAndCloseDeliverOneCancellationAndAllowFreshOpen() {
        assertNull(sdk.open { error("A second interaction was opened") })
        interaction.updateComment("Demo")
        interaction.selectRating(6)
        assertNull(interaction.submit())

        assertTrue(interaction.close())
        assertFalse(interaction.close())
        assertEquals(listOf(FeedbackResult.Cancelled), results)

        val reopened = checkNotNull(sdk.open { results.add(it) })
        assertEquals(FeedbackState.Editing, reopened.state)
        assertNull(reopened.rating)
        assertEquals("", reopened.comment)
        assertTrue(reopened.close())
        assertEquals(listOf(FeedbackResult.Cancelled, FeedbackResult.Cancelled), results)
    }

    @Test
    fun pendingBlocksEditsSubmissionAndCloseUntilSuccess() {
        interaction.selectRating(3)
        interaction.updateComment("Demo")
        val attempt = checkNotNull(interaction.submit())

        interaction.selectRating(4)
        interaction.updateComment("Ignored edit")
        assertEquals(3, interaction.rating)
        assertEquals("Demo", interaction.comment)
        assertNull(interaction.submit())
        assertFalse(interaction.close())

        interaction.complete(attempt, succeeded = true)
        interaction.complete(attempt, succeeded = false)
        assertEquals(FeedbackState.Succeeded, interaction.state)
        assertNull(interaction.submit())
        assertTrue(results.isEmpty())
        assertTrue(interaction.close())
        assertFalse(interaction.close())
        assertEquals("", interaction.comment)
        assertEquals(listOf(FeedbackResult.Submitted), results)
    }

    @Test
    fun retryUsesCurrentInputAndIgnoresEarlierAttemptCompletion() {
        interaction.selectRating(2)
        interaction.updateComment("Demo A")
        val first = checkNotNull(interaction.submit())
        interaction.complete(first, succeeded = false)
        assertEquals("Demo A", interaction.comment)

        interaction.selectRating(5)
        interaction.updateComment("Demo B")
        val retry = checkNotNull(interaction.submit())
        assertEquals(5, retry.rating)
        assertEquals("Demo B", retry.comment)

        interaction.complete(first, succeeded = true)
        assertEquals(FeedbackState.Pending, interaction.state)
        assertTrue(results.isEmpty())
        interaction.complete(retry, succeeded = true)
        assertTrue(interaction.close())
        assertEquals(listOf(FeedbackResult.Submitted), results)
    }

    @Test
    fun failedCloseReportsOnceAndOldAttemptCannotCompleteNewInteraction() {
        interaction.selectRating(1)
        val oldAttempt = checkNotNull(interaction.submit())
        interaction.complete(oldAttempt, succeeded = false)
        assertTrue(results.isEmpty())
        assertTrue(interaction.close())
        assertFalse(interaction.close())

        val reopened = checkNotNull(sdk.open { results.add(it) })
        reopened.selectRating(2)
        val currentAttempt = checkNotNull(reopened.submit())
        interaction.complete(oldAttempt, succeeded = true)
        reopened.complete(oldAttempt, succeeded = true)
        assertEquals(FeedbackState.Pending, reopened.state)
        assertEquals(listOf(FeedbackResult.Failed), results)

        reopened.complete(currentAttempt, succeeded = true)
        assertTrue(reopened.close())
        assertEquals(listOf(FeedbackResult.Failed, FeedbackResult.Submitted), results)
    }
}
