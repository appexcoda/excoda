package app.excoda.core.facegestures.detectors

import app.excoda.core.facegestures.FaceGestureType
import app.excoda.core.facegestures.FaceResult
import app.excoda.core.facegestures.calibration.HeadNodThresholds
import app.excoda.core.logging.LxLog
import java.util.Locale
import kotlin.math.abs

class HeadNodDetector(
    private val thresholds: HeadNodThresholds = HeadNodThresholds(),
) : LandmarkGestureDetector {
    override val gestureType = FaceGestureType.HeadNod

    private enum class NodState {
        Idle,
        Downstroke
    }

    private companion object {
        private const val FOREHEAD_INDEX = 10
        private const val NOSE_TIP_INDEX = 1
        private const val CHIN_INDEX = 152
        private const val FACE_LEFT_INDEX = 234
        private const val FACE_RIGHT_INDEX = 454
        private const val MIN_FACE_HEIGHT = 0.08f
        private const val MIN_FACE_WIDTH = 0.10f
        private const val NOD_PULSE_FRAMES = 4
        private const val BASELINE_ALPHA_IDLE = 0.05f
        private const val BASELINE_ALPHA_TRACKING = 0.01f
        private const val LOG_PERIOD_FRAMES = 15
    }

    private var nodState = NodState.Idle
    private var baselineNoseY = Float.NaN
    private var baselineNoseX = Float.NaN
    private var nodStartMillis = 0L
    private var nodPeakDelta = 0f
    private var nodPeakMillis = 0L
    private var nodMaxLateralDrift = 0f
    private var nodPulseFramesRemaining = 0
    private var nodPulseScore = 0f
    private var frameCount = 0
    private var loggedSizeOnce = false
    private var loggedReturnFailed = false
    private var loggedDriftIgnored = false
    private var loggedFaceTooSmall = false

    override fun detect(face: FaceResult): Float? {
        frameCount++
        val landmarks = face.landmarks

        if (!loggedSizeOnce) {
            loggedSizeOnce = true
            LxLog.d("HeadNod", "landmark count=${landmarks.size}")
        }

        if (landmarks.size <= FACE_RIGHT_INDEX) {
            if (frameCount % LOG_PERIOD_FRAMES == 0) {
                LxLog.d("HeadNod", "no landmarks (size=${landmarks.size})")
            }
            return consumeNodPulseIfAny()
        }

        val forehead = landmarks[FOREHEAD_INDEX]
        val nose = landmarks[NOSE_TIP_INDEX]
        val chin = landmarks[CHIN_INDEX]
        val faceLeft = landmarks[FACE_LEFT_INDEX]
        val faceRight = landmarks[FACE_RIGHT_INDEX]

        val faceHeight = (chin.y() - forehead.y()).coerceAtLeast(0f)
        val faceWidth = abs(faceRight.x() - faceLeft.x()).coerceAtLeast(0f)

        val maxDrift = if (faceWidth > faceHeight) {
            thresholds.maxLateralDriftRatio * 1.8f
        } else {
            thresholds.maxLateralDriftRatio
        }

        if (frameCount % LOG_PERIOD_FRAMES == 0) {
            LxLog.d("HeadNod", "idx[1]=(${String.format(Locale.US, "%.3f", nose.x())},${String.format(Locale.US, "%.3f", nose.y())}) " +
                "idx[10]=(${String.format(Locale.US, "%.3f", forehead.x())},${String.format(Locale.US, "%.3f", forehead.y())}) " +
                "idx[152]=(${String.format(Locale.US, "%.3f", chin.x())},${String.format(Locale.US, "%.3f", chin.y())}) " +
                "idx[234]=(${String.format(Locale.US, "%.3f", faceLeft.x())},${String.format(Locale.US, "%.3f", faceLeft.y())}) " +
                "idx[454]=(${String.format(Locale.US, "%.3f", faceRight.x())},${String.format(Locale.US, "%.3f", faceRight.y())}) " +
                "h=${String.format(Locale.US, "%.3f", faceHeight)} w=${String.format(Locale.US, "%.3f", faceWidth)}")
        }

        if (faceHeight < MIN_FACE_HEIGHT || faceWidth < MIN_FACE_WIDTH) {
            if (!loggedFaceTooSmall) {
                LxLog.d("HeadNod", "face too small h=${String.format(Locale.US, "%.3f", faceHeight)} (min=$MIN_FACE_HEIGHT) w=${String.format(Locale.US, "%.3f", faceWidth)} (min=$MIN_FACE_WIDTH)")
                loggedFaceTooSmall = true
            }
            resetTracking()
            baselineNoseY = Float.NaN
            baselineNoseX = Float.NaN
            return null
        } else {
            loggedFaceTooSmall = false
        }

        if (baselineNoseY.isNaN()) {
            val initNoseY = ((nose.y() - forehead.y()) / faceHeight).coerceIn(-0.5f, 1.5f)
            val initNoseX = ((nose.x() - faceLeft.x()) / faceWidth).coerceIn(-0.5f, 1.5f)
            baselineNoseY = initNoseY
            baselineNoseX = initNoseX
            LxLog.d("HeadNod", "baseline set noseY=${String.format(Locale.US, "%.3f", baselineNoseY)} noseX=${String.format(Locale.US, "%.3f", baselineNoseX)}")
            return consumeNodPulseIfAny()
        }

        val normalizedNoseY = ((nose.y() - forehead.y()) / faceHeight).coerceIn(-0.5f, 1.5f)
        val normalizedNoseX = ((nose.x() - faceLeft.x()) / faceWidth).coerceIn(-0.5f, 1.5f)

        val baselineAlpha = if (nodState == NodState.Idle) BASELINE_ALPHA_IDLE else BASELINE_ALPHA_TRACKING
        baselineNoseY += (normalizedNoseY - baselineNoseY) * baselineAlpha
        baselineNoseX += (normalizedNoseX - baselineNoseX) * baselineAlpha

        val delta = normalizedNoseY - baselineNoseY
        val lateralDrift = abs(normalizedNoseX - baselineNoseX)
        val now = System.currentTimeMillis()

        if (frameCount % LOG_PERIOD_FRAMES == 0) {
            LxLog.d("HeadNod", "state=$nodState delta=${String.format(Locale.US, "%.3f", delta)} drift=${String.format(Locale.US, "%.3f", lateralDrift)} noseY=${String.format(Locale.US, "%.3f", normalizedNoseY)} baseY=${String.format(Locale.US, "%.3f", baselineNoseY)} peak=${String.format(Locale.US, "%.3f", nodPeakDelta)} curH=${String.format(Locale.US, "%.3f", faceHeight)} curW=${String.format(Locale.US, "%.3f", faceWidth)}")
        }

        when (nodState) {
            NodState.Idle -> {
                if (delta > thresholds.downThreshold) {
                    if (lateralDrift <= maxDrift) {
                        nodState = NodState.Downstroke
                        nodStartMillis = now
                        nodPeakDelta = delta
                        nodPeakMillis = now
                        nodMaxLateralDrift = lateralDrift
                        LxLog.d("HeadNod", "downstroke START delta=${String.format(Locale.US, "%.3f", delta)} drift=${String.format(Locale.US, "%.3f", lateralDrift)}")
                        loggedDriftIgnored = false
                    } else {
                        if (!loggedDriftIgnored) {
                            LxLog.d("HeadNod", "downstroke start IGNORED: delta=${String.format(Locale.US, "%.3f", delta)} (threshold=${String.format(Locale.US, "%.3f", thresholds.downThreshold)}) but lateralDrift=${String.format(Locale.US, "%.3f", lateralDrift)} exceeds maxLateralDriftRatio=${String.format(Locale.US, "%.3f", maxDrift)}")
                            loggedDriftIgnored = true
                        }
                    }
                } else {
                    loggedDriftIgnored = false
                }
            }

            NodState.Downstroke -> {
                if (delta > nodPeakDelta) {
                    nodPeakDelta = delta
                    nodPeakMillis = now
                }
                if (lateralDrift > nodMaxLateralDrift) {
                    nodMaxLateralDrift = lateralDrift
                }

                val elapsed = now - nodStartMillis
                if (elapsed > thresholds.maxWindowMs || nodMaxLateralDrift > maxDrift) {
                    val reason = if (elapsed > thresholds.maxWindowMs) {
                        "maxWindow($elapsed ms > ${thresholds.maxWindowMs} ms)"
                    } else {
                        "lateralDrift(${String.format(Locale.US, "%.3f", nodMaxLateralDrift)} > ${String.format(Locale.US, "%.3f", maxDrift)})"
                    }
                    LxLog.d("HeadNod", "reset: $reason peak=${String.format(Locale.US, "%.3f", nodPeakDelta)}")
                    resetTracking()
                } else if (delta < thresholds.returnThreshold) {
                    if (nodPeakDelta >= thresholds.minPeak) {
                        val downstrokeDuration = nodPeakMillis - nodStartMillis
                        if (elapsed >= thresholds.minWindowMs && downstrokeDuration >= thresholds.minDownstrokeMs) {
                            val score = ((nodPeakDelta - thresholds.minPeak) / 0.18f).coerceIn(0.75f, 1f)
                            nodPulseScore = score
                            nodPulseFramesRemaining = NOD_PULSE_FRAMES
                            LxLog.d("HeadNod", "DETECTED: score=${String.format(Locale.US, "%.2f", score)} amp=${String.format(Locale.US, "%.2f", nodPeakDelta)} dur=${elapsed}ms downstroke=${downstrokeDuration}ms")
                        } else {
                            LxLog.d("HeadNod", "return-but-failed: peak=${String.format(Locale.US, "%.3f", nodPeakDelta)} dur=$elapsed ms (min=${thresholds.minWindowMs} ms) downstroke=$downstrokeDuration ms (min=${thresholds.minDownstrokeMs} ms)")
                        }
                    } else {
                        LxLog.d("HeadNod", "return-but-failed: peak too small peak=${String.format(Locale.US, "%.3f", nodPeakDelta)} < minPeak=${String.format(Locale.US, "%.3f", thresholds.minPeak)}")
                    }
                    resetTracking()
                }
            }
        }

        return consumeNodPulseIfAny()
    }

    private fun consumeNodPulseIfAny(): Float? {
        if (nodPulseFramesRemaining <= 0) return null
        nodPulseFramesRemaining--
        LxLog.d("HeadNod", "pulse emit remaining=$nodPulseFramesRemaining score=${String.format(Locale.US, "%.2f", nodPulseScore)}")
        return nodPulseScore
    }

    private fun resetTracking() {
        nodState = NodState.Idle
        nodStartMillis = 0L
        nodPeakDelta = 0f
        nodPeakMillis = 0L
        nodMaxLateralDrift = 0f
        loggedReturnFailed = false
    }

    override fun reset() {
        resetTracking()
        baselineNoseY = Float.NaN
        baselineNoseX = Float.NaN
        nodPulseFramesRemaining = 0
        nodPulseScore = 0f
        frameCount = 0
        loggedSizeOnce = false
        loggedDriftIgnored = false
        loggedFaceTooSmall = false
    }
}
