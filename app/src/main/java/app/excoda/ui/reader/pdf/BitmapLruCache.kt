package app.excoda.ui.reader.pdf

import android.graphics.Bitmap
import androidx.core.util.lruCache

class BitmapLruCache<K : Any>(maxSize: Int = DEFAULT_MAX_BYTES) {
    private val cache = lruCache<K, Bitmap>(
        maxSize = maxSize,
        sizeOf = { _, bitmap -> bitmap.byteCount },
    )

    fun get(key: K): Bitmap? = cache.get(key)

    fun put(key: K, bitmap: Bitmap) {
        cache.put(key, bitmap)
    }

    fun evictAll() {
        cache.evictAll()
    }

    private companion object {
        const val DEFAULT_MAX_BYTES = 128 * 1024 * 1024
    }
}
