package dev.mobilesdklab.feedback

import android.os.Handler
import android.os.Looper

internal enum class LocalFeedbackProfile {
    Success,
    FailOnceThenSucceed,
}

/** Schedules each action once, asynchronously, on the same thread as the interaction. */
internal fun interface LocalFeedbackScheduler {
    fun schedule(delayMillis: Long, action: () -> Unit)
}

/** Create one instance per form opening and submit only attempts accepted by that interaction. */
internal class LocalFeedbackSimulator(
    profile: LocalFeedbackProfile,
    private val scheduler: LocalFeedbackScheduler = MainThreadFeedbackScheduler(),
) {
    private var failNextAttempt = profile == LocalFeedbackProfile.FailOnceThenSucceed

    /** Call on the main thread. Route the callback to the originating interaction's complete method. */
    fun submit(attempt: SubmissionAttempt, onComplete: (SubmissionAttempt, Boolean) -> Unit) {
        val succeeded = !failNextAttempt
        scheduler.schedule(1_000L) { onComplete(attempt, succeeded) }
        failNextAttempt = false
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
