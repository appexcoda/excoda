package app.excoda.core.facegestures.detectors

import app.excoda.core.facegestures.FaceGestureType
import app.excoda.core.facegestures.calibration.BrowThresholds

class BrowRaiseLeftDetector(
    private val thresholds: BrowThresholds = BrowThresholds(),
) : SingleGestureDetector {
    override val gestureType = FaceGestureType.BrowRaiseLeft

    override fun detect(scores: Map<String, Float>): Float? {
        val browOuterUpLeft = scores["browOuterUpLeft"] ?: 0f
        val browOuterUpRight = scores["browOuterUpRight"] ?: 0f
        val asymmetry = browOuterUpLeft - browOuterUpRight

        if (browOuterUpLeft > thresholds.minElevation && asymmetry > thresholds.minAsymmetry) {
            val elevationScore = browOuterUpLeft.coerceIn(0f, 1f)
            val asymmetryScore = (asymmetry / BrowNormalization.MAX_ASYMMETRY).coerceIn(0f, 1f)
            val score = (elevationScore * BrowNormalization.ELEVATION_WEIGHT + asymmetryScore * BrowNormalization.ASYMMETRY_WEIGHT).coerceIn(0f, 1f)

            val minElevationScore = thresholds.minElevation.coerceIn(0f, 1f)
            val minAsymmetryScore = (thresholds.minAsymmetry / BrowNormalization.MAX_ASYMMETRY).coerceIn(0f, 1f)
            val t = (minElevationScore * BrowNormalization.ELEVATION_WEIGHT + minAsymmetryScore * BrowNormalization.ASYMMETRY_WEIGHT).coerceIn(0f, 0.95f)

            val normalized = normalizeScore(score, t)
            logNormalizedGesture("BrowRaiseLeft", score, normalized)
            return normalized
        }
        return null
    }
}
