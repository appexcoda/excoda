package app.excoda.ui

internal object FlowRetry {
    const val INITIAL_DELAY_MILLIS = 1_000L
    const val MAX_DELAY_MILLIS = 30_000L
    const val MAX_SHIFT = 30

    fun delayMillis(attempt: Int): Long =
        (INITIAL_DELAY_MILLIS shl (attempt - 1).coerceIn(0, MAX_SHIFT)).coerceAtMost(MAX_DELAY_MILLIS)
}
