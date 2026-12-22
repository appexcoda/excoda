package app.excoda.ui.gestures.detectors

import app.excoda.ui.gestures.FaceResult
import app.excoda.ui.gestures.GestureLog
import app.excoda.ui.gestures.HeadNodThresholds
import com.google.mediapipe.tasks.components.containers.NormalizedLandmark
import java.util.Locale
import kotlin.math.abs
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

private object NodTokens {
    const val TAG = "HeadNod"
    const val FOREHEAD_INDEX = 10
    const val NOSE_TIP_INDEX = 1
    const val CHIN_INDEX = 152
    const val FACE_LEFT_INDEX = 234
    const val FACE_RIGHT_INDEX = 454
    const val MIN_FACE_HEIGHT = 0.08f
    const val MIN_FACE_WIDTH = 0.10f
    const val NOD_PULSE_FRAMES = 4
    const val BASELINE_ALPHA_IDLE = 0.05f
    const val BASELINE_ALPHA_TRACKING = 0.01f
    const val LOG_PERIOD_FRAMES = 15
    const val WIDE_FACE_DRIFT_FACTOR = 1.8f
    const val NORMALIZED_MIN = -0.5f
    const val NORMALIZED_MAX = 1.5f
    const val SCORE_SPAN = 0.18f
    const val MIN_PULSE_SCORE = 0.75f
    const val NANOS_PER_MILLI = 1_000_000
}

private const val MAXSCORE = 1f

private data class FaceGeometry(
    val normalizedNoseY: Float,
    val normalizedNoseX: Float,
    val faceHeight: Float,
    val faceWidth: Float,
    val maxDrift: Float,
)

