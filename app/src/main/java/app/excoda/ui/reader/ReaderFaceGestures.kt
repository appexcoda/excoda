package app.excoda.ui.reader

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import app.excoda.ui.PermissionState
import app.excoda.ui.gestures.AutoEnableGesturesEffect
import app.excoda.ui.gestures.FaceGestureType
import app.excoda.ui.gestures.FaceGestures
import app.excoda.ui.gestures.GestureConfig
import app.excoda.ui.gestures.GestureLog
import app.excoda.ui.gestures.GestureToggle
import app.excoda.ui.gestures.SimpleFaceGestureHost
import app.excoda.ui.gestures.WithFaceGestures
import app.excoda.ui.gestures.pageTurnGestureHandler
import app.excoda.ui.gestures.rememberGestureToggle
import app.excoda.ui.settings.gestures.GestureSettings
import app.excoda.ui.settings.gestures.GestureSettingsRegistry

private object ReaderTags {
    const val TAG = "Reader"
}

private enum class ReaderGestureIntent {
    Auto,
    On,
    Off,
}

@Composable
fun ReaderFaceGestures(
    faceGestures: FaceGestures,
    fileUri: String,
    isDocumentReady: Boolean,
    onShowSnackbar: (String) -> Unit,
    permissionOverride: PermissionState? = null,
    content: @Composable (GestureSettings, GestureToggle) -> Unit,
) {
    var settings by remember(fileUri) { mutableStateOf<GestureSettings?>(null) }
    var gestureIntent by rememberSaveable(fileUri) { mutableStateOf(ReaderGestureIntent.Auto) }
    val toggle = rememberGestureToggle(
        faceGestures.controller,
        onUserToggle = { enabled ->
            gestureIntent = if (enabled) ReaderGestureIntent.On else ReaderGestureIntent.Off
        },
    )

    DisposableEffect(faceGestures) {
        onDispose {
            GestureLog.d(ReaderTags.TAG, "Disabling gestures on reader exit")
            faceGestures.controller.disable()
        }
    }

    LaunchedEffect(fileUri) {
        if (faceGestures.controller.isEnabled.value) {
            GestureLog.d(ReaderTags.TAG, "Disabling gestures due to document change")
            faceGestures.controller.disable()
        }
        faceGestures.controller.configure(supportsFaceGestures = true)
        val stored = faceGestures.store.readAll(
            GestureSettingsRegistry.SECTION_ID,
            GestureSettingsRegistry.values,
        )
        settings = GestureSettingsRegistry.read(stored)
    }

    LaunchedEffect(isDocumentReady) {
        if (!isDocumentReady && faceGestures.controller.isEnabled.value) {
            GestureLog.d(ReaderTags.TAG, "Disabling gestures while no page turn is allowed")
            faceGestures.controller.disable()
        }
    }

    val effective = settings ?: GestureSettings()

    AutoEnableGesturesEffect(
        controller = faceGestures.controller,
        autoEnableGestures = effective.autoEnableGestures || gestureIntent == ReaderGestureIntent.On,
        gestureConsentGiven = effective.gestureConsentGiven || gestureIntent == ReaderGestureIntent.On,
        gesturesConfigured = effective.hasUsableGesture(),
        fileUri = fileUri,
        isDocumentReady = isDocumentReady,
        manualDisable = gestureIntent == ReaderGestureIntent.Off,
    )

    WithFaceGestures(
        controller = faceGestures.controller,
        host = faceGestures.host,
        config = effective.engineConfig(faceGestures.config),
        filter = faceGestures.filter,
        showCameraPreview = effective.showCameraPreview,
        gesturesToDetect = effective.detectorSet(),
        headNodThresholds = effective.headNodPreset.thresholds,
        onShowSnackbar = onShowSnackbar,
        permissionOverride = permissionOverride,
        onUserDisabled = { gestureIntent = ReaderGestureIntent.Off },
        content = { content(effective, toggle) },
    )
}

@Composable
internal fun GesturePageTurnEffect(
    host: SimpleFaceGestureHost,
    forwardGesture: FaceGestureType,
    backwardGesture: FaceGestureType,
    playbackActive: Boolean = false,
    suppressed: Boolean = false,
    onNextPage: () -> Unit,
    onPreviousPage: () -> Unit,
) {
    val handler = remember(forwardGesture, backwardGesture, playbackActive, suppressed, onNextPage, onPreviousPage) {
        pageTurnGestureHandler(
            forwardGesture = forwardGesture,
            backwardGesture = backwardGesture,
            playbackActive = playbackActive,
            suppressed = suppressed,
            onNextPage = onNextPage,
            onPreviousPage = onPreviousPage,
        )
    }
    DisposableEffect(host, handler) {
        host.setGestureHandler(handler)
        onDispose { host.clearGestureHandler() }
    }
}

internal fun GestureSettings.detectorSet(): Set<FaceGestureType> = setOfNotNull(
    forwardGesture.takeIf { it != FaceGestureType.None },
    backwardGesture.takeIf { it != FaceGestureType.None },
)

internal fun GestureSettings.hasUsableGesture(): Boolean = detectorSet().isNotEmpty()

internal fun gesturesAllowed(documentReady: Boolean, annotating: Boolean, editing: Boolean): Boolean =
    documentReady && !annotating && !editing

internal fun GestureSettings.engineConfig(base: GestureConfig): GestureConfig = base.copy(delegateMode = delegateMode)
