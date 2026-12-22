package app.excoda.ui.reader.alphatab

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal class AlphaTabDeferredStyleSync(
    private val awaitFrame: suspend () -> Unit,
    private val apply: suspend (AlphaTabStyleSettings) -> Unit,
) {
    private var pending: AlphaTabStyleSettings? = null
    private var pump: Job? = null

    fun submit(scope: CoroutineScope, style: AlphaTabStyleSettings) {
        pending = style
        if (pump?.isActive != true) {
            pump = scope.launch { drain() }
        }
    }

    private suspend fun drain() {
        while (pending != null) {
            awaitFrame()
            val next = pending ?: break
            pending = null
            apply(next)
        }
    }
}
