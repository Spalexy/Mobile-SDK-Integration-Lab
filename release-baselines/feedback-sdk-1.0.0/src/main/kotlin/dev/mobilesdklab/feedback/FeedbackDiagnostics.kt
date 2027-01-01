package dev.mobilesdklab.feedback

enum class SimulationPreset {
    Success,
    FailOnceThenSucceed,
    AlwaysFail,
}

enum class FeedbackDelay(internal val millis: Long) {
    Short(250),
    Standard(1_000),
    Extended(5_000),
}

data class FeedbackScenario(
    val preset: SimulationPreset = SimulationPreset.Success,
    val delay: FeedbackDelay = FeedbackDelay.Standard,
)

/** Lifecycle metadata for one interaction. Events carry no feedback input. */
sealed interface FeedbackDiagnostic {
    data object Opened : FeedbackDiagnostic
    data class StateChanged(val state: FeedbackState) : FeedbackDiagnostic
    data class AttemptStarted(val number: Int) : FeedbackDiagnostic
    data class AttemptCompleted(val number: Int, val succeeded: Boolean) : FeedbackDiagnostic
    data object FormClosed : FeedbackDiagnostic
}
