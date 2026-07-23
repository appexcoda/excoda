package app.excoda.core.facegestures.detectors

import app.excoda.core.facegestures.FaceGestureType
import app.excoda.core.facegestures.calibration.SmileThresholds
import kotlin.math.abs

class SmileDetector(
    private val thresholds: SmileThresholds = SmileThresholds(),
) : SingleGestureDetector {
    override val gestureType = FaceGestureType.Smile

    override fun detect(scores: Map<String, Float>): Float? {
        val smileLeft = scores["mouthSmileLeft"] ?: 0f
        val smileRight = scores["mouthSmileRight"] ?: 0f
        val averageSmile = (smileLeft + smileRight) / 2f
        val smileDiff = abs(smileLeft - smileRight)

        if (averageSmile > thresholds.minAverage && smileDiff < thresholds.maxDiff) {
            val normalized = normalizeScore(averageSmile, thresholds.minAverage)
            logNormalizedGesture("Smile", averageSmile, normalized)
            return normalized
        }
        return null
    }
}
