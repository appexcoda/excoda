package app.excoda.core.facegestures.detectors

import app.excoda.core.facegestures.FaceGestureType
import app.excoda.core.facegestures.calibration.MouthThresholds

class MouthRightDetector(
    private val thresholds: MouthThresholds = MouthThresholds(),
) : SingleGestureDetector {
    override val gestureType = FaceGestureType.MouthStretchRight

    override fun detect(scores: Map<String, Float>): Float? {
        val score = scores["mouthRight"] ?: return null
        if (score > thresholds.minScore) {
            val normalized = normalizeScore(score, thresholds.minScore)
            logNormalizedGesture("MouthStretchRight", score, normalized)
            return normalized
        }
        return null
    }
}