class HeadNodDetector(
    private val thresholds: HeadNodThresholds = HeadNodThresholds(),
    private val now: () -> Long = { System.nanoTime() / NodTokens.NANOS_PER_MILLI },
) : LandmarkGestureDetector {

    private enum class NodState { Idle, Downstroke }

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
    private var loggedDriftIgnored = false
    private var loggedFaceTooSmall = false
    private var loggedGeometryNotFinite = false

    override fun detect(face: FaceResult): Float? {
        frameCount++
        val landmarks = face.landmarks
        logLandmarkCountOnce(landmarks.size)
        val geometry = if (landmarks.size > NodTokens.FACE_RIGHT_INDEX) geometryOf(landmarks) else null
        return when {
            landmarks.size <= NodTokens.FACE_RIGHT_INDEX -> onMissingLandmarks(landmarks.size)
            geometry == null -> onUnusableGeometry()
            baselineNoseY.isNaN() -> onBaselineFrame(geometry)
            else -> trackThenEmit(geometry)
        }
    }

    private fun logLandmarkCountOnce(size: Int) {
        if (loggedSizeOnce) return
        loggedSizeOnce = true
        GestureLog.d(NodTokens.TAG, "landmark count=$size")
    }

    private fun onMissingLandmarks(size: Int): Float? {
        if (frameCount % NodTokens.LOG_PERIOD_FRAMES == 0) {
            GestureLog.d(NodTokens.TAG, "no landmarks (size=$size)")
        }
        return consumeNodPulseIfAny()
    }

    private fun onUnusableGeometry(): Float? {
        resetTracking()
        baselineNoseY = Float.NaN
        baselineNoseX = Float.NaN
        return consumeNodPulseIfAny()
    }

    private fun onBaselineFrame(geometry: FaceGeometry): Float? {
        baselineNoseY = geometry.normalizedNoseY
        baselineNoseX = geometry.normalizedNoseX
        GestureLog.d(NodTokens.TAG, "baseline set noseY=${f3(baselineNoseY)} noseX=${f3(baselineNoseX)}")
        return consumeNodPulseIfAny()
    }

    private fun trackThenEmit(geometry: FaceGeometry): Float? {
        trackNod(geometry)
        return consumeNodPulseIfAny()
    }

    private fun geometryOf(landmarks: List<NormalizedLandmark>): FaceGeometry? {
        val forehead = landmarks[NodTokens.FOREHEAD_INDEX]
        val nose = landmarks[NodTokens.NOSE_TIP_INDEX]
        val chin = landmarks[NodTokens.CHIN_INDEX]
        val faceLeft = landmarks[NodTokens.FACE_LEFT_INDEX]
        val faceRight = landmarks[NodTokens.FACE_RIGHT_INDEX]

        val faceHeight = (chin.y() - forehead.y()).coerceAtLeast(0f)
        val faceWidth = abs(faceRight.x() - faceLeft.x()).coerceAtLeast(0f)
        logGeometryPeriodically(nose, forehead, chin, faceLeft, faceRight, faceHeight, faceWidth)

        val geometryIsFinite = faceHeight.isFinite() &&
            faceWidth.isFinite() &&
            nose.x().isFinite() &&
            nose.y().isFinite()
        if (!geometryIsFinite || faceHeight < NodTokens.MIN_FACE_HEIGHT || faceWidth < NodTokens.MIN_FACE_WIDTH) {
            if (geometryIsFinite) {
                logFaceTooSmall(faceHeight, faceWidth)
            } else {
                logGeometryNotFinite(nose, forehead, chin, faceLeft, faceRight, faceHeight, faceWidth)
            }
            return null
        }
        loggedFaceTooSmall = false
        loggedGeometryNotFinite = false

        val maxDrift = if (faceWidth > faceHeight) {
            thresholds.maxLateralDriftRatio * NodTokens.WIDE_FACE_DRIFT_FACTOR
        } else {
            thresholds.maxLateralDriftRatio
        }

        return FaceGeometry(
            normalizedNoseY = ((nose.y() - forehead.y()) / faceHeight)
                .coerceIn(NodTokens.NORMALIZED_MIN, NodTokens.NORMALIZED_MAX),
            normalizedNoseX = ((nose.x() - faceLeft.x()) / faceWidth)
                .coerceIn(NodTokens.NORMALIZED_MIN, NodTokens.NORMALIZED_MAX),
            faceHeight = faceHeight,
            faceWidth = faceWidth,
            maxDrift = maxDrift,
        )
    }

    private fun trackNod(geometry: FaceGeometry) {
        val baselineAlpha = if (nodState == NodState.Idle) {
            NodTokens.BASELINE_ALPHA_IDLE
        } else {
            NodTokens.BASELINE_ALPHA_TRACKING
        }
        baselineNoseY += (geometry.normalizedNoseY - baselineNoseY) * baselineAlpha
        baselineNoseX += (geometry.normalizedNoseX - baselineNoseX) * baselineAlpha

        val delta = geometry.normalizedNoseY - baselineNoseY
        val lateralDrift = abs(geometry.normalizedNoseX - baselineNoseX)
        val nowMillis = now()
        logTrackPeriodically(delta, lateralDrift, geometry)

        when (nodState) {
            NodState.Idle -> handleIdle(delta, lateralDrift, geometry.maxDrift, nowMillis)
            NodState.Downstroke -> handleDownstroke(delta, lateralDrift, geometry.maxDrift, nowMillis)
        }
    }

    private fun handleIdle(delta: Float, lateralDrift: Float, maxDrift: Float, now: Long) {
        if (delta <= thresholds.downThreshold) {
            loggedDriftIgnored = false
            return
        }
        if (lateralDrift > maxDrift) {
            logDriftIgnored(delta, lateralDrift, maxDrift)
            return
        }
        nodState = NodState.Downstroke
        nodStartMillis = now
        nodPeakDelta = delta
        nodPeakMillis = now
        nodMaxLateralDrift = lateralDrift
        GestureLog.d(
            NodTokens.TAG,
            "downstroke START delta=${f3(delta)} drift=${f3(lateralDrift)}",
        )
        loggedDriftIgnored = false
    }

    private fun logDriftIgnored(delta: Float, lateralDrift: Float, maxDrift: Float) {
        if (loggedDriftIgnored) return
        GestureLog.d(
            NodTokens.TAG,
            "downstroke start IGNORED: delta=${f3(delta)} (threshold=${f3(thresholds.downThreshold)}) " +
                "but lateralDrift=${f3(lateralDrift)} exceeds maxLateralDriftRatio=${f3(maxDrift)}",
        )
        loggedDriftIgnored = true
    }

    private fun handleDownstroke(delta: Float, lateralDrift: Float, maxDrift: Float, now: Long) {
        if (delta > nodPeakDelta) {
            nodPeakDelta = delta
            nodPeakMillis = now
        }
        if (lateralDrift > nodMaxLateralDrift) {
            nodMaxLateralDrift = lateralDrift
        }

        val elapsed = (now - nodStartMillis).milliseconds
        when {
            elapsed > thresholds.maxWindow -> abortNod(
                "maxWindow(${elapsed.inWholeMilliseconds} ms > ${thresholds.maxWindow.inWholeMilliseconds} ms)",
            )

            nodMaxLateralDrift > maxDrift -> abortNod(
                "lateralDrift(${f3(nodMaxLateralDrift)} > ${f3(maxDrift)})",
            )

            delta < thresholds.returnThreshold -> completeNod(elapsed)
        }
    }

    private fun abortNod(reason: String) {
        GestureLog.d(NodTokens.TAG, "reset: $reason peak=${f3(nodPeakDelta)}")
        resetTracking()
    }

    private fun completeNod(elapsed: Duration) {
        if (nodPeakDelta < thresholds.minPeak) {
            GestureLog.d(
                NodTokens.TAG,
                "return-but-failed: peak too small peak=${f3(nodPeakDelta)} " +
                    "< minPeak=${f3(thresholds.minPeak)}",
            )
            resetTracking()
            return
        }

        val downstroke = (nodPeakMillis - nodStartMillis).milliseconds
        if (elapsed < thresholds.minWindow || downstroke < thresholds.minDownstroke) {
            GestureLog.d(
                NodTokens.TAG,
                "return-but-failed: peak=${f3(nodPeakDelta)} dur=${elapsed.inWholeMilliseconds} ms " +
                    "(min=${thresholds.minWindow.inWholeMilliseconds} ms) " +
                    "downstroke=${downstroke.inWholeMilliseconds} ms " +
                    "(min=${thresholds.minDownstroke.inWholeMilliseconds} ms)",
            )
            resetTracking()
            return
        }

        val score = ((nodPeakDelta - thresholds.minPeak) / NodTokens.SCORE_SPAN)
            .coerceIn(NodTokens.MIN_PULSE_SCORE, MAXSCORE)
        nodPulseScore = score
        nodPulseFramesRemaining = NodTokens.NOD_PULSE_FRAMES
        GestureLog.d(
            NodTokens.TAG,
            "DETECTED: score=${f2(score)} amp=${f2(nodPeakDelta)} dur=${elapsed.inWholeMilliseconds}ms " +
                "downstroke=${downstroke.inWholeMilliseconds}ms",
        )
        resetTracking()
    }

    private fun consumeNodPulseIfAny(): Float? {
        if (nodPulseFramesRemaining <= 0) return null
        nodPulseFramesRemaining--
        GestureLog.d(
            NodTokens.TAG,
            "pulse emit remaining=$nodPulseFramesRemaining score=${f2(nodPulseScore)}",
        )
        return nodPulseScore
    }

    private fun logGeometryPeriodically(
        nose: NormalizedLandmark,
        forehead: NormalizedLandmark,
        chin: NormalizedLandmark,
        faceLeft: NormalizedLandmark,
        faceRight: NormalizedLandmark,
        faceHeight: Float,
        faceWidth: Float,
    ) {
        if (frameCount % NodTokens.LOG_PERIOD_FRAMES != 0) return
        GestureLog.d(NodTokens.TAG, geometryText(nose, forehead, chin, faceLeft, faceRight, faceHeight, faceWidth))
    }

    private fun geometryText(
        nose: NormalizedLandmark,
        forehead: NormalizedLandmark,
        chin: NormalizedLandmark,
        faceLeft: NormalizedLandmark,
        faceRight: NormalizedLandmark,
        faceHeight: Float,
        faceWidth: Float,
    ): String = "idx[1]=(${f3(nose.x())},${f3(nose.y())}) " +
        "idx[10]=(${f3(forehead.x())},${f3(forehead.y())}) " +
        "idx[152]=(${f3(chin.x())},${f3(chin.y())}) " +
        "idx[234]=(${f3(faceLeft.x())},${f3(faceLeft.y())}) " +
        "idx[454]=(${f3(faceRight.x())},${f3(faceRight.y())}) " +
        "h=${f3(faceHeight)} w=${f3(faceWidth)}"

    private fun logGeometryNotFinite(
        nose: NormalizedLandmark,
        forehead: NormalizedLandmark,
        chin: NormalizedLandmark,
        faceLeft: NormalizedLandmark,
        faceRight: NormalizedLandmark,
        faceHeight: Float,
        faceWidth: Float,
    ) {
        if (loggedGeometryNotFinite) return
        GestureLog.d(
            NodTokens.TAG,
            "geometry not finite ${geometryText(nose, forehead, chin, faceLeft, faceRight, faceHeight, faceWidth)}",
        )
        loggedGeometryNotFinite = true
    }

    private fun logTrackPeriodically(delta: Float, lateralDrift: Float, geometry: FaceGeometry) {
        if (frameCount % NodTokens.LOG_PERIOD_FRAMES != 0) return
        GestureLog.d(
            NodTokens.TAG,
            "state=$nodState delta=${f3(delta)} drift=${f3(lateralDrift)} " +
                "noseY=${f3(geometry.normalizedNoseY)} baseY=${f3(baselineNoseY)} " +
                "peak=${f3(nodPeakDelta)} curH=${f3(geometry.faceHeight)} curW=${f3(geometry.faceWidth)}",
        )
    }

    private fun logFaceTooSmall(faceHeight: Float, faceWidth: Float) {
        if (loggedFaceTooSmall) return
        GestureLog.d(
            NodTokens.TAG,
            "face too small h=${f3(faceHeight)} (min=${NodTokens.MIN_FACE_HEIGHT}) " +
                "w=${f3(faceWidth)} (min=${NodTokens.MIN_FACE_WIDTH})",
        )
        loggedFaceTooSmall = true
    }

    private fun resetTracking() {
        nodState = NodState.Idle
        nodStartMillis = 0L
        nodPeakDelta = 0f
        nodPeakMillis = 0L
        nodMaxLateralDrift = 0f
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
        loggedGeometryNotFinite = false
    }
}

private fun f2(value: Float): String = String.format(Locale.US, "%.2f", value)

private fun f3(value: Float): String = String.format(Locale.US, "%.3f", value)
