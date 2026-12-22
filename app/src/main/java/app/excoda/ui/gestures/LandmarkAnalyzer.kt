package app.excoda.ui.gestures

import android.content.Context
import com.google.mediapipe.framework.image.MPImage
import com.google.mediapipe.tasks.components.containers.NormalizedLandmark
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.ImageProcessingOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarkerResult
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

private object AnalyzerTokens {
    const val MODEL_ASSET = "face_landmarker.task"
    const val ROTATE_90 = 90
    const val ROTATE_180 = 180
    const val ROTATE_270 = 270
    const val FIRST_TIMESTAMP_MILLIS = 0L
    const val TIMESTAMP_STEP_MILLIS = 1L
}

interface LandmarkAnalyzer {
    fun analyzeAsync(image: MPImage, rotationDegrees: Int, timestampMillis: Long, onProcessed: () -> Unit)

    fun close()
}

interface FaceLandmarkerSession {
    fun detectAsync(image: MPImage, options: ImageProcessingOptions, timestampMillis: Long)

    fun close()
}

internal class FrameInfo(val rotationDegrees: Int, private val onProcessed: () -> Unit) {
    private val processed = AtomicBoolean(false)

    fun onProcessedOnce() {
        if (processed.compareAndSet(false, true)) onProcessed()
    }
}

private class MediaPipeFaceLandmarkerSession(private val landmarker: FaceLandmarker) : FaceLandmarkerSession {
    override fun detectAsync(image: MPImage, options: ImageProcessingOptions, timestampMillis: Long) {
        landmarker.detectAsync(image, options, timestampMillis)
    }

    override fun close() {
        landmarker.close()
    }
}

fun interface FaceLandmarkerSessionFactory {
    fun create(delegate: Delegate, onResult: (FaceLandmarkerResult, MPImage) -> Unit): FaceLandmarkerSession
}

private typealias Session = FaceLandmarkerSession

