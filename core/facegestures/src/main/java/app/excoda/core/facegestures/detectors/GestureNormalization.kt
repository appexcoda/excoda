package app.excoda.core.facegestures.detectors

import app.excoda.core.logging.LxLog
import java.util.Locale

internal fun normalizeScore(score: Float, threshold: Float): Float {
    val t = threshold.coerceIn(0f, 0.95f)
    if (score <= t) return 0.45f
    return (0.45f + 0.55f * (score - t) / (1f - t))
        .coerceIn(0.45f, 1f)
}

internal fun logNormalizedGesture(
    name: String,
    score: Float,
    normalized: Float
) {
    LxLog.d("BlendShapes", "$name: score=${String.format(Locale.US, "%.2f", score)} normalized=${String.format(Locale.US, "%.2f", normalized)}")
}
