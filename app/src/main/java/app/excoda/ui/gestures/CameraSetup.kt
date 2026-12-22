package app.excoda.ui.gestures

import android.content.Context
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import app.excoda.ui.CameraFailureObserver
import com.google.common.util.concurrent.ListenableFuture
import java.util.concurrent.Executor

class CameraSetup(private val config: GestureConfig = GestureConfig()) {

    private var failureObserver: CameraFailureObserver? = null

    fun configure(
        context: Context,
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView?,
        analyzer: ImageAnalysis.Analyzer,
        analysisExecutor: Executor,
        isCancelled: () -> Boolean = { false },
        cameraSelector: CameraSelector = CameraSelector.DEFAULT_FRONT_CAMERA,
        onCameraReady: (ProcessCameraProvider) -> Unit = {},
        onCameraError: (String) -> Unit,
    ) {
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener(
            {
                if (isCancelled()) {
                    GestureLog.i(GestureLogTokens.FACE, "Camera configuration cancelled before binding")
                    return@addListener
                }
                bind(
                    future = future,
                    lifecycleOwner = lifecycleOwner,
                    previewView = previewView,
                    analyzer = analyzer,
                    analysisExecutor = analysisExecutor,
                    cameraSelector = cameraSelector,
                    onCameraReady = onCameraReady,
                    onCameraError = onCameraError,
                )
            },
            ContextCompat.getMainExecutor(context),
        )
    }

    @Suppress("TooGenericExceptionCaught")
    private fun bind(
        future: ListenableFuture<ProcessCameraProvider>,
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView?,
        analyzer: ImageAnalysis.Analyzer,
        analysisExecutor: Executor,
        cameraSelector: CameraSelector,
        onCameraReady: (ProcessCameraProvider) -> Unit,
        onCameraError: (String) -> Unit,
    ) {
        try {
            val cameraProvider = future.get()
            val resolutionSelector = ResolutionSelector.Builder()
                .setResolutionStrategy(
                    ResolutionStrategy(
                        config.cameraResolution,
                        ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER,
                    ),
                )
                .build()

            val preview = previewUseCase(previewView, resolutionSelector)

            val imageAnalysis = ImageAnalysis.Builder()
                .setResolutionSelector(resolutionSelector)
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                .build()
                .also { it.setAnalyzer(analysisExecutor, analyzer) }

            cameraProvider.unbindAll()
            val camera = if (preview != null) {
                cameraProvider.bindToLifecycle(lifecycleOwner, cameraSelector, preview, imageAnalysis)
            } else {
                cameraProvider.bindToLifecycle(lifecycleOwner, cameraSelector, imageAnalysis)
            }
            failureObserver?.stop()
            failureObserver = CameraFailureObserver(camera, lifecycleOwner, onCameraError)
            val size = "${config.cameraResolution.width}x${config.cameraResolution.height}"
            GestureLog.i(GestureLogTokens.FACE, "Camera started at $size")
            onCameraReady(cameraProvider)
        } catch (e: Exception) {
            GestureLog.e(GestureLogTokens.FACE, "Failed to start camera", e)
            onCameraError(e.message ?: e.cause?.message ?: "Camera failed to start")
        }
    }

    @Suppress("TooGenericExceptionCaught")
    fun unbind(cameraProvider: ProcessCameraProvider?) {
        failureObserver?.stop()
        failureObserver = null
        cameraProvider?.let {
            try {
                it.unbindAll()
                GestureLog.i(GestureLogTokens.FACE, "Camera unbound successfully")
            } catch (e: Exception) {
                GestureLog.e(GestureLogTokens.FACE, "Error unbinding camera", e)
            }
        }
    }

    companion object {
        internal fun previewUseCase(previewView: PreviewView?, resolutionSelector: ResolutionSelector): Preview? =
            previewView?.let { view ->
                Preview.Builder()
                    .setResolutionSelector(resolutionSelector)
                    .build()
                    .also { it.surfaceProvider = view.surfaceProvider }
            }
    }
}
