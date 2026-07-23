package app.excoda.ui

import android.Manifest
import android.content.res.Configuration
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import app.excoda.core.facegestures.DelegateMode
import app.excoda.core.facegestures.FaceGestureType
import app.excoda.core.facegestures.GestureConsentDialog
import app.excoda.core.facegestures.calibration.HeadNodPreset
import app.excoda.core.settings.GlobalSettingsRepository
import app.excoda.core.settings.QrScannerDialog
import app.excoda.features.registra.CertificateInfo
import app.excoda.features.registra.ConnectionResult
import app.excoda.features.registra.RegistraConnectionChecker
import app.excoda.features.sync.SyncSettingsContributor
import kotlinx.coroutines.launch

enum class SettingsTab {
    GESTURES, SYNC, REGISTRA
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlobalSettingsDialog(
    repository: GlobalSettingsRepository,
    registraConnectionChecker: RegistraConnectionChecker,
    initialForwardGesture: String,
    initialBackwardGesture: String,
    initialShowCameraPreview: Boolean,
    initialAutoEnableGestures: Boolean,
    initialDelegateMode: String = "AUTO",
    initialRegistraHost: String,
    initialRegistraApiKey: String,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var selectedTab by remember { mutableStateOf(SettingsTab.GESTURES) }
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    val forwardGestureName by repository.forwardGestureName.collectAsState(initial = initialForwardGesture)
    var localForwardGesture by remember(forwardGestureName) { mutableStateOf(forwardGestureName) }
    var forwardExpanded by remember { mutableStateOf(false) }
    val backwardGestureName by repository.backwardGestureName.collectAsState(initial = initialBackwardGesture)
    var localBackwardGesture by remember(backwardGestureName) { mutableStateOf(backwardGestureName) }
    var backwardExpanded by remember { mutableStateOf(false) }
    val showCameraPreview by repository.showCameraPreview.collectAsState(initial = initialShowCameraPreview)
    var localShowCameraPreview by remember(showCameraPreview) { mutableStateOf(showCameraPreview) }
    val autoEnableGestures by repository.autoEnableGestures.collectAsState(initial = initialAutoEnableGestures)
    var localAutoEnableGestures by remember(autoEnableGestures) { mutableStateOf(autoEnableGestures) }
    val delegateModeName by repository.delegateMode.collectAsState(initial = initialDelegateMode)
    var localDelegateMode by remember(delegateModeName) {
        mutableStateOf(
            try { DelegateMode.valueOf(delegateModeName) } catch (e: Exception) { DelegateMode.AUTO }
        )
    }
    var delegateModeExpanded by remember { mutableStateOf(false) }
    val gestureConsentGiven by repository.gestureConsentGiven.collectAsState(initial = false)
    var showGestureConsent by remember { mutableStateOf(false) }
    var showCalibrationWizard by rememberSaveable { mutableStateOf(false) }
    val headNodPresetName by repository.headNodPreset.collectAsState(initial = HeadNodPreset.Normal.name)
    var localHeadNodPreset by remember(headNodPresetName) {
        mutableStateOf(HeadNodPreset.entries.find { it.name == headNodPresetName } ?: HeadNodPreset.Normal)
    }
    var headNodPresetExpanded by remember { mutableStateOf(false) }

    if (showCalibrationWizard) {
        app.excoda.core.facegestures.calibration.GestureCalibrationWizard(
            onDismiss = { showCalibrationWizard = false }
        )
        return
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            scope.launch {
                repository.setAutoEnableGestures(true)
                localAutoEnableGestures = true
            }
        } else {
            scope.launch {
                snackbarHostState.showSnackbar("Camera permission is required for auto-enable gestures")
            }
        }
    }

