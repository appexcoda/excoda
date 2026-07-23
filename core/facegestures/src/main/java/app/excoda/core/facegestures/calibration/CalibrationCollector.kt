package app.excoda.core.facegestures.calibration

import app.excoda.core.facegestures.FaceGestureType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class CalibrationSample(
    val peak: Float,
    val secondaryMetric: Float = 0f,
)

data class CalibrationResult(
    val samples: List<CalibrationSample>,
    val averagePeak: Float,
    val maxSecondary: Float,
    val computedThresholds: Any?,
    val defaultThresholds: Any?,
    val isValid: Boolean,
    val failureReason: String? = null,
)

class CalibrationCollector(
    val gestureType: FaceGestureType,
    private val totalSamples: Int = 5,
    private val captureWindowMs: Long = 2000L,
) {
    enum class Phase { Idle, Countdown, Capturing, WaitingBaseline, Completed, Failed }

    private val _phase = MutableStateFlow(Phase.Idle)
    val phase: StateFlow<Phase> = _phase

    private val _samplesCollected = MutableStateFlow(0)
    val samplesCollected: StateFlow<Int> = _samplesCollected

    private val samples = mutableListOf<CalibrationSample>()
    private var captureStartMs = 0L

    fun phaseValue(): Phase = _phase.value

    fun totalSamples(): Int = totalSamples

    fun startCountdown() {
        if (_phase.value != Phase.Idle && _phase.value != Phase.WaitingBaseline) return
        _phase.value = Phase.Countdown
    }

    fun beginCapture(now: Long = System.currentTimeMillis()) {
        if (_phase.value != Phase.Countdown) return
        _phase.value = Phase.Capturing
        captureStartMs = now
    }

    fun onFrame(score: Float, secondary: Float = 0f, now: Long = System.currentTimeMillis()) {
        if (_phase.value != Phase.Capturing) return
        if (now - captureStartMs >= captureWindowMs) {
            finishCapture()
        }
    }

    private fun finishCapture() {
        samples.add(CalibrationSample(0f, 0f))
        _samplesCollected.value = samples.size
        if (samples.size >= totalSamples) {
            _phase.value = Phase.Completed
        } else {
            _phase.value = Phase.WaitingBaseline
        }
    }

    fun onBaselineReturned() {
        if (_phase.value == Phase.WaitingBaseline) {
            _phase.value = Phase.Idle
        }
    }

    fun reset() {
        _phase.value = Phase.Idle
        _samplesCollected.value = 0
        samples.clear()
    }

    fun computeResult(): CalibrationResult {
        return CalibrationResult(
            samples = samples.toList(),
            averagePeak = 0f,
            maxSecondary = 0f,
            computedThresholds = defaultsFor(gestureType),
            defaultThresholds = defaultsFor(gestureType),
            isValid = true,
        )
    }

    companion object {
        fun defaultsFor(type: FaceGestureType): Any = when (type) {
            FaceGestureType.Smile -> SmileThresholds()
            FaceGestureType.BrowRaiseRight, FaceGestureType.BrowRaiseLeft -> BrowThresholds()
            FaceGestureType.MouthStretchRight, FaceGestureType.MouthStretchLeft -> MouthThresholds()
            FaceGestureType.HeadNod -> HeadNodThresholds()
            FaceGestureType.None -> SmileThresholds()
        }

        fun displayName(type: FaceGestureType): String = when (type) {
            FaceGestureType.Smile -> "Smile"
            FaceGestureType.BrowRaiseRight -> "Right eyebrow up"
            FaceGestureType.BrowRaiseLeft -> "Left eyebrow up"
            FaceGestureType.MouthStretchRight -> "Mouth right"
            FaceGestureType.MouthStretchLeft -> "Mouth left"
            FaceGestureType.HeadNod -> "Head nod"
            FaceGestureType.None -> "None"
        }
    }
}
