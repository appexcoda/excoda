package app.excoda.ui.settings.registra

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.password
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.excoda.R
import app.excoda.data.registra.RegistraCheckState
import app.excoda.ui.CertificateAcceptanceDialog
import app.excoda.ui.LocalNetworkPermissionPanel
import app.excoda.ui.PermissionState
import app.excoda.ui.openAppSettings
import app.excoda.ui.registra.failureText
import app.excoda.ui.rememberLocalNetworkPermissionState
import app.excoda.ui.settings.components.SettingsCard
import kotlinx.coroutines.flow.drop

private object RegistraLayout {
    val SCREEN_PADDING = 20.dp
    val SECTION_GAP = 24.dp
    val FIELD_GAP = 12.dp
    val CARD_PADDING = 16.dp
    val BUTTON_GAP = 12.dp
    const val MASK_CHAR = '•'
}

@Composable
fun RegistraSectionContent(
    viewModel: RegistraSettingsViewModel,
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
            rationaleRes = R.string.registra_local_network_rationale,
            onRequest = permission.request,
            onOpenSettings = { context.openAppSettings() },
            modifier = modifier,
        )
        return
    }

    var showScanner by rememberSaveable { mutableStateOf(false) }

    RegistraForm(
        state = state,
        viewModel = viewModel,
        onScanQr = { showScanner = true },
        modifier = modifier,
    )

    state.certificate?.let { info ->
        CertificateAcceptanceDialog(
            info = info,
            onAccept = { viewModel.onCertificateAccepted() },
            onReject = { viewModel.onCertificateRejected() },
        )
    }

    if (showScanner) {
        QrScannerDialog(
            onDismiss = { showScanner = false },
            onScanned = { url, key ->
                showScanner = false
                viewModel.onScanResult(url, key)
            },
        )
    }
}

@Composable
private fun RegistraForm(
    state: RegistraSettingsUiState,
    viewModel: RegistraSettingsViewModel,
    onScanQr: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(RegistraLayout.SCREEN_PADDING),
        verticalArrangement = Arrangement.spacedBy(RegistraLayout.SECTION_GAP),
    ) {
        FieldsCard(state, viewModel)

        CheckControls(state, viewModel, onScanQr)
    }
}

@Composable
private fun FieldsCard(state: RegistraSettingsUiState, viewModel: RegistraSettingsViewModel) {
    SettingsCard(
        content = {
            Column(
                modifier = Modifier.padding(RegistraLayout.CARD_PADDING),
                verticalArrangement = Arrangement.spacedBy(RegistraLayout.FIELD_GAP),
            ) {
                RegistraField(
                    value = state.host,
                    label = stringResource(R.string.registra_host_label),
                    onValueChange = viewModel::onHostChange,
                )
                RegistraApiKeyField(
                    value = state.apiKey,
                    label = stringResource(R.string.registra_api_key_label),
                    onValueChange = viewModel::onApiKeyChange,
                )
            }
        },
    )
}

@Composable
private fun CheckControls(state: RegistraSettingsUiState, viewModel: RegistraSettingsViewModel, onScanQr: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(RegistraLayout.BUTTON_GAP)) {
        Row(horizontalArrangement = Arrangement.spacedBy(RegistraLayout.BUTTON_GAP)) {
            Button(onClick = onScanQr) {
                Text(text = stringResource(R.string.registra_scan_qr))
            }
            Button(
                onClick = viewModel::check,
                enabled = state.check != RegistraCheckState.Running,
            ) {
                Text(text = stringResource(R.string.registra_check_button))
            }
        }
        if (state.certificate == null) {
            CheckReport(state.check)
        }
        if (state.writeFailed) {
            Text(
                text = stringResource(R.string.registra_check_save_failed),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

@Composable
private fun CheckReport(state: RegistraCheckState) {
    when (state) {
        RegistraCheckState.Idle -> Unit

        RegistraCheckState.Running -> Text(
            text = stringResource(R.string.registra_check_running),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        is RegistraCheckState.Connected -> Text(
            text = stringResource(R.string.registra_check_connected, state.host),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        is RegistraCheckState.Failed -> Text(
            text = stringResource(
                R.string.registra_check_failed,
                failureText(LocalContext.current, state.reason, state.detail),
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )

        RegistraCheckState.NotConfigured -> Text(
            text = stringResource(R.string.registra_check_not_configured),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun RegistraField(value: String, label: String, onValueChange: (String) -> Unit) {
    val fieldState = rememberTextFieldState(value)
    var lastSent by remember(fieldState) { mutableStateOf(fieldState.text.toString()) }
    LaunchedEffect(value) {
        if (value != lastSent && fieldState.text.toString() != value) {
            fieldState.edit { replace(0, length, value) }
        }
    }
    LaunchedEffect(fieldState) {
        snapshotFlow { fieldState.text.toString() }
            .drop(1)
            .collect { text ->
                lastSent = text
                onValueChange(text)
            }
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

private val ApiKeyMask = OutputTransformation {
    replace(0, length, RegistraLayout.MASK_CHAR.toString().repeat(length))
}

@Composable
private fun RegistraApiKeyField(value: String, label: String, onValueChange: (String) -> Unit) {
    val fieldState = rememberTextFieldState(value)
    var lastSent by remember(fieldState) { mutableStateOf(fieldState.text.toString()) }
    LaunchedEffect(value) {
        if (value != lastSent && fieldState.text.toString() != value) {
            fieldState.edit { replace(0, length, value) }
        }
    }
    LaunchedEffect(fieldState) {
        snapshotFlow { fieldState.text.toString() }
            .drop(1)
            .collect { text ->
                lastSent = text
                onValueChange(text)
            }
    }
    OutlinedTextField(
        state = fieldState,
        label = { Text(label) },
        outputTransformation = ApiKeyMask,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
        lineLimits = TextFieldLineLimits.SingleLine,
        modifier = Modifier
            .fillMaxWidth()
            .semantics { password() },
    )
}