    val registraHost by repository.registraHost.collectAsState(initial = initialRegistraHost)
    val registraApiKey by repository.registraApiKey.collectAsState(initial = initialRegistraApiKey)
    var localRegistraHost by remember(registraHost) { mutableStateOf(registraHost) }
    var localRegistraApiKey by remember(registraApiKey) { mutableStateOf(registraApiKey) }
    var isChecking by remember { mutableStateOf(false) }
    var checkPassed by remember { mutableStateOf(false) }
    var showQrScanner by remember { mutableStateOf(false) }
    var showCertDialog by remember { mutableStateOf(false) }
    var pendingCertInfo by remember { mutableStateOf<CertificateInfo?>(null) }
    var pendingCertContinuation by remember { mutableStateOf<((Boolean) -> Unit)?>(null) }

    val canCloseDialog = remember(selectedTab, localRegistraHost, localRegistraApiKey, checkPassed) {
        if (selectedTab != SettingsTab.REGISTRA) {
            true
        } else {
            (localRegistraHost.isBlank() && localRegistraApiKey.isBlank()) ||
                    (localRegistraHost.isNotBlank() && localRegistraApiKey.isNotBlank() && checkPassed)
        }
    }

    val handleDismiss: () -> Unit = {
        if (canCloseDialog) {
            scope.launch {
                if (localRegistraHost.isBlank() && localRegistraApiKey.isBlank()) {
                    repository.setRegistraHost("")
                    repository.setRegistraApiKey("")
                }
            }
            onDismiss()
        } else {
            scope.launch {
                snackbarHostState.showSnackbar("Check connection first")
            }
        }
    }

