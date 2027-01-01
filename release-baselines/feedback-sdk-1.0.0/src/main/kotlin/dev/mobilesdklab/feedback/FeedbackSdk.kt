package dev.mobilesdklab.feedback

/** One foreground SDK instance per host. Interact with it on the main thread. */
class FeedbackSdk {
    companion object {
        /** Artifact version included in this build of the SDK. */
        val VERSION: String = BuildConfig.FEEDBACK_SDK_VERSION
    }

    private var activeInteraction: FeedbackInteraction? = null

    /** Opens a fresh interaction, or returns null while another is open. */
    fun open(onResult: (FeedbackResult) -> Unit): FeedbackInteraction? =
        openInteraction(null, {}, onResult)

    /** Opens with a fixed scenario and best-effort diagnostic notifications on the main thread. */
    fun open(
        scenario: FeedbackScenario,
        onDiagnostic: (FeedbackDiagnostic) -> Unit,
        onResult: (FeedbackResult) -> Unit,
    ): FeedbackInteraction? = openInteraction(scenario, onDiagnostic, onResult)

    /** Opens a demo HTTP interaction. Present it with FeedbackContent as usual. */
    fun open(
        endpoint: LoopbackFeedbackEndpoint,
        onDiagnostic: (FeedbackDiagnostic) -> Unit,
        onResult: (FeedbackResult) -> Unit,
    ): FeedbackInteraction? = openInteraction(null, onDiagnostic, onResult, endpoint)

    /** Releases the currently owned interaction without a result. Call on the main thread. */
    fun abandon(interaction: FeedbackInteraction): Boolean {
        if (activeInteraction !== interaction || !interaction.abandon()) return false
        activeInteraction = null
        return true
    }

    private fun openInteraction(
        scenario: FeedbackScenario?,
        onDiagnostic: (FeedbackDiagnostic) -> Unit,
        onResult: (FeedbackResult) -> Unit,
        endpoint: LoopbackFeedbackEndpoint? = null,
    ): FeedbackInteraction? {
        if (activeInteraction != null) return null

        val interaction = FeedbackInteraction(scenario, onDiagnostic, endpoint) { result ->
            activeInteraction = null
            onResult(result)
        }
        activeInteraction = interaction
        interaction.reportOpen()
        return interaction
    }
}

/** The terminal outcome delivered to the host when the interaction closes. */
enum class FeedbackResult {
    Submitted,
    Cancelled,
    Failed,
}
