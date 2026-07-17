package app.excoda.features.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.compose.runtime.mutableStateMapOf
import androidx.core.graphics.createBitmap
import app.excoda.core.logging.LxLog
import app.excoda.core.ui.BitmapLruCache
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.Collections

private const val TAG = "PdfRendererCore"

class PdfRendererCore(
    context: Context,
    private val uri: Uri,
    private val renderScale: Float = 2.0f
) {
    private val context = context.applicationContext
    private var parcelFileDescriptor: ParcelFileDescriptor? = null
    private var pdfRenderer: PdfRenderer? = null
    
    private val renderMutex = Mutex()
    
    private val renderScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    private val inFlight = Collections.synchronizedSet(mutableSetOf<Int>())
    
    private val cache = BitmapLruCache<Int>(
        tag = TAG,
        isBitmapInUse = { it in _pageBitmaps }
    )
    
    private val _pageBitmaps = mutableStateMapOf<Int, Bitmap>()
    val pageBitmaps: Map<Int, Bitmap> = _pageBitmaps

    private var isClosed = false
    
    val pageCount: Int
        get() = pdfRenderer?.pageCount ?: 0
    
    suspend fun open() = withContext(Dispatchers.IO) {
        LxLog.d(TAG, "Opening document: $uri")
        try {
            parcelFileDescriptor = context.contentResolver.openFileDescriptor(uri, "r")
            parcelFileDescriptor?.let {
                pdfRenderer = PdfRenderer(it)
                LxLog.d(TAG, "Document opened with ${pdfRenderer?.pageCount} pages")
            }
        } catch (e: Exception) {
            LxLog.e(TAG, "Failed to open document", e)
        }
    }
    
    fun requestPages(pagesToRender: List<Int>) {
        if (isClosed) return
        val renderer = this.pdfRenderer ?: return
        LxLog.d(TAG, "Requesting pages: $pagesToRender. Cache size: ${cache.size() / 1024 / 1024}MB")
        
        pagesToRender.forEach { pageIndex ->
            if (pageIndex < 0 || pageIndex >= renderer.pageCount) return@forEach
            
            if (_pageBitmaps.containsKey(pageIndex)) return@forEach

            val cachedBitmap = cache.get(pageIndex)
            if (cachedBitmap != null) {
                LxLog.d(TAG, "Cache hit for page $pageIndex")
                _pageBitmaps[pageIndex] = cachedBitmap
                return@forEach
            }

            if (!inFlight.add(pageIndex)) {
                return@forEach
            }
            
            LxLog.d(TAG, "Cache miss for page $pageIndex, triggering render")
            renderScope.launch {
                try {
                    renderPageInternal(pageIndex)
                } finally {
                    inFlight.remove(pageIndex)
                }
            }
        }
    }
    
    private suspend fun renderPageInternal(pageIndex: Int, scale: Float = renderScale): Bitmap? {
        val renderer = this.pdfRenderer ?: return null
        
        return renderMutex.withLock {
            if (isClosed || !renderScope.isActive) return@withLock null

            cache.get(pageIndex)?.let {
                LxLog.d(TAG, "Double-check cache hit for page $pageIndex")
                if (!isClosed) {
                    withContext(Dispatchers.Main) {
                        if (!isClosed) {
                            _pageBitmaps[pageIndex] = it
                        }
                    }
                }
                return@withLock it 
            }
            
            try {
                renderer.openPage(pageIndex).use { page ->
                    val width = (page.width * scale).toInt()
                    val height = (page.height * scale).toInt()
                    
                    LxLog.d(TAG, "Rendering page $pageIndex at scale $scale (${width}x${height})")
                    val bitmap = createBitmap(width, height, Bitmap.Config.ARGB_8888)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    
                    LxLog.d(TAG, "Render complete for page $pageIndex (${bitmap.byteCount} bytes)")
                    
                    if (isClosed) {
                        bitmap.recycle()
                        return@withLock null
                    }

                    cache.put(pageIndex, bitmap)
                    
                    if (renderScope.isActive && !isClosed) {
                        withContext(Dispatchers.Main) {
                            if (!isClosed) {
                                _pageBitmaps[pageIndex] = bitmap
                            } else {
                                bitmap.recycle()
                            }
                        }
                    } else {
                        return@withLock bitmap
                    }
                    
                    bitmap
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                LxLog.e(TAG, "Error rendering page $pageIndex", e)
                null
            }
        }
    }
    
    fun clearNonVisiblePages(visiblePages: Set<Int>) {
        if (isClosed) return
        _pageBitmaps.keys.toList().forEach { key ->
            if (key !in visiblePages) {
                val bitmap = _pageBitmaps.remove(key)
                if (bitmap != null) {
                    cache.notifyNoLongerInUse(key, bitmap)
                }
            }
        }
    }

    fun close() {
        if (isClosed) return
        LxLog.d(TAG, "Closing PdfRendererCore and clearing cache")
        isClosed = true
        
        val renderer = pdfRenderer
        val pfd = parcelFileDescriptor
        pdfRenderer = null
        parcelFileDescriptor = null
        
        renderScope.cancel()
        
        val bitmapsInState = _pageBitmaps.toMap()
        _pageBitmaps.clear()
        inFlight.clear()
        
        cache.evictAll()
        
        bitmapsInState.forEach { (key, bitmap) ->
            cache.notifyNoLongerInUse(key, bitmap)
        }

        CoroutineScope(Dispatchers.IO).launch {
            try {
                renderMutex.withLock {
                    renderer?.close()
                    pfd?.close()
                    LxLog.d(TAG, "PdfRenderer and PFD closed successfully")
                }
            } catch (e: Exception) {
                LxLog.e(TAG, "Error closing PdfRenderer", e)
            }
        }
    }
}
