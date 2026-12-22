package app.excoda.ui.gestures

import android.content.Context
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mediapipe.framework.image.MediaImageBuilder
import java.util.concurrent.atomic.AtomicBoolean

private object RecognizerTokens {
    const val NANOS_PER_MILLI = 1_000_000
}

@Suppress("ClassSignature")
class MediaPipeFaceGestureRecognizer(
    context: Context,
    private val host: SimpleFaceGestureHost,
    private val config: GestureConfig,
    private val detector: GestureDetector,
    private val filter: SimpleGestureFilter,
    private val onInitFailed: (String) -> Unit,
) : ImageAnalysis.Analyzer {

    private val analyzer: LandmarkAnalyzer
    private val stateLock = Any()
    private var hadFaceLastFrame = false
    private val isReleased = AtomicBoolean(false)
    private val stopPending = AtomicBoolean(false)
    private var lastRotationDegrees = -1

    init {
        analyzer = MediaPipeLandmarkAnalyzer(
            context = context,
            config = config,
            onResult = ::handleFaceResult,
            onError = ::handleError,
        )
        GestureLog.i(GestureLogTokens.FACE, "Recognizer initialized")
    }

    @OptIn(ExperimentalGetImage::class)
    @Suppress("TooGenericExceptionCaught")
    override fun analyze(imageProxy: ImageProxy) {
        if (isReleased.get() || !host.isEnabled.value) {
            imageProxy.close()
            return
        }

        try {
            val rotation = imageProxy.imageInfo.rotationDegrees
            if (rotation != lastRotationDegrees) {
                GestureLog.i(GestureLogTokens.FACE, "Camera rotation degrees=$rotation")
                lastRotationDegrees = rotation
            }

            val mediaImage = imageProxy.image
            if (mediaImage == null) {
                GestureLog.w(GestureLogTokens.FACE, "ImageProxy contained no android.media.Image")
                imageProxy.close()
                return
            }

            val mpImage = MediaImageBuilder(mediaImage).build()
            analyzer.analyzeAsync(
                image = mpImage,
                rotationDegrees = rotation,
                timestampMillis = imageProxy.imageInfo.timestamp / RecognizerTokens.NANOS_PER_MILLI,
                onProcessed = { imageProxy.close() },
            )
        } catch (e: Exception) {
            GestureLog.e(GestureLogTokens.FACE, "Error in analyze", e)
            imageProxy.close()
        }
    }

    fun onCameraStopped() {
        synchronized(stateLock) {
            stopPending.set(true)
            resetDetection()
        }
    }

    fun onCameraStarted() {
        synchronized(stateLock) {
            stopPending.set(false)
        }
    }

    private fun resetDetection() {
        filter.reset()
        detector.reset()
        host.setFaceTracking(false)
        hadFaceLastFrame = false
        GestureLog.d(GestureLogTokens.FACE, "Camera stopped - detection state reset")
    }

    internal fun handleFaceResult(face: FaceResult?) {
        synchronized(stateLock) {
            if (isReleased.get() || stopPending.get() || !host.isEnabled.value) return

            if (face == null) {
                if (hadFaceLastFrame) {
                    filter.reset()
                    detector.reset()
                    host.setFaceTracking(false)
                    GestureLog.d(GestureLogTokens.FACE, "Face lost")
                    hadFaceLastFrame = false
                }
                return
            }

            if (!hadFaceLastFrame) {
                host.setFaceTracking(true)
                GestureLog.d(GestureLogTokens.FACE, "Face tracking")
                hadFaceLastFrame = true
            }

            detector.detect(face).forEach { (type, rawScore) ->
                val (shouldTrigger, filtered) = filter.shouldTrigger(type, rawScore)
                if (shouldTrigger) host.onGestureDetected(type, filtered)
            }
        }
    }

    private fun handleError(error: RuntimeException) {
        if (!isReleased.get()) {
            GestureLog.e(GestureLogTokens.FACE, "MediaPipe error: ${error.message}", error)
            onInitFailed(error.message ?: "Gesture detection failed")
        }
    }

    @Suppress("TooGenericExceptionCaught")
    fun release() {
        synchronized(stateLock) {
            if (isReleased.getAndSet(true)) {
                GestureLog.w(GestureLogTokens.FACE, "Recognizer already released")
                return
            }
            GestureLog.i(GestureLogTokens.FACE, "Releasing recognizer")
            try {
                hadFaceLastFrame = false
                filter.reset()
                host.setFaceTracking(false)
                analyzer.close()
                GestureLog.i(GestureLogTokens.FACE, "Recognizer released successfully")
            } catch (e: Exception) {
                GestureLog.e(GestureLogTokens.FACE, "Error releasing recognizer", e)
            }
        }
    }
}
