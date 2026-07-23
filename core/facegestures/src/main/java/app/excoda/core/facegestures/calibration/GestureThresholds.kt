package app.excoda.core.facegestures.calibration

data class SmileThresholds(
    val minAverage: Float = DEFAULT_MIN_AVERAGE,
    val maxDiff: Float = DEFAULT_MAX_DIFF,
) {
    companion object {
        const val DEFAULT_MIN_AVERAGE = 0.3f
        const val DEFAULT_MAX_DIFF = 0.3f
    }
}

data class BrowThresholds(
    val minElevation: Float = DEFAULT_MIN_ELEVATION,
    val minAsymmetry: Float = DEFAULT_MIN_ASYMMETRY,
) {
    companion object {
        const val DEFAULT_MIN_ELEVATION = 0.08f
        const val DEFAULT_MIN_ASYMMETRY = 0.12f
    }
}

data class MouthThresholds(
    val minScore: Float = DEFAULT_MIN_SCORE,
) {
    companion object {
        const val DEFAULT_MIN_SCORE = 0.15f
    }
}

data class HeadNodThresholds(
    val downThreshold: Float = DEFAULT_DOWN_THRESHOLD,
    val minPeak: Float = DEFAULT_MIN_PEAK,
    val maxLateralDriftRatio: Float = DEFAULT_MAX_LATERAL_DRIFT_RATIO,
    val returnThreshold: Float = DEFAULT_RETURN_THRESHOLD,
    val minWindowMs: Long = DEFAULT_MIN_WINDOW_MS,
    val maxWindowMs: Long = DEFAULT_MAX_WINDOW_MS,
    val minDownstrokeMs: Long = DEFAULT_MIN_DOWNSTROKE_MS,
) {
    companion object {
        const val DEFAULT_DOWN_THRESHOLD = 0.05f
        const val DEFAULT_MIN_PEAK = 0.07f
        const val DEFAULT_MAX_LATERAL_DRIFT_RATIO = 0.13f
        const val DEFAULT_RETURN_THRESHOLD = 0.02f
        const val DEFAULT_MIN_WINDOW_MS = 150L
        const val DEFAULT_MAX_WINDOW_MS = 2000L
        const val DEFAULT_MIN_DOWNSTROKE_MS = 30L
    }
}

enum class HeadNodPreset(val displayName: String, val thresholds: HeadNodThresholds) {
    Normal("Normal", HeadNodThresholds()),
    Strict("Strict", HeadNodThresholds(
        downThreshold = 0.11f,
        minPeak = 0.14f,
        maxLateralDriftRatio = 0.12f,
        returnThreshold = 0.02f,
        minWindowMs = 380L,
        maxWindowMs = 1600L,
        minDownstrokeMs = 180L,
    )),
}

data class GestureCalibration(
    val smile: SmileThresholds = SmileThresholds(),
    val browRaiseRight: BrowThresholds = BrowThresholds(),
    val browRaiseLeft: BrowThresholds = BrowThresholds(),
    val mouthRight: MouthThresholds = MouthThresholds(),
    val mouthLeft: MouthThresholds = MouthThresholds(),
    val headNod: HeadNodThresholds = HeadNodThresholds(),
)
