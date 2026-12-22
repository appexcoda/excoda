package app.excoda.ui.gestures.detectors

import app.excoda.ui.gestures.MouthThresholds

class MouthRightDetector(private val thresholds: MouthThresholds = MouthThresholds()) : SingleGestureDetector {

    override fun detect(scores: Map<String, Float>): Float? {
        val score = scores["mouthRight"]
        return if (score != null && score > thresholds.minScore) {
            val normalized = normalizeScore(score, thresholds.minScore)
            logNormalizedGesture("MouthStretchRight", score, normalized)
            normalized
        } else {
            null
        }
    }
}
