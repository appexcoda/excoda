package app.excoda.core.ui

import android.graphics.Bitmap
import androidx.core.util.lruCache
import app.excoda.core.logging.LxLog
import java.util.Collections

class BitmapLruCache<K : Any>(
    private val tag: String,
    maxSize: Int = 128 * 1024 * 1024,
    private val isBitmapInUse: (K) -> Boolean
) {
    private val pendingRecycle = Collections.synchronizedSet(mutableSetOf<K>())

    private val cache = lruCache<K, Bitmap>(
        maxSize = maxSize,
        sizeOf = { _, bitmap -> bitmap.byteCount },
        onEntryRemoved = { evicted, key, oldValue, newValue ->
            if (oldValue === newValue) return@lruCache
            
            if (isBitmapInUse(key)) {
                LxLog.d(tag, "Deferring recycling for item $key leaving cache (evicted=$evicted, still in use)")
                pendingRecycle.add(key)
            } else {
                LxLog.d(tag, "Recycling item $key leaving cache immediately (evicted=$evicted)")
                oldValue.recycle()
            }
        }
    )

    fun get(key: K): Bitmap? = cache.get(key)

    fun put(key: K, bitmap: Bitmap) {
        pendingRecycle.remove(key)
        cache.put(key, bitmap)
    }

    fun remove(key: K): Bitmap? = cache.remove(key)

    fun evictAll() {
        cache.evictAll()
    }

    fun snapshot(): Map<K, Bitmap> = cache.snapshot()

    fun size(): Int = cache.size()

    fun notifyNoLongerInUse(key: K, bitmap: Bitmap) {
        if (pendingRecycle.remove(key)) {
            LxLog.d(tag, "Recycling deferred item $key (no longer in use)")
            if (!bitmap.isRecycled) {
                bitmap.recycle()
            }
        }
    }
}
