package app.excoda.ui

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.isActive
import kotlin.time.Duration.Companion.milliseconds

internal fun <T> recoveringFlow(
    lastValue: T,
    source: () -> Flow<T>,
    onFailure: suspend () -> Unit,
    onRecovered: suspend () -> Unit = {},
): Flow<T> = flow {
    var current = lastValue
    var failureReported = false
    var attempt = 0
    while (currentCoroutineContext().isActive) {
        try {
            source().collect { value ->
                val wasFailed = failureReported
                current = value
                failureReported = false
                attempt = 0
                emit(value)
                if (wasFailed) onRecovered()
            }
            if (failureReported) {
                onRecovered()
            }
            break
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            attempt += 1
            if (!failureReported) {
                onFailure()
                failureReported = true
            }
            emit(current)
            delay(FlowRetry.delayMillis(attempt).milliseconds)
        }
    }
}
