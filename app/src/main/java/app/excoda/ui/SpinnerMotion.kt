package app.excoda.ui

import kotlin.math.abs

internal object SpinnerMotion {
    const val REVOLUTION_MS = 1_800.0
    const val SWEEP_DEGREES = 270.0
    const val DEGREES = 360.0
    const val DIAMETER_DP = 40
    const val STROKE_WIDTH_DP = 4
    const val START_OFFSET_DEGREES = 45.0
    const val FRAME_INTERVAL_MS = 16L

    fun angleDegrees(elapsedMs: Double): Double {
        val wrapped = abs(elapsedMs) % REVOLUTION_MS
        return wrapped / REVOLUTION_MS * DEGREES
    }
}