    BasicAlertDialog(
        onDismissRequest = handleDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.9f)
                .fillMaxHeight(if (isLandscape) 0.9f else 0.7f),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Scaffold(
                topBar = {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Settings",
                                style = MaterialTheme.typography.headlineSmall
                            )
                            IconButton(onClick = handleDismiss) {
                                Icon(Icons.Rounded.Clear, "Close")
                            }
                        }
                        PrimaryTabRow(selectedTabIndex = selectedTab.ordinal) {
                            Tab(
                                selected = selectedTab == SettingsTab.GESTURES,
                                onClick = { selectedTab = SettingsTab.GESTURES },
                                text = { Text("Gestures") }
                            )
                            Tab(
                                selected = selectedTab == SettingsTab.SYNC,
                                onClick = { selectedTab = SettingsTab.SYNC },
                                text = { Text("Sync") }
                            )
                            Tab(
                                selected = selectedTab == SettingsTab.REGISTRA,
                                onClick = { selectedTab = SettingsTab.REGISTRA },
                                text = { Text("Registra") }
                            )
                        }
                    }
                },
                snackbarHost = { SnackbarHost(snackbarHostState) }
            ) { padding ->
                Box(
                    modifier = Modifier
                        .padding(padding)
                        .padding(16.dp)
                ) {
                    when (selectedTab) {
                        SettingsTab.GESTURES -> GesturesTab(
                            delegateMode = localDelegateMode,
                            onDelegateModeChange = { mode ->
                                localDelegateMode = mode
                                scope.launch { repository.setDelegateMode(mode.name) }
                            },
                            delegateModeExpanded = delegateModeExpanded,
                            onDelegateModeExpandedChange = { delegateModeExpanded = it },
                            localForwardGesture = localForwardGesture,
                            onForwardGestureChange = {
                                localForwardGesture = it
                                scope.launch { repository.setForwardGestureName(it) }
                                if (it != "None" && it == localBackwardGesture) {
                                    localBackwardGesture = "None"
                                    scope.launch { repository.setBackwardGestureName("None") }
                                }
                            },
                            forwardExpanded = forwardExpanded,
                            onForwardExpandedChange = { forwardExpanded = it },
                            localBackwardGesture = localBackwardGesture,
                            onBackwardGestureChange = {
                                localBackwardGesture = it
                                scope.launch { repository.setBackwardGestureName(it) }
                                if (it != "None" && it == localForwardGesture) {
                                    localForwardGesture = "None"
                                    scope.launch { repository.setForwardGestureName("None") }
                                }
                            },
                            backwardExpanded = backwardExpanded,
                            onBackwardExpandedChange = { backwardExpanded = it },
                            headNodPreset = localHeadNodPreset,
                            onHeadNodPresetChange = { preset ->
                                localHeadNodPreset = preset
                                scope.launch { repository.setHeadNodPreset(preset.name) }
                            },
                            headNodPresetExpanded = headNodPresetExpanded,
                            onHeadNodPresetExpandedChange = { headNodPresetExpanded = it },
                            showCameraPreview = localShowCameraPreview,
                            onShowCameraPreviewChange = {
                                localShowCameraPreview = it
                                scope.launch { repository.setShowCameraPreview(it) }
                            },
                            autoEnableGestures = localAutoEnableGestures,
                            onAutoEnableGesturesChange = { enabled ->
                                if (enabled && !gestureConsentGiven) {
                                    showGestureConsent = true
                                } else if (enabled) {
                                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                } else {
                                    localAutoEnableGestures = false
                                    scope.launch { repository.setAutoEnableGestures(false) }
                                }
                            },
                            onCalibrateGestures = { showCalibrationWizard = true }
                        )
                        SettingsTab.REGISTRA -> RegistraTab(
                            localHost = localRegistraHost,
                            onHostChange = {
                                localRegistraHost = it
                                checkPassed = false
                            },
                            localApiKey = localRegistraApiKey,
                            onApiKeyChange = {
                                localRegistraApiKey = it
                                checkPassed = false
                            },
                            isChecking = isChecking,
                            onCheck = {
                                scope.launch {
                                    isChecking = true
                                    val result = registraConnectionChecker.checkConnection(
                                        localRegistraHost,
                                        localRegistraApiKey,
                                        onCertificateNeedsAcceptance = { certInfo ->
                                            pendingCertInfo = certInfo
                                            showCertDialog = true
                                            kotlinx.coroutines.suspendCancellableCoroutine { continuation ->
                                                pendingCertContinuation = { accepted ->
                                                    continuation.resumeWith(Result.success(accepted))
                                                    pendingCertContinuation = null
                                                }
                                            }
                                        }
                                    )
                                    isChecking = false
                                    when (result) {
                                        is ConnectionResult.Success -> {
                                            checkPassed = true
                                            repository.setRegistraHost(localRegistraHost)
                                            repository.setRegistraApiKey(localRegistraApiKey)
                                            snackbarHostState.showSnackbar("Connection ok, saved")
                                        }

                                        is ConnectionResult.Error -> {
                                            checkPassed = false
                                            snackbarHostState.showSnackbar("Failed: ${result.message}")
                                        }
                                    }
                                }
                            },
                            onScanQr = {
                                showQrScanner = true
                            }
                        )
                        SettingsTab.SYNC -> {
                            SyncSettingsContributor.SettingsEntry(
                                fileUri = "",
                                onClose = handleDismiss
                            )
                        }
                    }
                }
            }
        }
    }

    if (showQrScanner) {
        QrScannerDialog(
            onDismiss = { showQrScanner = false },
            onScanned = { url, apiKey ->
                localRegistraHost = url
                localRegistraApiKey = apiKey
                checkPassed = false
            }
        )
    }

    if (showCertDialog && pendingCertInfo != null) {
        CertificateAcceptanceDialog(
            certInfo = pendingCertInfo!!,
            onAccept = {
                showCertDialog = false
                pendingCertContinuation?.invoke(true)
            },
            onReject = {
                showCertDialog = false
                pendingCertContinuation?.invoke(false)
            }
        )
    }

    if (showGestureConsent) {
        GestureConsentDialog(
            onAccept = {
                scope.launch {
                    repository.setGestureConsentGiven(true)
                    showGestureConsent = false
                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                }
            },
            onDecline = {
                showGestureConsent = false
                localAutoEnableGestures = false
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GesturesTab(
    delegateMode: DelegateMode,
    onDelegateModeChange: (DelegateMode) -> Unit,
    delegateModeExpanded: Boolean,
    onDelegateModeExpandedChange: (Boolean) -> Unit,
    localForwardGesture: String,
    onForwardGestureChange: (String) -> Unit,
    forwardExpanded: Boolean,
    onForwardExpandedChange: (Boolean) -> Unit,
    localBackwardGesture: String,
    onBackwardGestureChange: (String) -> Unit,
    backwardExpanded: Boolean,
    onBackwardExpandedChange: (Boolean) -> Unit,
    headNodPreset: HeadNodPreset,
    onHeadNodPresetChange: (HeadNodPreset) -> Unit,
    headNodPresetExpanded: Boolean,
    onHeadNodPresetExpandedChange: (Boolean) -> Unit,
    showCameraPreview: Boolean,
    onShowCameraPreviewChange: (Boolean) -> Unit,
    autoEnableGestures: Boolean,
    onAutoEnableGesturesChange: (Boolean) -> Unit,
    onCalibrateGestures: () -> Unit
) {
    val forwardGesture = remember(localForwardGesture) { FaceGestureType.valueOf(localForwardGesture) }
    val backwardGesture = remember(localBackwardGesture) { FaceGestureType.valueOf(localBackwardGesture) }
    val forwardOptions = remember(localForwardGesture) {
        FaceGestureType.entries.filter {
            it.name != localForwardGesture
        }
    }
    val backwardOptions = remember(localBackwardGesture) {
        FaceGestureType.entries.filter {
            it.name != localBackwardGesture
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "Hardware acceleration",
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(bottom = 8.dp)
            )
            ExposedDropdownMenuBox(
                expanded = delegateModeExpanded,
                onExpandedChange = onDelegateModeExpandedChange
            ) {
                OutlinedTextField(
                    value = delegateMode.displayName,
                    onValueChange = {},
                    readOnly = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled = true),
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = delegateModeExpanded) },
                    colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors()
                )
                ExposedDropdownMenu(
                    expanded = delegateModeExpanded,
                    onDismissRequest = { onDelegateModeExpandedChange(false) }
                ) {
                    DelegateMode.entries.forEach { mode ->
                        DropdownMenuItem(
                            text = { Text(mode.displayName) },
                            onClick = {
                                onDelegateModeChange(mode)
                                onDelegateModeExpandedChange(false)
                            }
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = showCameraPreview,
                onCheckedChange = onShowCameraPreviewChange
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Show camera preview",
                style = MaterialTheme.typography.bodyLarge
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = autoEnableGestures,
                onCheckedChange = onAutoEnableGesturesChange
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Auto-enable gestures",
                style = MaterialTheme.typography.bodyLarge
            )
        }

        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "Forward gesture",
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(bottom = 8.dp)
            )
            ExposedDropdownMenuBox(
                expanded = forwardExpanded,
                onExpandedChange = onForwardExpandedChange
            ) {
                OutlinedTextField(
                    value = forwardGesture.displayName,
                    onValueChange = {},
                    readOnly = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled = true),
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = forwardExpanded) },
                    colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors()
                )
                ExposedDropdownMenu(
                    expanded = forwardExpanded,
                    onDismissRequest = { onForwardExpandedChange(false) }
                ) {
                    forwardOptions.forEach { gesture ->
                        DropdownMenuItem(
                            text = { Text(gesture.displayName) },
                            onClick = {
                                onForwardGestureChange(gesture.name)
                                onForwardExpandedChange(false)
                            }
                        )
                    }
                }
            }
        }

        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "Backward gesture",
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(bottom = 8.dp)
            )
            ExposedDropdownMenuBox(
                expanded = backwardExpanded,
                onExpandedChange = onBackwardExpandedChange
            ) {
                OutlinedTextField(
                    value = backwardGesture.displayName,
                    onValueChange = {},
                    readOnly = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled = true),
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = backwardExpanded) },
                    colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors()
                )
                ExposedDropdownMenu(
                    expanded = backwardExpanded,
                    onDismissRequest = { onBackwardExpandedChange(false) }
                ) {
                    backwardOptions.forEach { gesture ->
                        DropdownMenuItem(
                            text = { Text(gesture.displayName) },
                            onClick = {
                                onBackwardGestureChange(gesture.name)
                                onBackwardExpandedChange(false)
                            }
                        )
                    }
                }
            }
        }

        if (forwardGesture == FaceGestureType.HeadNod || backwardGesture == FaceGestureType.HeadNod) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Head nod mode",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                ExposedDropdownMenuBox(
                    expanded = headNodPresetExpanded,
                    onExpandedChange = onHeadNodPresetExpandedChange
                ) {
                    OutlinedTextField(
                        value = headNodPreset.displayName,
                        onValueChange = {},
                        readOnly = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled = true),
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = headNodPresetExpanded) },
                        colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors()
                    )
                    ExposedDropdownMenu(
                        expanded = headNodPresetExpanded,
                        onDismissRequest = { onHeadNodPresetExpandedChange(false) }
                    ) {
                        HeadNodPreset.entries.forEach { preset ->
                            DropdownMenuItem(
                                text = { Text(preset.displayName) },
                                onClick = {
                                    onHeadNodPresetChange(preset)
                                    onHeadNodPresetExpandedChange(false)
                                }
                            )
                        }
                    }
                }
            }
        }

        if (false) {
            Button(
                onClick = onCalibrateGestures,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Calibrate gestures")
            }
        }
    }
}

