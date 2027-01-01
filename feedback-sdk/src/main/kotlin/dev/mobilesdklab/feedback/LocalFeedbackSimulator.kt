package dev.mobilesdklab.feedback

import android.os.Handler
import android.os.Looper

/** Schedules each action once, asynchronously, on the same thread as the interaction. */
internal fun interface LocalFeedbackScheduler {
    fun schedule(delayMillis: Long, action: () -> Unit)
}

/** Create one instance per form opening and submit only attempts accepted by that interaction. */
internal class LocalFeedbackSimulator(
    private val profile: SimulationPreset,
    private val scheduler: LocalFeedbackScheduler = MainThreadFeedbackScheduler(),
    private val delayMillis: Long = FeedbackDelay.Standard.millis,
) {
    private var firstAttempt = true

    /** Call on the main thread. Route the callback to the originating interaction's complete method. */
    fun submit(attempt: SubmissionAttempt, onComplete: (SubmissionAttempt, Boolean) -> Unit): () -> Unit {
        val succeeded = when (profile) {
            SimulationPreset.Success -> true
            SimulationPreset.AlwaysFail -> false
            SimulationPreset.FailOnceThenSucceed -> !firstAttempt
        }
        firstAttempt = false
        var completion: (() -> Unit)? = { onComplete(attempt, succeeded) }
        scheduler.schedule(delayMillis) {
            val notify = completion
            completion = null
            notify?.invoke()
        }
        return { completion = null }
    }
}

private class MainThreadFeedbackScheduler : LocalFeedbackScheduler {
    private val mainLooper = Looper.getMainLooper()
    private val handler = Handler(mainLooper)

    override fun schedule(delayMillis: Long, action: () -> Unit) {
        check(Looper.myLooper() === mainLooper) { "Submit feedback on the main thread" }
        handler.postDelayed({ action() }, delayMillis)
    }
}
