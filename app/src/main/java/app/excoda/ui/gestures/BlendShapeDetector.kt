package app.excoda.ui.gestures

import app.excoda.ui.gestures.detectors.BrowRaiseLeftDetector
import app.excoda.ui.gestures.detectors.BrowRaiseRightDetector
import app.excoda.ui.gestures.detectors.HeadNodDetector
import app.excoda.ui.gestures.detectors.LandmarkGestureDetector
import app.excoda.ui.gestures.detectors.MouthLeftDetector
import app.excoda.ui.gestures.detectors.MouthRightDetector
import app.excoda.ui.gestures.detectors.SingleGestureDetector
import app.excoda.ui.gestures.detectors.SmileDetector
import java.util.Locale

private object BlendShapeLogTokens {
    const val TAG = "BlendShapes"
    const val LOG_PERIOD = 30
    const val ACTIVE_FLOOR = 0.1f
}

class BlendShapeDetector(
    headNodThresholds: HeadNodThresholds = HeadNodThresholds(),
    private val gesturesToDetect: Set<FaceGestureType> = setOf(
        FaceGestureType.MouthStretchRight,
        FaceGestureType.MouthStretchLeft,
    ),
) : GestureDetector {

    private val detectors: Map<FaceGestureType, SingleGestureDetector> = mapOf(
        FaceGestureType.MouthStretchRight to MouthRightDetector(),
        FaceGestureType.MouthStretchLeft to MouthLeftDetector(),
        FaceGestureType.BrowRaiseRight to BrowRaiseRightDetector(),
        FaceGestureType.BrowRaiseLeft to BrowRaiseLeftDetector(),
        FaceGestureType.Smile to SmileDetector(),
    )

    private val landmarkDetectors: Map<FaceGestureType, LandmarkGestureDetector> = mapOf(
        FaceGestureType.HeadNod to HeadNodDetector(headNodThresholds),
    )

    private var frameCount = 0

    override fun detect(face: FaceResult): Map<FaceGestureType, Float> {
        val rawScores = face.blendshapes
            ?.associate { it.categoryName() to it.score() }
            .orEmpty()

        frameCount++
        if (frameCount % BlendShapeLogTokens.LOG_PERIOD == 0) logActive(rawScores)

        val gestures = mutableMapOf<FaceGestureType, Float>()
        gesturesToDetect.forEach { type ->
            gestures[type] = detectors[type]?.detect(rawScores)
                ?: landmarkDetectors[type]?.detect(face)
                ?: 0f
        }
        return gestures
    }

    private fun logActive(rawScores: Map<String, Float>) {
        val active = rawScores.filter { it.value > BlendShapeLogTokens.ACTIVE_FLOOR }
        if (active.isEmpty()) return
        val text = active.entries.joinToString(", ") {
            "${it.key}=${String.format(Locale.US, "%.2f", it.value)}"
        }
        GestureLog.d(BlendShapeLogTokens.TAG, "Active: $text")
    }

    override fun reset() {
        detectors.values.forEach { it.reset() }
        landmarkDetectors.values.forEach { it.reset() }
    }
}
