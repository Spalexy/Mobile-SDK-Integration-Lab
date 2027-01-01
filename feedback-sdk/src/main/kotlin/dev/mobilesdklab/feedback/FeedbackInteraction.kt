package dev.mobilesdklab.feedback

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.UUID

/** Handle for presenting an SDK-owned form. */
class FeedbackInteraction internal constructor(
    private val scenario: FeedbackScenario?,
    onDiagnostic: (FeedbackDiagnostic) -> Unit,
    internal val endpoint: LoopbackFeedbackEndpoint? = null,
    onClosed: (FeedbackResult) -> Unit,
) {
    private var onClosed: ((FeedbackResult) -> Unit)? = onClosed
    private var onDiagnostic: ((FeedbackDiagnostic) -> Unit)? = onDiagnostic
    private var pendingAttempt: SubmissionAttempt? = null
    private var cancelTransport: (() -> Unit)? = null
    private var attemptNumber = 0
    private var lastHttpAttempt: SubmissionAttempt? = null
    private var uncertain by mutableStateOf(false)
    internal var httpFailure by mutableStateOf<HttpFeedbackStatus?>(null)
        private set
    internal var retryBlocked by mutableStateOf(false)
        private set
    private var retryDeadlineNanos: Long? = null

    internal fun retryWaitMillis(): Long? = retryDeadlineNanos?.let {
        ((it - System.nanoTime()).coerceAtLeast(0) + 999_999) / 1_000_000
    }

    internal fun refreshRetry() {
        if (retryWaitMillis() == 0L) {
            retryDeadlineNanos = null
            retryBlocked = false
        }
    }

    private var simulator: LocalFeedbackSimulator? = null

    internal fun reportOpen() {
        emit(FeedbackDiagnostic.Opened)
        emit(FeedbackDiagnostic.StateChanged(state))
    }

    internal fun bindSimulator(preset: FeedbackPreset): LocalFeedbackSimulator =
        simulator ?: (scenario ?: legacyScenario(preset)).let {
            LocalFeedbackSimulator(it.preset, delayMillis = it.delay.millis)
        }.also { simulator = it }

    private fun legacyScenario(preset: FeedbackPreset): FeedbackScenario = FeedbackScenario(
        preset = when (preset) {
            FeedbackPreset.Success -> SimulationPreset.Success
            FeedbackPreset.FailOnceThenSucceed -> SimulationPreset.FailOnceThenSucceed
        },
    )

    internal var state by mutableStateOf(FeedbackState.Editing)
        private set

    internal var rating by mutableStateOf<Int?>(null)
        private set

    private var commentDraft by mutableStateOf(CommentDraft("", 0))

    internal val comment: String
        get() = commentDraft.text

    internal val commentCount: Int
        get() = commentDraft.count

    internal val isEditable: Boolean
        get() = !uncertain && (state == FeedbackState.Editing || state == FeedbackState.Failed)

    internal fun selectRating(value: Int) {
        if (isEditable && value in 1..5) rating = value
    }

    internal fun updateComment(value: String): Boolean {
        if (!isEditable) return false
        if (value == comment) return true
        val count = countCommentCharacters(value)
        if (count > COMMENT_LIMIT) return false
        commentDraft = CommentDraft(value, count)
        return true
    }

    internal fun submit(): SubmissionAttempt? {
        if (state != FeedbackState.Editing && state != FeedbackState.Failed) return null
        refreshRetry()
        if (retryBlocked) return null
        val selectedRating = rating ?: return null

        val key = if (endpoint == null) null else lastHttpAttempt
            ?.takeIf { it.rating == selectedRating && it.comment == comment }?.key ?: UUID.randomUUID().toString()
        val attempt = SubmissionAttempt(selectedRating, comment, key)
        if (endpoint != null) lastHttpAttempt = attempt
        pendingAttempt = attempt
        attemptNumber++
        transitionTo(FeedbackState.Pending)
        emit(FeedbackDiagnostic.AttemptStarted(attemptNumber))
        return attempt
    }

    internal fun isCurrent(attempt: SubmissionAttempt): Boolean = pendingAttempt === attempt

    internal fun trackTransport(attempt: SubmissionAttempt, cancel: () -> Unit) {
        if (isCurrent(attempt)) cancelTransport = cancel else cancel()
    }

    internal fun complete(attempt: SubmissionAttempt, succeeded: Boolean) {
        if (pendingAttempt !== attempt) return

        pendingAttempt = null
        cancelTransport = null
        emit(FeedbackDiagnostic.AttemptCompleted(attemptNumber, succeeded))
        if (state == FeedbackState.Pending) transitionTo(if (succeeded) FeedbackState.Succeeded else FeedbackState.Failed)
    }

    internal fun completeHttp(attempt: SubmissionAttempt, result: HttpFeedbackResult) {
        if (pendingAttempt !== attempt) return

        val succeeded = result.status == HttpFeedbackStatus.Accepted
        httpFailure = result.status.takeUnless { succeeded }
        uncertain = uncertain || result.status == HttpFeedbackStatus.Uncertain
        retryBlocked = result.status == HttpFeedbackStatus.RateLimited
        retryDeadlineNanos = result.retryAfterSeconds?.let { System.nanoTime() + it * 1_000_000_000L }
        refreshRetry()
        if (succeeded) lastHttpAttempt = null
        complete(attempt, succeeded)
    }

    internal val draftLocked: Boolean get() = uncertain

    internal fun close(): Boolean {
        val result = when (state) {
            FeedbackState.Editing -> FeedbackResult.Cancelled
            FeedbackState.Failed -> FeedbackResult.Failed
            FeedbackState.Succeeded -> FeedbackResult.Submitted
            FeedbackState.Pending, FeedbackState.Closed -> return false
        }
        val notify = checkNotNull(onClosed)
        rating = null
        commentDraft = CommentDraft("", 0)
        simulator = null
        lastHttpAttempt = null
        onClosed = null
        transitionTo(FeedbackState.Closed)
        emit(FeedbackDiagnostic.FormClosed)
        onDiagnostic = null
        notify(result)
        return true
    }

    internal fun abandon(): Boolean {
        if (state == FeedbackState.Closed) return false
        state = FeedbackState.Closed
        pendingAttempt = null
        onClosed = null
        onDiagnostic = null
        rating = null
        commentDraft = CommentDraft("", 0)
        lastHttpAttempt = null
        simulator = null
        httpFailure = null
        uncertain = false
        retryBlocked = false
        retryDeadlineNanos = null
        val cancel = cancelTransport
        cancelTransport = null
        cancel?.invoke()
        return true
    }

    private data class CommentDraft(val text: String, val count: Int)

    private fun transitionTo(next: FeedbackState) {
        state = next
        emit(FeedbackDiagnostic.StateChanged(next))
    }

    private fun emit(event: FeedbackDiagnostic) {
        try {
            onDiagnostic?.invoke(event)
        } catch (_: Exception) {
            // Diagnostic delivery is best effort. The interaction must still progress.
        }
    }
}

enum class FeedbackState {
    Editing,
    Pending,
    Failed,
    Succeeded,
    Closed,
}

/** A snapshot of accepted input whose identity ties completion to this attempt. */
internal class SubmissionAttempt(val rating: Int, val comment: String, val key: String? = null)
