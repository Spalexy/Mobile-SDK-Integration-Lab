package dev.mobilesdklab.feedback

/** One foreground SDK instance per host. Interact with it on the main thread. */
class FeedbackSdk {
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

    private fun openInteraction(
        scenario: FeedbackScenario?,
        onDiagnostic: (FeedbackDiagnostic) -> Unit,
        onResult: (FeedbackResult) -> Unit,
    ): FeedbackInteraction? {
        if (activeInteraction != null) return null

        val interaction = FeedbackInteraction(scenario, onDiagnostic) { result ->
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
