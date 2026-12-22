package app.excoda.ui.gestures.detectors

import app.excoda.ui.gestures.MouthThresholds

class MouthLeftDetector(private val thresholds: MouthThresholds = MouthThresholds()) : SingleGestureDetector {

    override fun detect(scores: Map<String, Float>): Float? {
        val score = scores["mouthLeft"]
        return if (score != null && score > thresholds.minScore) {
            val normalized = normalizeScore(score, thresholds.minScore)
            logNormalizedGesture("MouthStretchLeft", score, normalized)
            normalized
        } else {
            null
        }
    }
}