@Suppress("ClassSignature")
class MediaPipeLandmarkAnalyzer(
    private val context: Context,
    private val config: GestureConfig,
    private val onResult: (FaceResult?) -> Unit,
    private val onError: (RuntimeException) -> Unit,
    sessions: FaceLandmarkerSessionFactory? = null,
) : LandmarkAnalyzer {

    private val sessions: FaceLandmarkerSessionFactory = sessions ?: realSessionFactory()

    private fun realSessionFactory() = FaceLandmarkerSessionFactory { delegate, onResult ->
        val options = createOptions(delegate, onResult)
        MediaPipeFaceLandmarkerSession(FaceLandmarker.createFromOptions(context.applicationContext, options))
    }

    @Volatile
    private var landmarker: Session? = null

    @Volatile
    private var isClosed = false
    private var isInitializationFailed = false
    private val pendingFrames = ConcurrentHashMap<Long, FrameInfo>()
    private var lastSubmittedTimestamp = AnalyzerTokens.FIRST_TIMESTAMP_MILLIS - 1

    override fun analyzeAsync(image: MPImage, rotationDegrees: Int, timestampMillis: Long, onProcessed: () -> Unit) {
        val active = activeLandmarker()
        if (active == null) {
            image.close()
            onProcessed()
            return
        }
        submit(active, image, rotationDegrees, timestampMillis, onProcessed)
    }

    private fun activeLandmarker(): Session? {
        val existing = landmarker
        if (isInitializationFailed || existing != null) return existing
        return synchronized(this) {
            when {
                isClosed -> null
                landmarker != null -> landmarker
                else -> createForMode()
            }
        }
    }

    private fun createForMode(): Session? = when (config.delegateMode) {
        DelegateMode.CPU -> createOrFail(Delegate.CPU, "CPU", failsHard = true)

        DelegateMode.GPU -> createOrFail(Delegate.GPU, "GPU", failsHard = true)

        DelegateMode.AUTO -> createOrFail(Delegate.GPU, "GPU")
            ?: createOrFail(Delegate.CPU, "CPU", failsHard = true)
    }

    @Suppress("TooGenericExceptionCaught")
    private fun createOrFail(delegate: Delegate, label: String, failsHard: Boolean = false): Session? = try {
        sessions.create(delegate, ::handleResult).also {
            landmarker = it
            GestureLog.i(GestureLogTokens.FACE, "Initialized FaceLandmarker with $label delegate")
        }
    } catch (e: RuntimeException) {
        if (failsHard) {
            GestureLog.e(GestureLogTokens.FACE, "$label delegate initialization failed", e)
            isInitializationFailed = true
            onError(e)
        } else {
            GestureLog.w(GestureLogTokens.FACE, "$label delegate failed", e)
        }
        null
    }

    @Suppress("TooGenericExceptionCaught")
    private fun submit(
        active: Session,
        image: MPImage,
        rotationDegrees: Int,
        timestampMillis: Long,
        onProcessed: () -> Unit,
    ) {
        val options = ImageProcessingOptions.builder()
            .setRotationDegrees(rotationDegrees)
            .build()

        synchronized(this) {
            if (isClosed) {
                image.close()
                onProcessed()
                return
            }
            val submissionTimestamp = reserveTimestamp(timestampMillis)
            pendingFrames[submissionTimestamp] = FrameInfo(rotationDegrees, onProcessed)
            try {
                active.detectAsync(image, options, submissionTimestamp)
            } catch (e: Exception) {
                pendingFrames.remove(submissionTimestamp)?.onProcessedOnce()
                image.close()
                if (isClosed) {
                    val detail = "Ignored MediaPipe exception during shutdown: ${e.message}"
                    GestureLog.d(GestureLogTokens.FACE, detail)
                } else {
                    GestureLog.e(GestureLogTokens.FACE, "MediaPipe rejected the frame: ${e.message}", e)
                }
            }
        }
    }

    private fun reserveTimestamp(cameraTimestampMillis: Long): Long {
        val reserved = if (cameraTimestampMillis > lastSubmittedTimestamp) {
            cameraTimestampMillis
        } else {
            GestureLog.w(
                GestureLogTokens.FACE,
                "Camera timestamp $cameraTimestampMillis did not advance past $lastSubmittedTimestamp, reserved ${
                    lastSubmittedTimestamp + AnalyzerTokens.TIMESTAMP_STEP_MILLIS
                }",
            )
            lastSubmittedTimestamp + AnalyzerTokens.TIMESTAMP_STEP_MILLIS
        }
        lastSubmittedTimestamp = reserved
        return reserved
    }

    private fun createOptions(
        delegate: Delegate,
        onResult: (FaceLandmarkerResult, MPImage) -> Unit,
    ): FaceLandmarker.FaceLandmarkerOptions {
        val baseOptions = BaseOptions.builder()
            .setModelAssetPath(AnalyzerTokens.MODEL_ASSET)
            .setDelegate(delegate)
            .build()

        return FaceLandmarker.FaceLandmarkerOptions.builder()
            .setBaseOptions(baseOptions)
            .setRunningMode(RunningMode.LIVE_STREAM)
            .setNumFaces(1)
            .setMinFaceDetectionConfidence(config.minFaceConfidence)
            .setMinTrackingConfidence(config.minTrackingConfidence)
            .setOutputFaceBlendshapes(true)
            .setResultListener(onResult)
            .setErrorListener(onError)
            .build()
    }

    private fun handleResult(result: FaceLandmarkerResult, image: MPImage) {
        val timestamp = result.timestampMs()
        val frameInfo = pendingFrames.remove(timestamp)
        val rotation = frameInfo?.rotationDegrees ?: 0
        drainOlderThan(timestamp)
        try {
            onResult(faceFrom(result, rotation))
        } finally {
            image.close()
            frameInfo?.onProcessedOnce()
        }
    }

    private fun drainOlderThan(timestamp: Long) {
        pendingFrames.keys.filter { it < timestamp }
            .forEach { stale -> pendingFrames.remove(stale)?.onProcessedOnce() }
    }

    private fun faceFrom(result: FaceLandmarkerResult, rotation: Int): FaceResult? {
        val landmarksList = result.faceLandmarks()
        if (landmarksList.isEmpty()) return null

        val optional = result.faceBlendshapes()
        val blendshapes = if (optional.isPresent && optional.get().isNotEmpty()) {
            optional.get()[0]
        } else {
            null
        }

        val landmarks = landmarksList[0]
        val rotated = if (rotation != 0) rotateLandmarks(landmarks, rotation) else landmarks
        return FaceResult(landmarks = rotated, blendshapes = blendshapes)
    }

    private fun rotateLandmarks(landmarks: List<NormalizedLandmark>, rotationDegrees: Int): List<NormalizedLandmark> =
        landmarks.map { landmark ->
            val x = landmark.x()
            val y = landmark.y()
            when (rotationDegrees) {
                AnalyzerTokens.ROTATE_90 -> NormalizedLandmark.create(1.0f - y, x, landmark.z())
                AnalyzerTokens.ROTATE_180 -> NormalizedLandmark.create(1.0f - x, 1.0f - y, landmark.z())
                AnalyzerTokens.ROTATE_270 -> NormalizedLandmark.create(y, 1.0f - x, landmark.z())
                else -> NormalizedLandmark.create(x, y, landmark.z())
            }
        }

    override fun close() {
        isClosed = true
        thread(name = "mediapipe-analyzer-close", isDaemon = true) { doClose() }
    }

    @Suppress("TooGenericExceptionCaught")
    private fun doClose() {
        try {
            synchronized(this) {
                try {
                    landmarker?.close()
                } catch (e: Exception) {
                    GestureLog.e(GestureLogTokens.FACE, "FaceLandmarker close failed", e)
                } finally {
                    landmarker = null
                }
            }
        } finally {
            val frames = ArrayList(pendingFrames.values)
            pendingFrames.clear()
            frames.forEach { it.onProcessedOnce() }
        }
    }
}
