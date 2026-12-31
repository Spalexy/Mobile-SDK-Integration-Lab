package dev.mobilesdklab.host

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.mobilesdklab.feedback.FeedbackDiagnostic
import dev.mobilesdklab.feedback.FeedbackResult

internal class PlaygroundDiagnostics {
    var summary by mutableStateOf(Summary())
        private set

    fun record(event: FeedbackDiagnostic) = append(Event.Sdk(event))

    fun record(result: FeedbackResult) = append(Event.HostResult(result))

    private fun append(event: Event) {
        val previous = summary
        val sequence = previous.dropped + previous.entries.size + 1
        val entries = previous.entries + Entry(sequence, event)
        summary = Summary(
            entries = entries.takeLast(MAX_EVENTS),
            dropped = previous.dropped + maxOf(0, entries.size - MAX_EVENTS),
            attempts = previous.attempts + if (event is Event.Sdk &&
                event.diagnostic is FeedbackDiagnostic.AttemptStarted
            ) 1 else 0,
            callbacks = previous.callbacks + if (event is Event.HostResult) 1 else 0,
        )
    }

    data class Summary(
        val entries: List<Entry> = emptyList(),
        val dropped: Int = 0,
        val attempts: Int = 0,
        val callbacks: Int = 0,
    )

    data class Entry(val sequence: Int, val event: Event)

    sealed interface Event {
        data class Sdk(val diagnostic: FeedbackDiagnostic) : Event
        data class HostResult(val result: FeedbackResult) : Event
    }

    private companion object {
        const val MAX_EVENTS = 50
    }
}
