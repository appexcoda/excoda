package app.excoda.core.facegestures

import app.excoda.core.logging.LxLog
import app.excoda.core.settings.GestureMode
import java.util.Locale
import kotlin.math.abs

class BlendShapeDetector(
    var gestureMode: GestureMode = GestureMode.MOUTH_MOVEMENTS
) : GestureDetector {

    private companion object {
        private const val FOREHEAD_INDEX = 10
        private const val NOSE_TIP_INDEX = 1
        private const val CHIN_INDEX = 152
        private const val FACE_LEFT_INDEX = 234
        private const val FACE_RIGHT_INDEX = 454
        private const val MIN_FACE_HEIGHT = 0.08f
        private const val MIN_FACE_WIDTH = 0.10f
        private const val NOD_DOWN_THRESHOLD = 0.11f
        private const val NOD_RETURN_THRESHOLD = 0.02f
        private const val NOD_MIN_PEAK = 0.14f
        private const val NOD_MIN_WINDOW_MS = 380L
        private const val NOD_MAX_WINDOW_MS = 1600L
        private const val NOD_MIN_DOWNSTROKE_MS = 180L
        private const val NOD_MAX_LATERAL_DRIFT_RATIO = 0.12f
        private const val NOD_PULSE_FRAMES = 4
        private const val BASELINE_ALPHA_IDLE = 0.05f
        private const val BASELINE_ALPHA_TRACKING = 0.01f
    }

    private enum class NodState {
        Idle,
        Downstroke
    }

    private var frameCount = 0
    private val logPeriod = 30
    private var nodState = NodState.Idle
    private var baselineNoseY = Float.NaN
    private var baselineNoseX = Float.NaN
    private var nodStartMillis = 0L
    private var nodPeakDelta = 0f
    private var nodPeakMillis = 0L
    private var nodMaxLateralDrift = 0f
    private var nodPulseFramesRemaining = 0
    private var nodPulseScore = 0f

    override fun detect(face: FaceResult): Map<FaceGestureType, Float> {
        val rawScores = face.blendshapes
            ?.associate { it.categoryName() to it.score() }
            ?: emptyMap()

        frameCount++
        if (frameCount % logPeriod == 0) {
            val active = rawScores.filter { it.value > 0.1f }
            if (active.isNotEmpty()) {
                LxLog.d("BlendShapes", "Active: ${active.map { "${it.key}=${String.format(Locale.US, "%.2f", it.value)}" }.joinToString(", ")}")
            }
        }

        val gestures = when (gestureMode) {
            GestureMode.MOUTH_MOVEMENTS -> detectMouthMovements(rawScores)
            GestureMode.BROW_SMILE -> detectBrowSmile(rawScores)
        }.toMutableMap()

        val nodScore = detectHeadNod(face)
        if (nodScore > 0f) {
            gestures[FaceGestureType.HeadNod] = nodScore
        }

        return gestures
    }

    private fun detectMouthMovements(scores: Map<String, Float>): Map<FaceGestureType, Float> {
        return buildMap {
            val mouthRight = scores["mouthRight"] ?: 0f
            if (mouthRight > 0.15f) {
                LxLog.d("BlendShapes", "MouthStretchRight: ${String.format(Locale.US, "%.2f", mouthRight)}")
                put(FaceGestureType.MouthStretchRight, mouthRight)
            }

            val mouthLeft = scores["mouthLeft"] ?: 0f
            if (mouthLeft > 0.15f) {
                LxLog.d("BlendShapes", "MouthStretchLeft: ${String.format(Locale.US, "%.2f", mouthLeft)}")
                put(FaceGestureType.MouthStretchLeft, mouthLeft)
            }
        }
    }

    private fun detectBrowSmile(scores: Map<String, Float>): Map<FaceGestureType, Float> {
        return buildMap {
            val browOuterUpRight = scores["browOuterUpRight"] ?: 0f
            val browOuterUpLeft = scores["browOuterUpLeft"] ?: 0f

            val asymmetry = browOuterUpRight - browOuterUpLeft

            if (browOuterUpRight > 0.08f && asymmetry > 0.12f) {
                val elevationScore = browOuterUpRight.coerceIn(0f, 1f)
                val asymmetryScore = (asymmetry / 0.3f).coerceIn(0f, 1f)
                val finalScore = (elevationScore * 0.7f + asymmetryScore * 0.3f).coerceIn(0f, 1f)
                put(FaceGestureType.BrowRaiseRight, finalScore)
            }

            val smileLeft = scores["mouthSmileLeft"] ?: 0f
            val smileRight = scores["mouthSmileRight"] ?: 0f
            val averageSmile = (smileLeft + smileRight) / 2f
            val smileDiff = abs(smileLeft - smileRight)

            if (averageSmile > 0.3f && smileDiff < 0.3f) {
                put(FaceGestureType.Smile, averageSmile)
            }
        }
    }

    private fun detectHeadNod(face: FaceResult): Float {
        val landmarks = face.landmarks
        if (landmarks.size <= FACE_RIGHT_INDEX) return consumeNodPulseIfAny()

        val forehead = landmarks[FOREHEAD_INDEX]
        val nose = landmarks[NOSE_TIP_INDEX]
        val chin = landmarks[CHIN_INDEX]
        val faceLeft = landmarks[FACE_LEFT_INDEX]
        val faceRight = landmarks[FACE_RIGHT_INDEX]

        val faceHeight = (chin.y() - forehead.y()).coerceAtLeast(0f)
        val faceWidth = abs(faceRight.x() - faceLeft.x()).coerceAtLeast(0f)
        if (faceHeight < MIN_FACE_HEIGHT || faceWidth < MIN_FACE_WIDTH) {
            resetNodTracking()
            baselineNoseY = Float.NaN
            baselineNoseX = Float.NaN
            return 0f
        }

        val normalizedNoseY = ((nose.y() - forehead.y()) / faceHeight).coerceIn(-0.5f, 1.5f)
        val normalizedNoseX = ((nose.x() - faceLeft.x()) / faceWidth).coerceIn(-0.5f, 1.5f)

        if (baselineNoseY.isNaN()) {
            baselineNoseY = normalizedNoseY
            baselineNoseX = normalizedNoseX
            return consumeNodPulseIfAny()
        }

        val baselineAlpha = if (nodState == NodState.Idle) BASELINE_ALPHA_IDLE else BASELINE_ALPHA_TRACKING
        baselineNoseY += (normalizedNoseY - baselineNoseY) * baselineAlpha
        baselineNoseX += (normalizedNoseX - baselineNoseX) * baselineAlpha

        val delta = normalizedNoseY - baselineNoseY
        val lateralDrift = abs(normalizedNoseX - baselineNoseX)
        val now = System.currentTimeMillis()

        when (nodState) {
            NodState.Idle -> {
                if (delta > NOD_DOWN_THRESHOLD && lateralDrift <= NOD_MAX_LATERAL_DRIFT_RATIO) {
                    nodState = NodState.Downstroke
                    nodStartMillis = now
                    nodPeakDelta = delta
                    nodPeakMillis = now
                    nodMaxLateralDrift = lateralDrift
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
                if (elapsed > NOD_MAX_WINDOW_MS || nodMaxLateralDrift > NOD_MAX_LATERAL_DRIFT_RATIO) {
                    resetNodTracking()
                } else if (delta < NOD_RETURN_THRESHOLD && nodPeakDelta >= NOD_MIN_PEAK) {
                    val downstrokeDuration = nodPeakMillis - nodStartMillis
                    if (elapsed >= NOD_MIN_WINDOW_MS && downstrokeDuration >= NOD_MIN_DOWNSTROKE_MS) {
                        val score = ((nodPeakDelta - NOD_MIN_PEAK) / 0.18f).coerceIn(0.75f, 1f)
                        nodPulseScore = score
                        nodPulseFramesRemaining = NOD_PULSE_FRAMES
                        LxLog.d("BlendShapes", "HeadNod strong: ${String.format(Locale.US, "%.2f", score)} (amp=${String.format(Locale.US, "%.2f", nodPeakDelta)}, dur=${elapsed}ms)")
                    }
                    resetNodTracking()
                }
            }
        }

        return consumeNodPulseIfAny()
    }

    private fun consumeNodPulseIfAny(): Float {
        if (nodPulseFramesRemaining <= 0) return 0f
        nodPulseFramesRemaining--
        return nodPulseScore
    }

    private fun resetNodTracking() {
        nodState = NodState.Idle
        nodStartMillis = 0L
        nodPeakDelta = 0f
        nodPeakMillis = 0L
        nodMaxLateralDrift = 0f
    }

}