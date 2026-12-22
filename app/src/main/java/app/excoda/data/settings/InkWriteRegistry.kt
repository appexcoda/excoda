package app.excoda.data.settings

import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

class InkWriteRegistry(private val scope: CoroutineScope, private val now: () -> Long = System::currentTimeMillis) {
    private val writers = ConcurrentHashMap<String, SequentialWriter>()
    private val stamps = ConcurrentHashMap<String, AtomicLong>()

    fun writerFor(uri: Uri): SequentialWriter = writers.computeIfAbsent(uri.toString()) { SequentialWriter(scope) }

    fun seed(uri: Uri, highWaterMark: Long) {
        stamps.computeIfAbsent(uri.toString()) { AtomicLong(highWaterMark) }
            .updateAndGet { previous -> maxOf(previous, highWaterMark) }
    }

    fun nextStamp(uri: Uri): Long {
        val counter = stamps.computeIfAbsent(uri.toString()) { AtomicLong(0) }
        while (true) {
            val previous = counter.get()
            val wallClock = now()
            val next = if (wallClock > previous) wallClock else previous + 1
            if (counter.compareAndSet(previous, next)) return next
        }
    }
}
