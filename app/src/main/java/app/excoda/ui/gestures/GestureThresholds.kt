package app.excoda.ui.gestures

import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

data class SmileThresholds(val minAverage: Float = 0.3f, val maxDiff: Float = 0.3f)

data class BrowThresholds(val minElevation: Float = 0.08f, val minAsymmetry: Float = 0.12f)

data class MouthThresholds(val minScore: Float = 0.15f)

data class HeadNodThresholds(
    val downThreshold: Float = 0.05f,
    val minPeak: Float = 0.07f,
    val maxLateralDriftRatio: Float = 0.13f,
    val returnThreshold: Float = 0.02f,
    val minWindow: Duration = 150.milliseconds,
    val maxWindow: Duration = 2000.milliseconds,
    val minDownstroke: Duration = 30.milliseconds,
)

enum class HeadNodPreset(val thresholds: HeadNodThresholds) {
    Normal(HeadNodThresholds()),
    Strict(
        HeadNodThresholds(
            downThreshold = 0.11f,
            minPeak = 0.14f,
            maxLateralDriftRatio = 0.12f,
            returnThreshold = 0.02f,
            minWindow = 380.milliseconds,
            maxWindow = 1600.milliseconds,
            minDownstroke = 180.milliseconds,
        ),
    ),
}
