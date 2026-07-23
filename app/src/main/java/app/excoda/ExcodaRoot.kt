package app.excoda

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.CallSuper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Camera
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.excoda.core.fab.FabMenu
import app.excoda.core.fab.FabMenuHost
import app.excoda.core.fab.FabMenuItem
import app.excoda.core.facegestures.FaceGestureController
import app.excoda.core.facegestures.FaceGestureHost
import app.excoda.core.facegestures.FaceTrackingIndicator
import app.excoda.core.facegestures.GestureConsentDialog
import app.excoda.core.facegestures.SimpleFaceGestureHost
import app.excoda.core.launcher.api.FileModule
import app.excoda.core.logging.LxLog
import app.excoda.core.ui.ExcodaTheme
import app.excoda.ui.GlobalSettingsDialog
import app.excoda.ui.MainScreen
import kotlinx.coroutines.launch

class OpenDocumentWithHint : ActivityResultContract<Pair<Array<String>, Uri?>, Uri?>() {
    @CallSuper
    override fun createIntent(context: Context, input: Pair<Array<String>, Uri?>): Intent {
        return Intent(Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType("*/*")
            .putExtra(Intent.EXTRA_MIME_TYPES, input.first)
            .apply {
                input.second?.let { putExtra(DocumentsContract.EXTRA_INITIAL_URI, it) }
            }
    }

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? {
        return if (intent == null || resultCode != android.app.Activity.RESULT_OK) null else intent.data
    }
}

@Composable
private fun ExcodaRootContent(
    shared: LauncherSharedViewModel,
    module: FileModule?,
    uri: String?,
    isModuleActive: Boolean,
    scope: kotlinx.coroutines.CoroutineScope,
    faceGestureHost: FaceGestureHost,
    faceGestureController: FaceGestureController,
    fabMenuHost: FabMenuHost,
    simpleFaceGestureHost: SimpleFaceGestureHost?,
    isCenterZoneHidden: Boolean,
    fabMenuBottomPadding: androidx.compose.ui.unit.Dp,
    onOpenFile: (Uri) -> Unit,
    onTakePersistablePermission: (Uri) -> Unit,
    onShowSettings: () -> Unit
) {
    Box {
        Scaffold(
            snackbarHost = { 
                SnackbarHost(
                    hostState = shared.snackbarHostState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    snackbar = { data ->
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            Snackbar(
                                modifier = Modifier
                                    .wrapContentWidth()
                                    .widthIn(max = 600.dp),
                                action = if (data.visuals.actionLabel != null) {
                                    {
                                        TextButton(
                                            onClick = { data.performAction() }
                                        ) {
                                            Text(data.visuals.actionLabel!!)
                                        }
                                    }
                                } else null
                            ) {
                                Text(
                                    text = data.visuals.message,
                                    modifier = Modifier.fillMaxWidth(),
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                ) 
            },
            floatingActionButton = {
                val isPdfModule = module?.descriptor?.displayName == "Native PDF"
                val isAlphaTabModule = module?.descriptor?.displayName == "AlphaTab"
                val indicatorPadding = if (isAlphaTabModule || isPdfModule) fabMenuBottomPadding + 10.dp else fabMenuBottomPadding
                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    FaceTrackingIndicator(
                        modifier = Modifier.padding(bottom = indicatorPadding),
                        isTracking = simpleFaceGestureHost?.isFaceTracking?.collectAsStateWithLifecycle()?.value
                            ?: false,
                        isVisible = faceGestureController.isEnabled.collectAsStateWithLifecycle().value,
                        isCenterZoneHidden = isCenterZoneHidden
                    )
                    if (!isPdfModule && !isAlphaTabModule) {
                        FabMenu(
                            host = fabMenuHost,
                            isGesturesEnabled = faceGestureController.isEnabled.collectAsStateWithLifecycle().value,
                            isCenterZoneHidden = isCenterZoneHidden,
                            bottomPadding = fabMenuBottomPadding
                        )
                    }
                }
            }
        ) { paddingValues ->
            Box(modifier = Modifier.fillMaxSize().padding(paddingValues)) {
                if (module != null && uri != null) {
                    LaunchedEffect(module, uri) {
                        shared.clearSaveCallback()
                    }
                    module.Content(
                        fileUri = uri,
                        faceGestureHost = faceGestureHost,
                        faceGestureController = faceGestureController,
                        fabMenuHost = fabMenuHost,
                        onShowSnackbar = { message, requireDismiss ->
                            LxLog.i("ExcodaRoot", "onShowSnackbar called: $message, requireDismiss=$requireDismiss")
                            shared.showSnackbar(message, requireDismiss)
                        },
                        onSwitchFile = { fileUri ->
                            LxLog.i("ExcodaRoot", "onSwitchFile called: $fileUri")
                            shared.requestFileSwitch(fileUri)
                        },
                        onRegisterSaveCallback = { callback ->
                            LxLog.i("ExcodaRoot", "Save callback registered")
                            shared.registerSaveCallback(callback)
                        },
                        onShowSettings = onShowSettings
                    )
                } else {
                    val mainViewModel: app.excoda.viewmodel.MainViewModel = hiltViewModel()
                    MainScreen(
                        viewModel = mainViewModel,
                        onFileClick = { fileUri ->
                            LxLog.i("ExcodaRoot", "File clicked from tab: $fileUri")
                            scope.launch {
                                val parsedUri = fileUri.toUri()

                                if (isModuleActive) {
                                    LxLog.i("ExcodaRoot", "Module active, triggering auto-save")
                                    shared.triggerSaveAndWait()
                                } else {
                                    LxLog.i("ExcodaRoot", "No module active, skipping auto-save")
                                }
                                onOpenFile(parsedUri)
                            }
                        },
                        onTakePersistablePermission = onTakePersistablePermission
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(with(LocalDensity.current) { WindowInsets.statusBars.getTop(this).toDp() })
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SyncingDialog() {
    BasicAlertDialog(onDismissRequest = {}) {
        Surface(
            shape = MaterialTheme.shapes.medium,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                CircularProgressIndicator(modifier = Modifier.size(48.dp))
                Spacer(modifier = Modifier.height(16.dp))
                Text(text = "Syncing...", style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PermissionRepairDialog(
    fileName: String?,
    onLocate: () -> Unit,
    onDismiss: () -> Unit
) {
    BasicAlertDialog(onDismissRequest = onDismiss) {
        Surface(
            shape = MaterialTheme.shapes.medium,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .padding(24.dp)
            ) {
                Text(
                    text = "Permission required",
                    style = MaterialTheme.typography.titleLarge
                )

                Spacer(Modifier.height(16.dp))

                Text(
                    "Android has restricted access to this file, likely due to a recent app reinstall or system update."
                )

                Spacer(Modifier.height(16.dp))

                Text(
                    "Please locate the following file:",
                    style = MaterialTheme.typography.bodyMedium
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                        .background(
                            MaterialTheme.colorScheme.surfaceVariant,
                            MaterialTheme.shapes.small
                        )
                        .padding(12.dp)
                ) {
                    Text(
                        text = fileName ?: "Calculating…",
                        fontWeight = FontWeight.Bold,
                        fontStyle = FontStyle.Italic,
                        color = MaterialTheme.colorScheme.primary,
                        fontSize = 16.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Spacer(Modifier.height(8.dp))

                Text(
                    "Tapping 'Locate' will open the folder. Look for this exact name.",
                    style = MaterialTheme.typography.bodySmall
                )

                Spacer(Modifier.height(24.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel")
                    }
                    Spacer(Modifier.width(8.dp))
                    TextButton(onClick = onLocate) {
                        Text("Locate")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExcodaRoot(
    state: LauncherState,
    onOpenFile: (Uri) -> Unit,
    onShowSettings: () -> Unit,
    onHideSettings: () -> Unit,
    onBackPress: () -> Boolean,
    onTakePersistablePermission: (Uri) -> Unit = {}
) {
    val shared: LauncherSharedViewModel = hiltViewModel()
    val faceGestureHost: FaceGestureHost = shared.faceGestureHost
    val simpleFaceGestureHost = faceGestureHost as? SimpleFaceGestureHost
    val faceGestureController: FaceGestureController = shared.faceGestureController
    val fabMenuHost: FabMenuHost = shared.fabMenuHost

    val scope = rememberCoroutineScope()
    var showGestureConsent by remember { mutableStateOf(false) }
    val gestureConsentGiven by shared.globalSettingsRepository.gestureConsentGiven.collectAsState(initial = false)

    val launcherViewModel: LauncherViewModel = hiltViewModel()
    val mainViewModel: app.excoda.viewmodel.MainViewModel = hiltViewModel()

    LaunchedEffect(Unit) {
        shared.fileSwitchRequests.collect { uri ->
            LxLog.i("ExcodaRoot", "File switch requested: $uri")
            if (uri == Uri.EMPTY) {
                LxLog.i("ExcodaRoot", "Empty URI received, closing module")
                scope.launch {
                    shared.triggerSaveAndWait()
                    onBackPress()
                }
            } else {
                onOpenFile(uri)
            }
        }
    }

    val isCenterZoneHidden by fabMenuHost.isCenterZoneHidden.collectAsStateWithLifecycle()

    val moduleInfo = when (val navState = state.navigationState) {
        is NavigationState.ModuleActive -> Pair(navState.module, navState.uri)
        is NavigationState.LauncherEmpty -> null
    }

    val module: FileModule? = moduleInfo?.first
    val uri: String? = moduleInfo?.second
    val isModuleActive = state.navigationState is NavigationState.ModuleActive

    BackHandler(enabled = isModuleActive) {
        LxLog.i("ExcodaRoot", "BackHandler triggered, calling triggerSaveAndWait")
        scope.launch {
            shared.triggerSaveAndWait()
            onBackPress()
        }
    }

    LaunchedEffect(state.errorMessage) {
        state.errorMessage?.let { message ->
            shared.showSnackbar(message, requireDismiss = true)
            launcherViewModel.clearError()
        }
    }

    LaunchedEffect(launcherViewModel, shared) {
        launcherViewModel.snackbarMessage.collect { message ->
            shared.showSnackbar(message, requireDismiss = true)
        }
    }

    val context = LocalContext.current

    val openDocumentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { selected ->
        selected?.let {
            val mimeType = context.contentResolver.getType(it)
            LxLog.i("ExcodaRoot", "File selected from FAB, MIME type: $mimeType")
            scope.launch {
                if (isModuleActive) {
                    LxLog.i("ExcodaRoot", "Module active, triggering auto-save")
                    shared.triggerSaveAndWait()
                } else {
                    LxLog.i("ExcodaRoot", "No module active, skipping auto-save")
                }
                onOpenFile(it)
            }
        }
    }

    val mimeTypes = arrayOf(
        "application/pdf",
        "application/octet-stream",
        "text/xml",
        "application/xml",
        "application/vnd.recordare.musicxml+xml",
        "application/vnd.recordare.musicxml",
        "application/gpx+xml",
        "application/vnd.recordare.musicxml.mscz"
    )

    val permissionRepairLauncher = rememberLauncherForActivityResult(
        OpenDocumentWithHint()
    ) { selected ->
        selected?.let { newUri ->
            val oldUri = state.pendingPermissionUri
            LxLog.i("ExcodaRoot", "Permission repair file selected: $newUri (Old: $oldUri)")
            
            onTakePersistablePermission(newUri)
            
            if (oldUri != null && oldUri != newUri) {
                LxLog.i("ExcodaRoot", "URI changed, updating references in tabs")
                mainViewModel.updateFileUri(oldUri.toString(), newUri.toString())
            }
            
            launcherViewModel.dismissPermissionDialog()
            onOpenFile(newUri)
        }
    }

    val openFileItem = remember(openDocumentLauncher) {
        FabMenuItem(
            id = "global-open-file",
            label = "Open file",
            icon = Icons.Rounded.FolderOpen,
            order = 0,
            onClick = {
                openDocumentLauncher.launch(mimeTypes)
            }
        )
    }

    val settingsItem = remember(onShowSettings) {
        FabMenuItem(
            id = "global-settings",
            label = "Settings",
            icon = Icons.Rounded.Settings,
            order = 11,
            onClick = {
                LxLog.d("Launcher", "Settings action tapped")
                onShowSettings()
            }
        )
    }

    var showRegistraDialog by remember { mutableStateOf(false) }
    val registraItem = remember {
        FabMenuItem(
            id = "global-registra",
            label = "Registra",
            icon = Icons.Rounded.Storage,
            order = 12,
            onClick = { showRegistraDialog = true }
        )
    }

    val syncItem = remember(shared) {
        FabMenuItem(
            id = "global-sync",
            label = "Sync",
            icon = Icons.Rounded.Sync,
            order = 13,
            onClick = { shared.triggerSync() }
        )
    }

    val faceGestureItem = remember(faceGestureController, gestureConsentGiven) {
        FabMenuItem(
            id = "face-gestures",
            label = "Gestures",
            icon = Icons.Rounded.Camera,
            order = 10,
            isToggle = true,
            isActive = faceGestureController.isEnabled,
            onClick = {
                if (!gestureConsentGiven) {
                    showGestureConsent = true
                } else {
                    faceGestureController.toggle()
                }
            }
        )
    }

    DisposableEffect(fabMenuHost, settingsItem, registraItem, syncItem, module, isModuleActive) {
        val isAlphaTabModule = module?.descriptor?.displayName == "AlphaTab"
        val isPdfModule = module?.descriptor?.displayName == "Native PDF"
        val shouldShowRegistra = !isAlphaTabModule && !isPdfModule

        if (shouldShowRegistra) {
            fabMenuHost.register(registraItem)
        }

        if (!isPdfModule) {
            fabMenuHost.register(settingsItem)
        }

        if (!isModuleActive) {
            fabMenuHost.register(syncItem)
        }

        onDispose {
            if (shouldShowRegistra) {
                fabMenuHost.unregister(registraItem.id)
            }
            if (!isPdfModule) {
                fabMenuHost.unregister(settingsItem.id)
            }
            fabMenuHost.unregister(syncItem.id)
        }
    }

    LaunchedEffect(isModuleActive) {
        if (!isModuleActive) {
            fabMenuHost.register(openFileItem)
        } else {
            fabMenuHost.unregister(openFileItem.id)
        }
    }

    LaunchedEffect(module?.descriptor, uri) {
        val supportsFaceGestures = module?.descriptor?.supportsFaceGestures == true

        if (faceGestureController.isEnabled.value) {
            LxLog.i("Launcher", "Disabling gestures due to file/module change")
            faceGestureController.disable()
        }

        faceGestureController.configure(supportsFaceGestures)
        fabMenuHost.unregister(faceGestureItem.id)
        val isPdfModule = module?.descriptor?.displayName == "Native PDF"
        val isAlphaTabModule = module?.descriptor?.displayName == "AlphaTab"
        if (supportsFaceGestures && uri != null && !isPdfModule && !isAlphaTabModule) {
            fabMenuHost.register(faceGestureItem)
        }

        fabMenuHost.setCenterZoneHidden(false)
    }

    ExcodaTheme(darkTheme = false) {
        BoxWithConstraints {
            val fabMenuBottomPadding = this.maxHeight * 0.03f

            ExcodaRootContent(
                shared = shared,
                module = module,
                uri = uri,
                isModuleActive = isModuleActive,
                scope = scope,
                faceGestureHost = faceGestureHost,
                faceGestureController = faceGestureController,
                fabMenuHost = fabMenuHost,
                simpleFaceGestureHost = simpleFaceGestureHost,
                isCenterZoneHidden = isCenterZoneHidden,
                fabMenuBottomPadding = fabMenuBottomPadding,
                onOpenFile = onOpenFile,
                onTakePersistablePermission = onTakePersistablePermission,
                onShowSettings = onShowSettings
            )
        }

        val isSyncing by shared.isSyncing.collectAsStateWithLifecycle()
        if (isSyncing) {
            SyncingDialog()
        }

        if (state.showModuleSettingsDialog && module != null && uri != null) {
            val contributors = module.settingsContributors()
            if (contributors.isNotEmpty()) {
                contributors.first().SettingsEntry(
                    fileUri = uri,
                    onClose = onHideSettings
                )
            }
        }

        if (state.showGlobalSettingsDialog) {
            GlobalSettingsDialog(
                repository = shared.globalSettingsRepository,
                registraConnectionChecker = shared.registraConnectionChecker,
                initialForwardGesture = state.initialForwardGesture ?: "MouthStretchRight",
                initialBackwardGesture = state.initialBackwardGesture ?: "MouthStretchLeft",
                initialShowCameraPreview = state.initialShowCameraPreview ?: true,
                initialAutoEnableGestures = state.initialAutoEnableGestures ?: false,
                initialDelegateMode = state.initialDelegateMode ?: "AUTO",
                initialRegistraHost = state.initialRegistraHost ?: "",
                initialRegistraApiKey = state.initialRegistraApiKey ?: "",
                onDismiss = onHideSettings
            )
        }

        if (showRegistraDialog) {
            app.excoda.features.registra.RegistraDialog(
                onDismiss = { showRegistraDialog = false },
                onPreview = { previewUri -> onOpenFile(previewUri) }
            )
        }

        if (showGestureConsent) {
            GestureConsentDialog(
                onAccept = {
                    scope.launch {
                        shared.globalSettingsRepository.setGestureConsentGiven(true)
                        faceGestureController.enable()
                        showGestureConsent = false
                    }
                },
                onDecline = { showGestureConsent = false }
            )
        }

        if (state.pendingPermissionUri != null) {
            val pendingUri = state.pendingPermissionUri
            var fileName by remember(pendingUri) { mutableStateOf<String?>(null) }
            
            LaunchedEffect(pendingUri) {
                fileName = try {
                    context.contentResolver.query(pendingUri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                        if (it.moveToFirst()) it.getString(0) else null
                    }
                } catch (_: Exception) {
                    pendingUri.path?.substringAfterLast('/')
                }
            }

            PermissionRepairDialog(
                fileName = fileName,
                onLocate = {
                    permissionRepairLauncher.launch(mimeTypes to pendingUri)
                },
                onDismiss = {
                    launcherViewModel.dismissPermissionDialog()
                }
            )
        }
    }
}
