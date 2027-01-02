package dev.mobilesdklab.host

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.mobilesdklab.feedback.FeedbackDiagnostic
import dev.mobilesdklab.feedback.FeedbackInteraction
import dev.mobilesdklab.feedback.FeedbackResult
import dev.mobilesdklab.feedback.FeedbackScenario
import dev.mobilesdklab.feedback.FeedbackSdk

internal const val FEEDBACK_LINK = "mobilesdklab://feedback/open?version=1"
internal fun acceptsFeedbackLink(uri: String?): Boolean = uri == FEEDBACK_LINK

internal enum class ConfigFixture(val label: Int) {
    Enabled(R.string.config_enabled),
    Disabled(R.string.config_disabled),
    Unavailable(R.string.config_unavailable),
}

internal enum class DemoUser(val label: Int) {
    A(R.string.user_a),
    B(R.string.user_b),
}

internal enum class EntryOrigin { Button, Link }

internal enum class EntryNotice(val label: Int) {
    Invalid(R.string.link_invalid),
    Disabled(R.string.entry_disabled),
    SignedOut(R.string.entry_signed_out),
    AlreadyOpen(R.string.entry_already_open),
    TransportStarting(R.string.http_starting),
}

internal sealed interface AnalyticsEvent {
    data class Opened(val origin: EntryOrigin) : AnalyticsEvent
    data class Started(val attempt: Int) : AnalyticsEvent
    data class Completed(val attempt: Int, val succeeded: Boolean) : AnalyticsEvent
    data class Terminal(val result: FeedbackResult) : AnalyticsEvent
    data object Revoked : AnalyticsEvent
}

internal class AnalyticsLedger {
    var events by mutableStateOf<List<AnalyticsEvent>>(emptyList())
        private set

    fun record(event: AnalyticsEvent, sink: (AnalyticsEvent) -> Unit = ::append) {
        try {
            sink(event)
        } catch (_: Exception) {
            // Delivery is best effort, with no buffering for later replay.
        }
    }

    fun clear() { events = emptyList() }

    private fun append(event: AnalyticsEvent) {
        events = (events + event).takeLast(50)
    }
}

internal class MobileIntegration {
    private val sdk = FeedbackSdk()
    private var activeToken: Any? = null

    var http by mutableStateOf(HttpDemo())
        private set
    var httpEnabled by mutableStateOf(false)
        private set
    var fixture by mutableStateOf(HttpFixture.Success)
    var setup by mutableStateOf(FeedbackScenario())
    var interaction by mutableStateOf<FeedbackInteraction?>(null)
        private set
    var diagnostics by mutableStateOf<PlaygroundDiagnostics?>(null)
        private set
    var lastResult by mutableStateOf<FeedbackResult?>(null)
        private set
    var resultCount by mutableIntStateOf(0)
        private set
    var user by mutableStateOf<DemoUser?>(DemoUser.A)
        private set
    var config by mutableStateOf(ConfigFixture.Enabled)
        private set
    var notice by mutableStateOf<EntryNotice?>(null)
        private set
    var failAnalytics by mutableStateOf(false)
    val analytics = AnalyticsLedger()

    val canEnter: Boolean
        get() = user != null && config != ConfigFixture.Disabled

    fun chooseTransport(enabled: Boolean) {
        httpEnabled = enabled
        if (enabled) http.start()
    }

    fun receiveLink(uri: String?) {
        if (acceptsFeedbackLink(uri)) open(EntryOrigin.Link) else notice = EntryNotice.Invalid
    }

    fun open(origin: EntryOrigin) {
        val gate = blockedNotice()
        if (gate != null) {
            notice = gate
            return
        }
        if (interaction != null) {
            notice = EntryNotice.AlreadyOpen
            return
        }
        val endpoint = if (httpEnabled) http.endpoint(fixture) else null
        if (httpEnabled && endpoint == null) {
            notice = EntryNotice.TransportStarting
            return
        }
        notice = null

        val token = Any()
        val session = PlaygroundDiagnostics()
        activeToken = token
        val onDiagnostic: (FeedbackDiagnostic) -> Unit = diagnostic@{ event ->
            if (activeToken !== token) return@diagnostic
            session.record(event)
            when (event) {
                FeedbackDiagnostic.Opened -> track(AnalyticsEvent.Opened(origin))
                is FeedbackDiagnostic.AttemptStarted -> track(AnalyticsEvent.Started(event.number))
                is FeedbackDiagnostic.AttemptCompleted -> track(AnalyticsEvent.Completed(event.number, event.succeeded))
                else -> Unit
            }
        }
        val onResult: (FeedbackResult) -> Unit = result@{ result ->
            if (activeToken !== token) return@result
            activeToken = null
            session.record(result)
            track(AnalyticsEvent.Terminal(result))
            lastResult = result
            resultCount++
            interaction = null
            notice = null
        }
        val opened = if (endpoint == null) sdk.open(setup, onDiagnostic, onResult)
            else sdk.open(endpoint, onDiagnostic, onResult)
        checkNotNull(opened)
        lastResult = null
        diagnostics = session
        interaction = opened
    }

    fun applyConfig(value: ConfigFixture) {
        config = value
        notice = if (value == ConfigFixture.Disabled) blockedNotice() else null
        if (value == ConfigFixture.Disabled && revoke()) {
            track(AnalyticsEvent.Revoked)
            diagnostics = null
        }
    }

    fun switchUser(value: DemoUser?) {
        if (user == value) return
        revoke()
        user = value
        diagnostics = null
        lastResult = null
        resultCount = 0
        analytics.clear()
        notice = when {
            value == null -> EntryNotice.SignedOut
            config == ConfigFixture.Disabled -> EntryNotice.Disabled
            else -> null
        }
        failAnalytics = false
        http.close()
        http = HttpDemo()
        httpEnabled = false
        fixture = HttpFixture.Success
        setup = FeedbackScenario()
    }

    fun clearDiagnostics() { diagnostics = null }

    private fun track(event: AnalyticsEvent) {
        if (failAnalytics) analytics.record(event) { error("Synthetic sink unavailable") }
        else analytics.record(event)
    }

    private fun blockedNotice(): EntryNotice? = when {
        user == null -> EntryNotice.SignedOut
        config == ConfigFixture.Disabled -> EntryNotice.Disabled
        else -> null
    }

    private fun revoke(): Boolean {
        val target = interaction ?: return false
        activeToken = null
        interaction = null
        return sdk.abandon(target)
    }

    /** Release UI and transport state without losing process-owned access policy. */
    fun releaseTransientState() {
        revoke()
        activeToken = null
        http.close()
        http = HttpDemo()
        httpEnabled = false
        fixture = HttpFixture.Success
        setup = FeedbackScenario()
        diagnostics = null
        lastResult = null
        resultCount = 0
        notice = blockedNotice()
        failAnalytics = false
        analytics.clear()
    }
}
