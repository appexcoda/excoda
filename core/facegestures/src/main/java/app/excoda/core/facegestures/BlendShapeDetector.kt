package app.excoda.core.facegestures

import app.excoda.core.facegestures.calibration.GestureCalibration
import app.excoda.core.facegestures.detectors.BrowRaiseLeftDetector
import app.excoda.core.facegestures.detectors.BrowRaiseRightDetector
import app.excoda.core.facegestures.detectors.HeadNodDetector
import app.excoda.core.facegestures.detectors.LandmarkGestureDetector
import app.excoda.core.facegestures.detectors.MouthLeftDetector
import app.excoda.core.facegestures.detectors.MouthRightDetector
import app.excoda.core.facegestures.detectors.SingleGestureDetector
import app.excoda.core.facegestures.detectors.SmileDetector
import app.excoda.core.logging.LxLog
import java.util.Locale

class BlendShapeDetector(
    calibration: GestureCalibration = GestureCalibration(),
    var gesturesToDetect: Set<FaceGestureType> = setOf(FaceGestureType.MouthStretchRight, FaceGestureType.MouthStretchLeft)
) : GestureDetector {

    private val detectors: Map<FaceGestureType, SingleGestureDetector> = mapOf(
        FaceGestureType.MouthStretchRight to MouthRightDetector(calibration.mouthRight),
        FaceGestureType.MouthStretchLeft to MouthLeftDetector(calibration.mouthLeft),
        FaceGestureType.BrowRaiseRight to BrowRaiseRightDetector(calibration.browRaiseRight),
        FaceGestureType.BrowRaiseLeft to BrowRaiseLeftDetector(calibration.browRaiseLeft),
        FaceGestureType.Smile to SmileDetector(calibration.smile),
    )
    private val landmarkDetectors: Map<FaceGestureType, LandmarkGestureDetector> = mapOf(
        FaceGestureType.HeadNod to HeadNodDetector(calibration.headNod),
    )

    private var frameCount = 0
    private val logPeriod = 30

    override fun detect(face: FaceResult): Map<FaceGestureType, Float> {
        val rawScores = face.blendshapes
            ?.associate { it.categoryName() to it.score() }
            ?: emptyMap()

        frameCount++
        if (frameCount % logPeriod == 0) {
            val active = rawScores.filter { it.value > 0.1f }
            if (active.isNotEmpty()) {
                LxLog.d("BlendShapes", "Active: ${active.map { "${it.key}=${String.format(Locale.US, "%.2f", it.value)}" }.joinToString(", ")}")
            }
        }

        val gestures = mutableMapOf<FaceGestureType, Float>()

        gesturesToDetect.forEach { type ->
            val score = detectors[type]?.detect(rawScores)
                ?: landmarkDetectors[type]?.detect(face)
                ?: 0f
            gestures[type] = score
        }

        return gestures
    }

    override fun reset() {
        detectors.values.forEach { it.reset() }
        landmarkDetectors.values.forEach { it.reset() }
    }
}


