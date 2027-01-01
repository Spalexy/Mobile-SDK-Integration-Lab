package dev.mobilesdklab.host

import dev.mobilesdklab.feedback.LoopbackFeedbackEndpoint

internal class HttpDemo {
    val available = false
    val failed = false

    fun start() = Unit
    fun endpoint(@Suppress("UNUSED_PARAMETER") fixture: HttpFixture): LoopbackFeedbackEndpoint? = null
    fun close() = Unit
}
