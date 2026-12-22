package app.excoda.ui.gestures

import android.content.Context
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

internal object CameraTokens {
    val WIDTH = 200.dp
    val HEIGHT = 267.dp
    val PADDING = 16.dp
    const val ALPHA_ENABLED = 0.3f
}

@Composable
fun FaceGestureCamera(
    host: SimpleFaceGestureHost,
    config: GestureConfig,
    filter: SimpleGestureFilter,
    showPreview: Boolean,
    modifier: Modifier = Modifier,
    gesturesToDetect: Set<FaceGestureType>,
    headNodThresholds: HeadNodThresholds,
    onCameraFailed: (String) -> Unit,
) {
    FaceGestureSession(
        host = host,
        config = config,
        filter = filter,
        showPreview = showPreview,
        modifier = modifier,
        gesturesToDetect = gesturesToDetect,
        headNodThresholds = headNodThresholds,
        onCameraFailed = onCameraFailed,
    )
}

@Composable
private fun FaceGestureSession(
    host: SimpleFaceGestureHost,
    config: GestureConfig,
    filter: SimpleGestureFilter,
    showPreview: Boolean,
    modifier: Modifier,
    gesturesToDetect: Set<FaceGestureType>,
    headNodThresholds: HeadNodThresholds,
    onCameraFailed: (String) -> Unit,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current

    key(showPreview, gesturesToDetect, headNodThresholds, config.delegateMode, lifecycleOwner) {
        val session = remember(showPreview, gesturesToDetect, headNodThresholds, config.delegateMode) {
            CameraSession(host, config, filter)
        }
        var initFailed by remember { mutableStateOf(false) }
        val fail: (String) -> Unit = { message ->
            onCameraFailed(message)
            initFailed = true
        }

        GestureLog.i(
            GestureLogTokens.FACE,
            "Building recognizer: gestures=${gesturesToDetect.map { it.name }.joinToString(", ")} " +
                "delegate=${config.delegateMode}",
        )

        LaunchedEffect(initFailed) {
            if (initFailed) session.tearDown()
        }

        if (!initFailed) {
            if (showPreview) {
                PreviewCameraView(
                    session = session,
                    lifecycleOwner = lifecycleOwner,
                    fail = fail,
                    modifier = modifier,
                    gesturesToDetect = gesturesToDetect,
                    headNodThresholds = headNodThresholds,
                )
            } else {
                AnalysisOnlyCameraSession(
                    session = session,
                    lifecycleOwner = lifecycleOwner,
                    context = context,
                    fail = fail,
                    gesturesToDetect = gesturesToDetect,
                    headNodThresholds = headNodThresholds,
                )
            }
        }

        DisposableEffect(gesturesToDetect, headNodThresholds, config.delegateMode) {
            onDispose {
                GestureLog.d(GestureLogTokens.FACE, "FaceGestureCamera key disposed - cleaning up")
                session.tearDown()
            }
        }

        LifecycleEventEffect(Lifecycle.Event.ON_STOP) { session.onCameraStopped() }

        LifecycleEventEffect(Lifecycle.Event.ON_START) { session.onCameraStarted() }
    }
}

@Composable
private fun PreviewCameraView(
    session: CameraSession,
    lifecycleOwner: LifecycleOwner,
    fail: (String) -> Unit,
    modifier: Modifier,
    gesturesToDetect: Set<FaceGestureType>,
    headNodThresholds: HeadNodThresholds,
) {
    AndroidView(
        modifier = modifier.alpha(CameraTokens.ALPHA_ENABLED),
        factory = { ctx ->
            PreviewView(ctx).apply {
                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                session.start(
                    ctx = ctx,
                    lifecycleOwner = lifecycleOwner,
                    gesturesToDetect = gesturesToDetect,
                    headNodThresholds = headNodThresholds,
                    previewView = this,
                    onCameraFailed = fail,
                )
            }
        },
        onRelease = {
            GestureLog.d(GestureLogTokens.FACE, "AndroidView releasing PreviewView")
            session.tearDown()
        },
    )
}

@Composable
private fun AnalysisOnlyCameraSession(
    session: CameraSession,
    lifecycleOwner: LifecycleOwner,
    context: Context,
    fail: (String) -> Unit,
    gesturesToDetect: Set<FaceGestureType>,
    headNodThresholds: HeadNodThresholds,
) {
    DisposableEffect(lifecycleOwner) {
        session.start(
            ctx = context,
            lifecycleOwner = lifecycleOwner,
            gesturesToDetect = gesturesToDetect,
            headNodThresholds = headNodThresholds,
            previewView = null,
            onCameraFailed = fail,
        )
        onDispose {
            GestureLog.d(GestureLogTokens.FACE, "Analysis-only session disposed - cleaning up")
            session.tearDown()
        }
    }
}

internal class CameraSession(
    private val host: SimpleFaceGestureHost,
    private val config: GestureConfig,
    private val filter: SimpleGestureFilter,
) {

    private val executor: ExecutorService = Executors.newSingleThreadExecutor()
    private val cameraSetup = CameraSetup(config)

    private var recognizer: MediaPipeFaceGestureRecognizer? = null
    private var cameraProvider: ProcessCameraProvider? = null

    internal val isDisposed = mutableStateOf(false)

    fun start(
        ctx: Context,
        lifecycleOwner: LifecycleOwner,
        gesturesToDetect: Set<FaceGestureType>,
        headNodThresholds: HeadNodThresholds,
        previewView: PreviewView?,
        onCameraFailed: (String) -> Unit,
    ) {
        val built = MediaPipeFaceGestureRecognizer(
            context = ctx,
            host = host,
            config = config,
            detector = BlendShapeDetector(
                headNodThresholds = headNodThresholds,
                gesturesToDetect = gesturesToDetect,
            ),
            filter = filter,
            onInitFailed = onCameraFailed,
        )
        recognizer = built
        if (previewView == null) {
            GestureLog.i(GestureLogTokens.FACE, "Camera start without preview")
        }
        cameraSetup.configure(
            context = ctx,
            lifecycleOwner = lifecycleOwner,
            previewView = previewView,
            analyzer = built,
            analysisExecutor = executor,
            isCancelled = { isDisposed.value },
            onCameraReady = { cameraProvider = it },
            onCameraError = onCameraFailed,
        )
    }

    fun onCameraStopped() {
        recognizer?.onCameraStopped()
    }

    fun onCameraStarted() {
        recognizer?.onCameraStarted()
    }

    fun tearDown() {
        isDisposed.value = true
        recognizer?.release()
        recognizer = null
        cameraSetup.unbind(cameraProvider)
        cameraProvider = null
        if (!executor.isShutdown) executor.shutdown()
    }
}