@Composable
private fun RegistraTab(
    localHost: String,
    onHostChange: (String) -> Unit,
    localApiKey: String,
    onApiKeyChange: (String) -> Unit,
    isChecking: Boolean,
    onCheck: () -> Unit,
    onScanQr: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OutlinedTextField(
            value = localHost,
            onValueChange = onHostChange,
            label = { Text("Registra host") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            placeholder = { Text("https://192.168.1.100:8080") },
            trailingIcon = {
                if (localHost.isNotBlank()) {
                    IconButton(onClick = { onHostChange("") }) {
                        Icon(Icons.Rounded.Clear, "Clear")
                    }
                }
            }
        )

        OutlinedTextField(
            value = localApiKey,
            onValueChange = onApiKeyChange,
            label = { Text("Registra API key") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            trailingIcon = {
                if (localApiKey.isNotBlank()) {
                    IconButton(onClick = { onApiKeyChange("") }) {
                        Icon(Icons.Rounded.Clear, "Clear")
                    }
                }
            }
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onCheck,
                modifier = Modifier.weight(1f),
                enabled = !isChecking && localHost.isNotBlank() && localApiKey.isNotBlank()
            ) {
                if (isChecking) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Checking...")
                } else {
                    Text("Check")
                }
            }
            OutlinedButton(
                onClick = onScanQr,
                enabled = !isChecking
            ) {
                Icon(
                    Icons.Rounded.QrCodeScanner,
                    contentDescription = "Scan QR",
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Scan QR")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CertificateAcceptanceDialog(
    certInfo: CertificateInfo,
    onAccept: () -> Unit,
    onReject: () -> Unit
) {
    BasicAlertDialog(
        onDismissRequest = onReject
    ) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = "Accept Certificate?",
                    style = MaterialTheme.typography.headlineSmall
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Server: ${certInfo.host}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        "Subject: ${certInfo.subject}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        "Issuer: ${certInfo.issuer}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        "Valid: ${certInfo.validFrom} to ${certInfo.validTo}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        "Fingerprint (SHA-256):",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        certInfo.fingerprint,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onReject) {
                        Text("Reject")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    TextButton(onClick = onAccept) {
                        Text("Accept")
                    }
                }
            }
        }
    }
}