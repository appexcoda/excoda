package app.excoda.ui.gestures.detectors

import app.excoda.ui.gestures.GestureLog
import java.util.Locale

internal fun normalizeScore(score: Float, threshold: Float): Float {
    val t = threshold.coerceIn(0f, NormalizationTokens.MAX_THRESHOLD)
    if (score <= t) return NormalizationTokens.FLOOR
    val scaled = NormalizationTokens.FLOOR + 0.55f * (score - t) / (1f - t)
    return scaled.coerceIn(NormalizationTokens.FLOOR, NormalizationTokens.CEILING)
}

internal fun logNormalizedGesture(name: String, score: Float, normalized: Float) {
    val text = "$name: score=${String.format(Locale.US, "%.2f", score)} " +
        "normalized=${String.format(Locale.US, "%.2f", normalized)}"
    GestureLog.d("BlendShapes", text)
}
