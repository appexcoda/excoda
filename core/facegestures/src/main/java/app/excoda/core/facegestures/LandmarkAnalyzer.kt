package app.excoda.core.facegestures

import android.content.Context
import app.excoda.core.logging.LxLog
import com.google.mediapipe.framework.image.MPImage
import com.google.mediapipe.tasks.components.containers.NormalizedLandmark
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.ImageProcessingOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarkerResult
import java.util.concurrent.ConcurrentHashMap
import kotlin.jvm.Volatile

interface LandmarkAnalyzer {
    fun analyzeAsync(
        image: MPImage,
        rotationDegrees: Int,
        timestampMillis: Long,
        onProcessed: () -> Unit
    )
    fun close()
}

class MediaPipeLandmarkAnalyzer(
    private val context: Context,
    private val config: GestureConfig,
    private val onResult: (FaceResult?) -> Unit,
    private val onError: (RuntimeException) -> Unit
) : LandmarkAnalyzer {

    private data class FrameInfo(
        val rotationDegrees: Int,
        val onProcessed: () -> Unit
    )

    @Volatile
    private var landmarker: FaceLandmarker? = null
    private var isClosed = false
    private var isInitializationFailed = false
    private val pendingFrames = ConcurrentHashMap<Long, FrameInfo>()

    private fun createOptions(delegate: Delegate): FaceLandmarker.FaceLandmarkerOptions {
        val baseOptions = BaseOptions.builder()
            .setModelAssetPath("face_landmarker.task")
            .setDelegate(delegate)
            .build()

        return FaceLandmarker.FaceLandmarkerOptions.builder()
            .setBaseOptions(baseOptions)
            .setRunningMode(RunningMode.LIVE_STREAM)
            .setNumFaces(1)
            .setMinFaceDetectionConfidence(config.minFaceConfidence)
            .setMinTrackingConfidence(config.minTrackingConfidence)
            .setOutputFaceBlendshapes(true)
            .setResultListener { result: FaceLandmarkerResult, image: MPImage ->
                val timestamp = result.timestampMs()
                val frameInfo = pendingFrames.remove(timestamp)
                val rotation = frameInfo?.rotationDegrees ?: 0
                val droppedTimestamps = pendingFrames.keys.filter { it < timestamp }
                droppedTimestamps.forEach { ts ->
                    pendingFrames.remove(ts)?.onProcessed?.invoke()
                }
                
                try {
                    val landmarksList = result.faceLandmarks()

                    val face = if (landmarksList.isNotEmpty()) {
                        val blendshapesOptional = result.faceBlendshapes()
                        val blendshapes = if (blendshapesOptional.isPresent) {
                            val blendshapesList = blendshapesOptional.get()
                            if (blendshapesList.isNotEmpty()) blendshapesList[0] else null
                        } else {
                            null
                        }

                        val mediaPipeReturnsLandmarksInOriginalUnrotatedImageSpace = rotation != 0
                        val rotatedLandmarks = if (mediaPipeReturnsLandmarksInOriginalUnrotatedImageSpace) {
                            rotateLandmarks(landmarksList[0], rotation)
                        } else {
                            landmarksList[0]
                        }

                        FaceResult(
                            landmarks = rotatedLandmarks,
                            blendshapes = blendshapes
                        )
                    } else {
                        null
                    }
                    onResult(face)
                } finally {
                    image.close()
                    frameInfo?.onProcessed?.invoke()
                }
            }
            .setErrorListener { error ->
                onError(error)
            }
            .build()
    }

    private fun rotateLandmarks(
        landmarks: List<NormalizedLandmark>,
        rotationDegrees: Int
    ): List<NormalizedLandmark> {
        return landmarks.map { landmark ->
            val x = landmark.x()
            val y = landmark.y()
            val rotatedX: Float
            val rotatedY: Float
            when (rotationDegrees) {
                90 -> {
                    rotatedX = 1.0f - y
                    rotatedY = x
                }
                180 -> {
                    rotatedX = 1.0f - x
                    rotatedY = 1.0f - y
                }
                270 -> {
                    rotatedX = y
                    rotatedY = 1.0f - x
                }
                else -> {
                    rotatedX = x
                    rotatedY = y
                }
            }
            NormalizedLandmark.create(rotatedX, rotatedY, landmark.z())
        }
    }

    override fun analyzeAsync(
        image: MPImage,
        rotationDegrees: Int,
        timestampMillis: Long,
        onProcessed: () -> Unit
    ) {
        if (isInitializationFailed) {
            image.close()
            onProcessed()
            return
        }

        var currentLandmarker = landmarker
        if (currentLandmarker == null) {
            synchronized(this) {
                currentLandmarker = landmarker
                if (currentLandmarker == null && !isClosed) {
                    when (config.delegateMode) {
                        DelegateMode.CPU -> {
                            try {
                                val cpuOptions = createOptions(Delegate.CPU)
                                currentLandmarker = FaceLandmarker.createFromOptions(context, cpuOptions)
                                landmarker = currentLandmarker
                                LxLog.i("FaceGestures", "Initialized FaceLandmarker with CPU delegate")
                            } catch (e: RuntimeException) {
                                LxLog.e("FaceGestures", "CPU delegate initialization failed", e)
                                isInitializationFailed = true
                                onError(e)
                            }
                        }
                        DelegateMode.GPU -> {
                            try {
                                val gpuOptions = createOptions(Delegate.GPU)
                                currentLandmarker = FaceLandmarker.createFromOptions(context, gpuOptions)
                                landmarker = currentLandmarker
                                LxLog.i("FaceGestures", "Initialized FaceLandmarker with GPU delegate")
                            } catch (e: RuntimeException) {
                                LxLog.e("FaceGestures", "GPU delegate initialization failed", e)
                                isInitializationFailed = true
                                onError(e)
                            }
                        }
                        DelegateMode.AUTO -> {
                            try {
                                val gpuOptions = createOptions(Delegate.GPU)
                                currentLandmarker = FaceLandmarker.createFromOptions(context, gpuOptions)
                                landmarker = currentLandmarker
                                LxLog.i("FaceGestures", "Initialized FaceLandmarker with GPU delegate on analysis thread")
                            } catch (e: RuntimeException) {
                                LxLog.w("FaceGestures", "GPU delegate failed, falling back to CPU", e)
                                try {
                                    val cpuOptions = createOptions(Delegate.CPU)
                                    currentLandmarker = FaceLandmarker.createFromOptions(context, cpuOptions)
                                    landmarker = currentLandmarker
                                    LxLog.i("FaceGestures", "Initialized FaceLandmarker with CPU delegate on analysis thread")
                                } catch (e2: RuntimeException) {
                                    LxLog.e("FaceGestures", "CPU delegate fallback failed", e2)
                                    isInitializationFailed = true
                                    onError(e2)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (currentLandmarker == null) {
            image.close()
            onProcessed()
            return
        }

        val options = ImageProcessingOptions.builder()
            .setRotationDegrees(rotationDegrees)
            .build()

        synchronized(this) {
            if (isClosed) {
                image.close()
                onProcessed()
                return
            }

            pendingFrames[timestampMillis] = FrameInfo(rotationDegrees, onProcessed)

            try {
                currentLandmarker.detectAsync(image, options, timestampMillis)
            } catch (e: Exception) {
                pendingFrames.remove(timestampMillis)?.onProcessed?.invoke()
                image.close()
                if (!isClosed) {
                    throw e
                } else {
                    LxLog.d("FaceGestures", "Ignored MediaPipe exception during shutdown: ${e.message}")
                }
            }
        }
    }

    override fun close() {
        synchronized(this) {
            isClosed = true
            landmarker?.close()
            landmarker = null
        }
        val frames = ArrayList(pendingFrames.values)
        pendingFrames.clear()
        frames.forEach { it.onProcessed.invoke() }
    }
}
