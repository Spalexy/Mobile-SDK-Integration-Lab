package dev.mobilesdklab.feedback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalFeedbackSimulatorTest {
    private val scheduler = ManualFeedbackScheduler()

    @Test
    fun successReturnsTheSameAttemptAfterOneSecond() {
        val simulator = LocalFeedbackSimulator(LocalFeedbackProfile.Success, scheduler)
        val attempt = SubmissionAttempt(4, "Demo")
        val completions = mutableListOf<Pair<SubmissionAttempt, Boolean>>()

        simulator.submit(attempt) { completed, succeeded -> completions.add(completed to succeeded) }
        scheduler.advanceBy(999L)
        assertTrue(completions.isEmpty())

        scheduler.advanceBy(1L)
        assertSame(attempt, completions.single().first)
        assertTrue(completions.single().second)
        scheduler.advanceBy(1_000L)
        assertEquals(1, completions.size)
    }

    @Test
    fun failOnceThenSucceedUsesTheUpdatedAttemptOnRetry() {
        val interaction = newInteraction()
        val simulator = LocalFeedbackSimulator(LocalFeedbackProfile.FailOnceThenSucceed, scheduler)
        interaction.selectRating(2)
        interaction.updateComment("Demo A")
        val first = checkNotNull(interaction.submit())
        simulator.submit(first, interaction::complete)
        scheduler.advanceBy(1_000L)
        assertEquals(FeedbackState.Failed, interaction.state)
        assertEquals("Demo A", interaction.comment)

        interaction.selectRating(5)
        interaction.updateComment("Demo B")
        val retry = checkNotNull(interaction.submit())
        simulator.submit(retry) { completed, succeeded ->
            assertSame(retry, completed)
            assertEquals(5, completed.rating)
            assertEquals("Demo B", completed.comment)
            interaction.complete(completed, succeeded)
        }
        scheduler.advanceBy(999L)
        assertEquals(FeedbackState.Pending, interaction.state)
        scheduler.advanceBy(1L)
        assertEquals(FeedbackState.Succeeded, interaction.state)
    }

    @Test
    fun reopeningWithTheSameProfileStartsWithAFailureAgain() {
        val sdk = FeedbackSdk()
        repeat(2) {
            val interaction = checkNotNull(sdk.open {})
            val simulator = LocalFeedbackSimulator(LocalFeedbackProfile.FailOnceThenSucceed, scheduler)
            interaction.selectRating(3)
            simulator.submit(checkNotNull(interaction.submit()), interaction::complete)
            scheduler.advanceBy(1_000L)
            assertEquals(FeedbackState.Failed, interaction.state)
            assertTrue(interaction.close())
        }
    }

    @Test
    fun interactionRejectsDuplicateSubmissionAndStaleCompletion() {
        val sdk = FeedbackSdk()
        val interaction = checkNotNull(sdk.open {})
        val simulator = LocalFeedbackSimulator(LocalFeedbackProfile.Success, scheduler)
        interaction.selectRating(3)
        val attempt = checkNotNull(interaction.submit())
        simulator.submit(attempt, interaction::complete)
        assertNull(interaction.submit())

        scheduler.advanceBy(1_000L)
        interaction.complete(attempt, succeeded = false)
        assertEquals(FeedbackState.Succeeded, interaction.state)
        assertTrue(interaction.close())

        val reopened = checkNotNull(sdk.open {})
        reopened.selectRating(3)
        val nextAttempt = checkNotNull(reopened.submit())
        val nextSimulator = LocalFeedbackSimulator(LocalFeedbackProfile.Success, scheduler)
        nextSimulator.submit(nextAttempt, reopened::complete)
        interaction.complete(attempt, succeeded = false)
        reopened.complete(attempt, succeeded = false)
        assertEquals(FeedbackState.Closed, interaction.state)
        assertEquals(FeedbackState.Pending, reopened.state)
        scheduler.advanceBy(1_000L)
        assertEquals(FeedbackState.Succeeded, reopened.state)
    }

    private fun newInteraction(): FeedbackInteraction = checkNotNull(FeedbackSdk().open {})

    private class ManualFeedbackScheduler : LocalFeedbackScheduler {
        private var nowMillis = 0L
        private var deadlineMillis = 0L
        private var pending: (() -> Unit)? = null

        override fun schedule(delayMillis: Long, action: () -> Unit) {
            check(pending == null) { "Only one action should be pending in this test" }
            deadlineMillis = nowMillis + delayMillis
            pending = action
        }

        fun advanceBy(millis: Long) {
            nowMillis += millis
            if (nowMillis < deadlineMillis) return
            val action = pending
            pending = null
            action?.invoke()
        }
    }
}
