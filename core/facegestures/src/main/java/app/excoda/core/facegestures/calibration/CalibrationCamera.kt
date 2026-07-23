package app.excoda.core.facegestures.calibration

import android.Manifest
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.excoda.core.facegestures.CameraSetup
import app.excoda.core.facegestures.DelegateMode
import app.excoda.core.facegestures.FaceGestureType
import app.excoda.core.facegestures.GestureConfig
import app.excoda.core.facegestures.LandmarkAnalyzer
import app.excoda.core.facegestures.MediaPipeLandmarkAnalyzer
import app.excoda.core.facegestures.FaceResult
import app.excoda.core.logging.LxLog
import app.excoda.core.settings.GlobalSettingsViewModel
import com.google.mediapipe.framework.image.MediaImageBuilder
import java.util.concurrent.atomic.AtomicBoolean

@Composable
fun CalibrationCamera(
    gestureType: FaceGestureType,
    config: GestureConfig,
    onScore: (Float, Float) -> Unit,
    onTracking: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val globalSettings: GlobalSettingsViewModel = hiltViewModel()
    val delegateModeName by globalSettings.repository.delegateMode.collectAsState(initial = "AUTO")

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

    var hasPermission by remember { mutableStateOf(checkCameraPermission(context)) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
        if (!granted) LxLog.w("Calibration", "Camera permission denied")
    }

    LaunchedEffect(Unit) {
        if (!hasPermission) permissionLauncher.launch(Manifest.permission.CAMERA)
    }

    if (!hasPermission) {
        Box(
            modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Text("Camera permission required", color = Color.White)
        }
        return
    }

    key(gestureType, effectiveConfig) {
        val analysisExecutor = remember(gestureType, effectiveConfig) { java.util.concurrent.Executors.newSingleThreadExecutor() }
        var cameraProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
        var analyzer by remember { mutableStateOf<CalibrationAnalyzer?>(null) }
        val isDisposed = remember { mutableStateOf(false) }

        DisposableEffect(gestureType, effectiveConfig) {
            onDispose {
                LxLog.d("Calibration", "CalibrationCamera key disposed - cleaning up")
                isDisposed.value = true
                analyzer?.release()
                CameraSetup.unbind(cameraProvider)
                analysisExecutor.shutdown()
            }
        }

        AndroidView(
            modifier = modifier.fillMaxSize(),
            factory = { ctx ->
                val previewView = PreviewView(ctx).apply {
                    implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                }
                val localAnalyzer = CalibrationAnalyzer(ctx, effectiveConfig, gestureType, onScore, onTracking)
                analyzer = localAnalyzer
                CameraSetup(effectiveConfig).configure(
                    context = ctx,
                    lifecycleOwner = lifecycleOwner,
                    previewView = previewView,
                    analyzer = localAnalyzer,
                    analysisExecutor = analysisExecutor,
                    isCancelled = { isDisposed.value },
                    onCameraReady = { provider ->
                        cameraProvider = provider
                    }
                )
                previewView
            },
            onRelease = {
                LxLog.d("Calibration", "CalibrationCamera released")
                isDisposed.value = true
                analyzer?.release()
                CameraSetup.unbind(cameraProvider)
                analysisExecutor.shutdown()
            }
        )
    }
}

private class CalibrationAnalyzer(
    context: Context,
    config: GestureConfig,
    gestureType: FaceGestureType,
    private val onScore: (Float, Float) -> Unit,
    private val onTracking: (Boolean) -> Unit,
) : androidx.camera.core.ImageAnalysis.Analyzer {

    private val analyzer: LandmarkAnalyzer
    private val extractor = CalibrationScoreExtractor(gestureType)
    private var hadFaceLastFrame = false
    private val isReleased = AtomicBoolean(false)
    private var lastRotationDegrees = -1

    init {
        analyzer = MediaPipeLandmarkAnalyzer(
            context = context,
            config = config,
            onResult = ::handleResult,
            onError = { e -> LxLog.e("Calibration", "MediaPipe error: ${e.message}", e) }
        )
        LxLog.i("Calibration", "Calibration analyzer initialized for $gestureType")
    }

    @OptIn(ExperimentalGetImage::class)
    override fun analyze(imageProxy: androidx.camera.core.ImageProxy) {
        if (isReleased.get()) {
            imageProxy.close()
            return
        }
        try {
            val rotation = imageProxy.imageInfo.rotationDegrees
            if (rotation != lastRotationDegrees) {
                LxLog.i("Calibration", "Camera rotation degrees=$rotation")
                lastRotationDegrees = rotation
            }
            
            val mediaImage = imageProxy.image
            if (mediaImage == null) {
                LxLog.w("Calibration", "ImageProxy contained no android.media.Image")
                imageProxy.close()
                return
            }

            val mpImage = MediaImageBuilder(mediaImage).build()
            analyzer.analyzeAsync(
                image = mpImage,
                rotationDegrees = rotation,
                timestampMillis = imageProxy.imageInfo.timestamp / 1_000_000,
                onProcessed = { imageProxy.close() }
            )
        } catch (e: Exception) {
            LxLog.e("Calibration", "Error in analyze", e)
            imageProxy.close()
        }
    }

    private fun handleResult(face: FaceResult?) {
        if (isReleased.get()) return
        if (face == null) {
            if (hadFaceLastFrame) {
                extractor.reset()
                onTracking(false)
                hadFaceLastFrame = false
            }
            return
        }
        if (!hadFaceLastFrame) {
            onTracking(true)
            hadFaceLastFrame = true
        }
        val (score, secondary) = extractor.extract(face)
        onScore(score, secondary)
    }

    fun release() {
        if (isReleased.getAndSet(true)) return
        LxLog.i("Calibration", "Releasing calibration analyzer")
        try {
            analyzer.close()
        } catch (e: Exception) {
            LxLog.e("Calibration", "Error releasing analyzer", e)
        }
    }
}

private fun checkCameraPermission(context: Context): Boolean {
    return ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.CAMERA
    ) == android.content.pm.PackageManager.PERMISSION_GRANTED
}
