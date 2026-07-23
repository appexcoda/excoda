package app.excoda.core.facegestures.detectors

import app.excoda.core.facegestures.FaceGestureType
import app.excoda.core.facegestures.calibration.MouthThresholds

class MouthLeftDetector(
    private val thresholds: MouthThresholds = MouthThresholds(),
) : SingleGestureDetector {
    override val gestureType = FaceGestureType.MouthStretchLeft

    override fun detect(scores: Map<String, Float>): Float? {
        val score = scores["mouthLeft"] ?: return null
        if (score > thresholds.minScore) {
            val normalized = normalizeScore(score, thresholds.minScore)
            logNormalizedGesture("MouthStretchLeft", score, normalized)
            return normalized
        }
        return null
    }
}
