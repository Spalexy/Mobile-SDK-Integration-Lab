package dev.mobilesdklab.feedback

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Handle for presenting an SDK-owned form. */
class FeedbackInteraction internal constructor(onClosed: (FeedbackResult) -> Unit) {
    private var onClosed: ((FeedbackResult) -> Unit)? = onClosed
    private var pendingAttempt: SubmissionAttempt? = null

    internal var state by mutableStateOf(FeedbackState.Editing)
        private set

    internal var rating by mutableStateOf<Int?>(null)
        private set

    private var commentDraft by mutableStateOf(CommentDraft("", 0))

    internal val comment: String
        get() = commentDraft.text

    internal val commentCount: Int
        get() = commentDraft.count

    private val isEditable: Boolean
        get() = state == FeedbackState.Editing || state == FeedbackState.Failed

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
        if (!isEditable) return null
        val selectedRating = rating ?: return null

        val attempt = SubmissionAttempt(selectedRating, comment)
        pendingAttempt = attempt
        state = FeedbackState.Pending
        return attempt
    }

    internal fun complete(attempt: SubmissionAttempt, succeeded: Boolean) {
        if (pendingAttempt !== attempt) return

        pendingAttempt = null
        state = if (succeeded) FeedbackState.Succeeded else FeedbackState.Failed
    }

    internal fun close(): Boolean {
        val result = when (state) {
            FeedbackState.Editing -> FeedbackResult.Cancelled
            FeedbackState.Failed -> FeedbackResult.Failed
            FeedbackState.Succeeded -> FeedbackResult.Submitted
            FeedbackState.Pending, FeedbackState.Closed -> return false
        }
        val notify = checkNotNull(onClosed)
        state = FeedbackState.Closed
        rating = null
        commentDraft = CommentDraft("", 0)
        onClosed = null
        notify(result)
        return true
    }

    private data class CommentDraft(val text: String, val count: Int)
}

internal enum class FeedbackState {
    Editing,
    Pending,
    Failed,
    Succeeded,
    Closed,
}

/** A snapshot of accepted input whose identity ties completion to this attempt. */
internal class SubmissionAttempt(val rating: Int, val comment: String)
