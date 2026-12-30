package dev.mobilesdklab.feedback

/** One foreground SDK instance per host. Interact with it on the main thread. */
class FeedbackSdk {
    private var activeInteraction: FeedbackInteraction? = null

    /** Opens a fresh interaction, or returns null while another is open. */
    fun open(onResult: (FeedbackResult) -> Unit): FeedbackInteraction? {
        if (activeInteraction != null) return null

        return FeedbackInteraction { result ->
            activeInteraction = null
            onResult(result)
        }.also { activeInteraction = it }
    }
}

/** The terminal outcome delivered to the host when the interaction closes. */
enum class FeedbackResult {
    Submitted,
    Cancelled,
    Failed,
}
