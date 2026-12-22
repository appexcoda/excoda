package app.excoda.ui.settings.sync

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.password
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.excoda.R
import app.excoda.ui.LocalNetworkPermissionPanel
import app.excoda.ui.PermissionState
import app.excoda.ui.openAppSettings
import app.excoda.ui.rememberLocalNetworkPermissionState
import app.excoda.ui.settings.components.SettingsCard
import app.excoda.ui.settings.components.SettingsSectionLabel
import kotlinx.coroutines.flow.drop

private object SyncLayout {
    val SCREEN_PADDING = 20.dp
    val SECTION_GAP = 24.dp
    val LABEL_GAP = 10.dp
    val FIELD_GAP = 12.dp
    val CARD_PADDING = 16.dp
    const val MASK_CHAR = '•'
}

@Composable
fun SyncSectionContent(
    viewModel: SyncSettingsViewModel,
    modifier: Modifier = Modifier,
    permissionOverride: PermissionState? = null,
) {
    val state = viewModel.uiState.collectAsStateWithLifecycle().value
    val context = LocalContext.current
    val permission = permissionOverride ?: rememberLocalNetworkPermissionState()

    if (!state.loaded) {
        Box(modifier.fillMaxSize())
        return
    }

    if (!permission.granted) {
        LocalNetworkPermissionPanel(
            phase = permission.phase,
            rationaleRes = R.string.sync_local_network_rationale,
            onRequest = permission.request,
            onOpenSettings = { context.openAppSettings() },
            modifier = modifier,
        )
        return
    }

    SyncSettingsForm(state = state, viewModel = viewModel, modifier = modifier)
}

@Composable
private fun SyncSettingsForm(
    state: SyncSettingsUiState,
    viewModel: SyncSettingsViewModel,
    modifier: Modifier = Modifier,
) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let(viewModel::onFolderPicked)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(SyncLayout.SCREEN_PADDING),
        verticalArrangement = Arrangement.spacedBy(SyncLayout.SECTION_GAP),
    ) {
        SyncCredentialCard(state, viewModel)

        Column(verticalArrangement = Arrangement.spacedBy(SyncLayout.LABEL_GAP)) {
            SettingsSectionLabel(stringResource(R.string.sync_local_folder_label))
            SyncFolderRow(state = state, onPick = { picker.launch(null) })
        }

        Column(verticalArrangement = Arrangement.spacedBy(SyncLayout.LABEL_GAP)) {
            Button(
                onClick = { viewModel.onTest() },
                enabled = state.test != SyncTestState.Running,
            ) {
                Text(
                    text = stringResource(R.string.sync_test_button),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            state.test.report()?.let { report ->
                Text(
                    text = report,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (state.writeFailed || state.folderWriteFailed) {
                Text(
                    text = stringResource(R.string.sync_save_failed),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun SyncTestState.report(): String? = when (this) {
    SyncTestState.Idle -> null
    SyncTestState.Running -> stringResource(R.string.sync_test_running)
    SyncTestState.Failed -> stringResource(R.string.sync_test_failed)
    SyncTestState.NotConfigured -> stringResource(R.string.sync_test_not_configured)
    SyncTestState.LocalNetworkNotGranted -> stringResource(R.string.sync_test_local_network_not_granted)
    is SyncTestState.Connected -> stringResource(R.string.sync_test_connected, host)
}

@Composable
private fun SyncFolderRow(state: SyncSettingsUiState, onPick: () -> Unit) {
    val label = when {
        state.folderLabelPending -> stringResource(R.string.sync_local_folder_reading)
        state.folderLabel.isNotEmpty() -> state.folderLabel
        state.settings.localFolder.isNotEmpty() -> stringResource(R.string.sync_local_folder_unnamed)
        else -> stringResource(R.string.sync_local_folder_choose)
    }
    SettingsCard(content = {
        ListItem(
            leadingContent = {
                Icon(painter = painterResource(R.drawable.ic_folder_open), contentDescription = null)
            },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            modifier = Modifier.clickable(onClick = onPick),
        ) {
            Text(label)
        }
    })
}

@Composable
private fun SyncCredentialCard(state: SyncSettingsUiState, viewModel: SyncSettingsViewModel) {
    SettingsCard(content = {
        Column(
            modifier = Modifier.padding(SyncLayout.CARD_PADDING),
            verticalArrangement = Arrangement.spacedBy(SyncLayout.FIELD_GAP),
        ) {
            SyncField(
                value = state.settings.server,
                label = stringResource(R.string.sync_server_label),
                onValueChange = viewModel::onServerChange,
            )
            SyncField(
                value = state.settings.username,
                label = stringResource(R.string.sync_username_label),
                onValueChange = viewModel::onUsernameChange,
            )
            SyncPasswordField(
                value = state.settings.password,
                label = stringResource(R.string.sync_password_label),
                onValueChange = viewModel::onPasswordChange,
            )
            SyncField(
                value = state.settings.remoteFolder,
                label = stringResource(R.string.sync_remote_folder_label),
                onValueChange = viewModel::onRemoteFolderChange,
            )
        }
    })
}

@Composable
private fun SyncField(value: String, label: String, onValueChange: (String) -> Unit) {
    val fieldState = rememberTextFieldState(value)
    LaunchedEffect(fieldState) {
        snapshotFlow { fieldState.text.toString() }
            .drop(1)
            .collect { onValueChange(it) }
    }
    OutlinedTextField(
        state = fieldState,
        label = { Text(label) },
        lineLimits = TextFieldLineLimits.SingleLine,
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
            keyboardType = KeyboardType.Uri,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}

private val PasswordMask = OutputTransformation {
    replace(0, length, SyncLayout.MASK_CHAR.toString().repeat(length))
}

@Composable
private fun SyncPasswordField(value: String, label: String, onValueChange: (String) -> Unit) {
    val fieldState = rememberTextFieldState(value)
    LaunchedEffect(fieldState) {
        snapshotFlow { fieldState.text.toString() }
            .drop(1)
            .collect { onValueChange(it) }
    }
    OutlinedTextField(
        state = fieldState,
        label = { Text(label) },
        outputTransformation = PasswordMask,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
        lineLimits = TextFieldLineLimits.SingleLine,
        modifier = Modifier
            .fillMaxWidth()
            .semantics { password() },
    )
}
