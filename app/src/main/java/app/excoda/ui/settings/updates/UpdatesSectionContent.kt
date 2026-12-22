package app.excoda.ui.settings.updates

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.excoda.R
import app.excoda.data.updates.UpdateFailureReason
import app.excoda.data.updates.UpdateRelease
import app.excoda.ui.settings.components.SettingsCard
import app.excoda.ui.settings.components.SettingsSectionLabel
import com.mikepenz.markdown.m3.Markdown

private object UpdatesLayout {
    val SCREEN_PADDING = 20.dp
    val SECTION_GAP = 24.dp
    val LABEL_GAP = 10.dp
    val CARD_PADDING = 16.dp
    val BUTTON_GAP = 12.dp
    val NOTE_GAP = 8.dp
    const val DATE_LENGTH = 10
}

@Composable
fun UpdatesSectionContent(viewModel: UpdatesSettingsViewModel, modifier: Modifier = Modifier) {
    val state = viewModel.uiState.collectAsStateWithLifecycle().value

    if (!state.loaded) {
        Box(modifier.fillMaxSize())
        return
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(UpdatesLayout.SCREEN_PADDING),
        verticalArrangement = Arrangement.spacedBy(UpdatesLayout.SECTION_GAP),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(UpdatesLayout.LABEL_GAP)) {
            SettingsSectionLabel(stringResource(R.string.updates_version_label))
            SettingsCard(
                content = {
                    Column(modifier = Modifier.padding(UpdatesLayout.CARD_PADDING)) {
                        if (state.currentVersion.isBlank()) {
                            Text(
                                text = stringResource(R.string.updates_check_version_unknown),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                        } else {
                            Text(
                                text = state.currentVersion,
                                style = MaterialTheme.typography.bodyLarge,
                            )
                        }
                    }
                },
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(UpdatesLayout.LABEL_GAP)) {
            SettingsSectionLabel(stringResource(R.string.updates_check_label))
            CheckCard(state, viewModel)
        }
    }
}

@Composable
private fun CheckCard(state: UpdatesSettingsUiState, viewModel: UpdatesSettingsViewModel) {
    SettingsCard(
        content = {
            Column(
                modifier = Modifier.padding(UpdatesLayout.CARD_PADDING),
                verticalArrangement = Arrangement.spacedBy(UpdatesLayout.BUTTON_GAP),
            ) {
                Button(
                    onClick = viewModel::check,
                    enabled = state.check != UpdatesCheckState.Running,
                ) {
                    Text(text = stringResource(R.string.updates_check_button))
                }
                CheckReport(state.check)
            }
        },
    )
}

@Composable
private fun CheckReport(state: UpdatesCheckState) {
    when (state) {
        UpdatesCheckState.Idle -> Unit

        UpdatesCheckState.Running -> ReportText(
            text = stringResource(R.string.updates_check_running),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        UpdatesCheckState.UpToDate -> ReportText(
            text = stringResource(R.string.updates_check_up_to_date),
            color = MaterialTheme.colorScheme.primary,
        )

        UpdatesCheckState.VersionUnknown -> ReportText(
            text = stringResource(R.string.updates_check_version_unknown),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        is UpdatesCheckState.Failed -> ReportText(
            text = stringResource(R.string.updates_check_failed, failureText(state.reason)),
            color = MaterialTheme.colorScheme.error,
        )

        is UpdatesCheckState.Available -> ReleaseReport(state.release)
    }
}

@Composable
private fun ReleaseReport(release: UpdateRelease) {
    val uriHandler = LocalUriHandler.current
    var openFailed by rememberSaveable(release.url) { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(UpdatesLayout.NOTE_GAP)) {
        Text(
            text = stringResource(R.string.updates_check_available, release.version),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        if (release.name.isNotBlank()) {
            Text(text = release.name, style = MaterialTheme.typography.titleMedium)
        }
        if (release.publishedAt.isNotBlank()) {
            ReportText(
                text = stringResource(
                    R.string.updates_published,
                    release.publishedAt.take(UpdatesLayout.DATE_LENGTH),
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (release.notes.isNotBlank()) {
            Markdown(content = release.notes, modifier = Modifier.fillMaxWidth())
        }
        if (release.url.isNotBlank()) {
            TextButton(onClick = { openFailed = !uriHandler.tryOpenUri(release.url) }) {
                Text(text = stringResource(R.string.updates_check_open))
            }
        }
        if (openFailed) {
            ReportText(
                text = stringResource(R.string.updates_open_failed),
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

private fun UriHandler.tryOpenUri(uri: String): Boolean = try {
    openUri(uri)
    true
} catch (_: Exception) {
    false
}

@Composable
private fun ReportText(text: String, color: Color) {
    Text(text = text, style = MaterialTheme.typography.bodySmall, color = color)
}

@Composable
private fun failureText(reason: UpdateFailureReason): String = stringResource(
    when (reason) {
        UpdateFailureReason.UNREACHABLE -> R.string.updates_reason_unreachable
        UpdateFailureReason.TIMEOUT -> R.string.updates_reason_timeout
        UpdateFailureReason.TLS -> R.string.updates_reason_tls
        UpdateFailureReason.SERVER -> R.string.updates_reason_server
        UpdateFailureReason.MALFORMED -> R.string.updates_reason_malformed
    },
)
