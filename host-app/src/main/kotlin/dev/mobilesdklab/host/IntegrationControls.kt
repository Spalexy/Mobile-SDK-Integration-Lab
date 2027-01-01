package dev.mobilesdklab.host

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.mobilesdklab.feedback.FeedbackSdk

@Composable
internal fun IntegrationControls(model: MobileIntegration, modifier: Modifier) {
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.integration_controls), style = MaterialTheme.typography.headlineSmall)
        Text(stringResource(R.string.sdk_version, FeedbackSdk.VERSION))
        TextButton(onClick = { model.controlsVisible = false }) {
            Text(stringResource(R.string.leave_integration_controls))
        }
        Text(stringResource(R.string.config_title), style = MaterialTheme.typography.titleMedium)
        ScenarioOptions(ConfigFixture.entries, model.config, model::applyConfig) { it.label }
        Text(stringResource(R.string.session_title), style = MaterialTheme.typography.titleMedium)
        ScenarioOptions(DemoUser.entries + listOf(null), model.user, model::switchUser) {
            it?.label ?: R.string.user_signed_out
        }
        Text(stringResource(R.string.analytics_title), style = MaterialTheme.typography.titleMedium)
        ScenarioOptions(listOf(false, true), model.failAnalytics, { model.failAnalytics = it }) {
            if (it) R.string.analytics_fail else R.string.analytics_available
        }
        Text(stringResource(R.string.analytics_count, model.analytics.events.size))
        model.analytics.events.forEach { event ->
            Text(analyticsLabel(event))
        }
    }
}

@Composable
private fun analyticsLabel(event: AnalyticsEvent): String = when (event) {
    is AnalyticsEvent.Opened -> stringResource(
        if (event.origin == EntryOrigin.Link) R.string.analytics_open_link else R.string.analytics_open_button,
    )
    is AnalyticsEvent.Started -> stringResource(R.string.analytics_started, event.attempt)
    is AnalyticsEvent.Completed -> stringResource(
        if (event.succeeded) R.string.analytics_succeeded else R.string.analytics_failed,
        event.attempt,
    )
    is AnalyticsEvent.Terminal -> stringResource(R.string.analytics_terminal, resultLabel(event.result))
    AnalyticsEvent.Revoked -> stringResource(R.string.analytics_revoked)
}
