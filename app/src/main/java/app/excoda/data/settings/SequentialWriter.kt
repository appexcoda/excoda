package app.excoda.data.settings

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class SequentialWriter(private val scope: CoroutineScope) {
    private val lock = Any()
    private var tail: Job? = null
    private val generations = HashMap<Any, Long>()

    fun enqueue(block: suspend () -> Unit) {
        val previous: Job?
        synchronized(lock) {
            previous = tail
            tail = scope.launch {
                previous?.join()
                block()
            }
        }
    }

    fun enqueueLatest(key: Any, block: suspend () -> Unit) {
        val previous: Job?
        val generation: Long
        synchronized(lock) {
            generation = (generations[key] ?: 0L) + 1L
            generations[key] = generation
            previous = tail
            tail = scope.launch {
                previous?.join()
                if (takeIfNewest(key, generation)) block()
            }
        }
    }

    suspend fun awaitPriorWrites() {
        synchronized(lock) { tail }?.join()
    }

    private fun takeIfNewest(key: Any, generation: Long): Boolean = synchronized(lock) {
        if (generations[key] != generation) return false
        generations.remove(key)
        true
    }
}
