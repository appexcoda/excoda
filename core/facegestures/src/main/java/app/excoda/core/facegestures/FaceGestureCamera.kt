package app.excoda.core.facegestures

import android.Manifest
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.excoda.core.facegestures.calibration.GestureCalibration
import app.excoda.core.facegestures.calibration.GestureCalibrationViewModel
import app.excoda.core.logging.LxLog
import app.excoda.core.settings.GlobalSettingsViewModel

@Composable
fun FaceGestureCamera(
    host: SimpleFaceGestureHost,
    config: GestureConfig,
    filter: SimpleGestureFilter,
    onShowSnackbar: (String, Boolean) -> Unit = { _, _ -> },
    onInitFailed: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val globalSettings: GlobalSettingsViewModel = hiltViewModel()
    val calibrationViewModel: GestureCalibrationViewModel = hiltViewModel()
    val forwardGestureName by globalSettings.repository.forwardGestureName.collectAsState(initial = "MouthStretchRight")
    val backwardGestureName by globalSettings.repository.backwardGestureName.collectAsState(initial = "MouthStretchLeft")
    val showCameraPreview by globalSettings.repository.showCameraPreview.collectAsState(initial = true)
    val delegateModeName by globalSettings.repository.delegateMode.collectAsState(initial = "AUTO")
    val calibration by calibrationViewModel.repository.calibration.collectAsState(initial = GestureCalibration())

    val delegateMode = remember(delegateModeName) {
        try {
            DelegateMode.valueOf(delegateModeName)
        } catch (e: Exception) {
            DelegateMode.AUTO
        }
    }
    val effectiveConfig = remember(config, delegateMode) {
        config.copy(delegateMode = delegateMode)
    }

    val forwardGesture = remember(forwardGestureName) { FaceGestureType.valueOf(forwardGestureName) }
    val backwardGesture = remember(backwardGestureName) { FaceGestureType.valueOf(backwardGestureName) }
    val gesturesToDetect = remember(forwardGesture, backwardGesture) {
        setOf(forwardGesture, backwardGesture).filter { it != FaceGestureType.None }.toSet()
    }

    var hasPermission by remember { mutableStateOf(checkCameraPermission(context)) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
        if (!granted) {
            LxLog.w("FaceGestures", "Camera permission denied")
        }
    }

    LaunchedEffect(Unit) {
        if (!hasPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    if (!hasPermission) {
        Box(
            modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Text("Camera permission required")
        }
        return
    }

    key(gesturesToDetect, calibration, delegateMode) {
        val analysisExecutor = remember(gesturesToDetect, calibration, delegateMode) { java.util.concurrent.Executors.newSingleThreadExecutor() }
        var recognizer by remember { mutableStateOf<MediaPipeFaceGestureRecognizer?>(null) }
        var cameraProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
        val isDisposed = remember { mutableStateOf(false) }
        var initFailed by remember { mutableStateOf(false) }

        LxLog.i("FaceGestures", "Building recognizer: gestures=${gesturesToDetect.map { g -> g.name }.joinToString(", ")} calibration=$calibration delegate=$delegateMode")

        LaunchedEffect(initFailed) {
            if (initFailed && cameraProvider != null) {
                LxLog.d("FaceGestures", "Init failed, stopping camera")
                recognizer?.release()
                CameraSetup.unbind(cameraProvider)
                host.setFaceTracking(false)
            }
        }

        if (!initFailed) {
            AndroidView(
                modifier = modifier,
                factory = { ctx ->
                    PreviewView(ctx).apply {
                        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                        val gestureRecognizer = MediaPipeFaceGestureRecognizer(
                            ctx,
                            host,
                            effectiveConfig,
                            BlendShapeDetector(
                                calibration = calibration,
                                gesturesToDetect = gesturesToDetect,
                            ),
                            filter,
                            onInitFailed = { msg ->
                                onShowSnackbar(msg, false)
                                onInitFailed()
                                initFailed = true
                            }
                        )
                        recognizer = gestureRecognizer
                        CameraSetup(effectiveConfig).configure(
                            context = ctx,
                            lifecycleOwner = lifecycleOwner,
                            previewView = this,
                            analyzer = gestureRecognizer,
                            analysisExecutor = analysisExecutor,
                            isCancelled = { isDisposed.value },
                            onCameraReady = { provider ->
                                cameraProvider = provider
                            }
                        )
                    }
                },
                onRelease = {
                    LxLog.d("FaceGestures", "AndroidView releasing PreviewView")
                    isDisposed.value = true
                    recognizer?.release()
                    CameraSetup.unbind(cameraProvider)
                    analysisExecutor.shutdown()
                    filter.reset()
                    host.setFaceTracking(false)
                }
            )
        }

        DisposableEffect(gesturesToDetect, calibration, delegateMode) {
            onDispose {
                LxLog.d("FaceGestures", "FaceGestureCamera key disposed - cleaning up")
                isDisposed.value = true
                recognizer?.release()
                CameraSetup.unbind(cameraProvider)
                analysisExecutor.shutdown()
                filter.reset()
                host.setFaceTracking(false)
            }
        }
    }
}

private fun checkCameraPermission(context: Context): Boolean {
    return ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.CAMERA
    ) == android.content.pm.PackageManager.PERMISSION_GRANTED
}
