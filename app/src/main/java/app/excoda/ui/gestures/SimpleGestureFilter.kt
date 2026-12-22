package app.excoda.ui.gestures

import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration.Companion.milliseconds

private object FilterTokens {
    const val NANOS_PER_MILLI = 1_000_000
    val HEAD_NOD_GATE = 800.milliseconds
}

class SimpleGestureFilter(
    private val config: GestureConfig,
    private val now: () -> Long = { System.nanoTime() / FilterTokens.NANOS_PER_MILLI },
) {

    private val lock = Any()
    private val smoothedScores = ConcurrentHashMap<FaceGestureType, Float>()
    private val consecutiveCounts = ConcurrentHashMap<FaceGestureType, Int>()

    @Volatile
    private var lastHeadNodTriggerTime = 0L

    fun shouldTrigger(type: FaceGestureType, rawScore: Float): Pair<Boolean, Float> = synchronized(lock) {
        if (type == FaceGestureType.HeadNod) return headNodDecision(rawScore)

        val currentSmoothed = smoothedScores[type] ?: 0f
        val filtered = config.smoothingAlpha * rawScore + (1 - config.smoothingAlpha) * currentSmoothed
        smoothedScores[type] = filtered

        val count = if (filtered > config.detectionThreshold) {
            (consecutiveCounts[type] ?: 0) + 1
        } else {
            0
        }
        consecutiveCounts[type] = count

        val shouldTrigger = count >= config.consecutiveFrames
        if (shouldTrigger) {
            consecutiveCounts[type] = 0
            GestureLog.i("Filter", triggeredMessage(type, rawScore, filtered, count))
        }
        Pair(shouldTrigger, filtered)
    }

    private fun headNodDecision(rawScore: Float): Pair<Boolean, Float> {
        val nowMillis = now()
        val sinceLast = (nowMillis - lastHeadNodTriggerTime).milliseconds
        return if (rawScore > 0f && sinceLast > FilterTokens.HEAD_NOD_GATE) {
            lastHeadNodTriggerTime = nowMillis
            GestureLog.i("Filter", "${FaceGestureType.HeadNod.name} DETECTED (discrete pulse): raw=${fmt(rawScore)}")
            Pair(true, rawScore)
        } else {
            Pair(false, rawScore)
        }
    }

    private fun triggeredMessage(type: FaceGestureType, rawScore: Float, filtered: Float, count: Int): String =
        "${type.name} DETECTED: raw=${fmt(rawScore)} filtered=${fmt(filtered)} consecutive=$count"

    fun reset() {
        synchronized(lock) {
            smoothedScores.clear()
            consecutiveCounts.clear()
            lastHeadNodTriggerTime = 0L
            GestureLog.d("Filter", "Filter reset")
        }
    }
}

private fun fmt(value: Float): String = String.format(Locale.US, "%.3f", value)
