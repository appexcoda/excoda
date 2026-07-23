package app.excoda.core.facegestures

import android.content.Context
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import app.excoda.core.logging.LxLog
import com.google.mediapipe.framework.image.MediaImageBuilder
import java.util.concurrent.atomic.AtomicBoolean

class MediaPipeFaceGestureRecognizer(
    context: Context,
    private val host: SimpleFaceGestureHost,
    private val config: GestureConfig,
    private val detector: GestureDetector,
    private val filter: SimpleGestureFilter,
    private val onInitFailed: (String) -> Unit = {}
) : ImageAnalysis.Analyzer {

    private val analyzer: LandmarkAnalyzer
    private var hadFaceLastFrame = false
    private val isReleased = AtomicBoolean(false)
    private var lastRotationDegrees = -1

    init {
        analyzer = MediaPipeLandmarkAnalyzer(
            context = context,
            config = config,
            onResult = ::handleFaceResult,
            onError = ::handleError
        )
        LxLog.i("FaceGestures", "Recognizer initialized")
    }

    @OptIn(ExperimentalGetImage::class)
    override fun analyze(imageProxy: ImageProxy) {
        if (isReleased.get()) {
            imageProxy.close()
            return
        }

        if (!host.isEnabled.value) {
            imageProxy.close()
            return
        }

        try {
            val rotation = imageProxy.imageInfo.rotationDegrees
            if (rotation != lastRotationDegrees) {
                LxLog.i("FaceGestures", "Camera rotation degrees=$rotation")
                lastRotationDegrees = rotation
            }
            
            val mediaImage = imageProxy.image
            if (mediaImage == null) {
                LxLog.w("FaceGestures", "ImageProxy contained no android.media.Image")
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
            LxLog.e("FaceGestures", "Error in analyze", e)
            imageProxy.close()
        }
    }

    private fun handleFaceResult(face: FaceResult?) {
        if (isReleased.get()) return

        if (face == null) {
            if (hadFaceLastFrame) {
                filter.reset()
                detector.reset()
                host.setFaceTracking(false)
                LxLog.d("FaceGestures", "Face lost")
                hadFaceLastFrame = false
            }
            return
        }

        if (!hadFaceLastFrame) {
            host.setFaceTracking(true)
            LxLog.d("FaceGestures", "Face tracking")
            hadFaceLastFrame = true
        }

        val detections = detector.detect(face)

        detections.forEach { (type, rawScore) ->
            val (shouldTrigger, filtered) = filter.shouldTrigger(type, rawScore)

            if (shouldTrigger) {
                host.onGestureDetected(type, filtered)
            }
        }
    }

    private fun handleError(error: RuntimeException) {
        if (!isReleased.get()) {
            LxLog.e("FaceGestures", "MediaPipe error: ${error.message}", error)
            onInitFailed(error.message ?: "Gesture detection failed")
        }
    }

    fun release() {
        if (isReleased.getAndSet(true)) {
            LxLog.w("FaceGestures", "Recognizer already released")
            return
        }

        LxLog.i("FaceGestures", "Releasing recognizer")
        try {
            analyzer.close()
            hadFaceLastFrame = false
            LxLog.i("FaceGestures", "Recognizer released successfully")
        } catch (e: Exception) {
            LxLog.e("FaceGestures", "Error releasing recognizer", e)
        }
    }
}