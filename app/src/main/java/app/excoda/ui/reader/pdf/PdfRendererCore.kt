package app.excoda.ui.reader.pdf

import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.compose.runtime.mutableStateMapOf
import androidx.core.graphics.createBitmap
import app.excoda.data.crop.CropDetectionReason
import app.excoda.data.crop.PageContentDetection
import app.excoda.data.crop.PageContentDetector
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
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.sqrt

internal object PdfPageBudget {
    const val BYTES_PER_PIXEL = 4
    const val MAX_BYTES = 64L * 1024 * 1024
    const val REDUCED_MAX_BYTES = 32L * 1024 * 1024
    const val MAX_SIDE_PX = 8_192

    fun accepts(widthPx: Int, heightPx: Int): Boolean {
        val sidesInRange = widthPx in 1..MAX_SIDE_PX && heightPx in 1..MAX_SIDE_PX
        return sidesInRange && widthPx.toLong() * heightPx * BYTES_PER_PIXEL <= MAX_BYTES
    }

    fun scaleFor(widthPt: Int, heightPt: Int, base: Float): Float {
        if (widthPt < 1 || heightPt < 1 || accepts((widthPt * base).toInt(), (heightPt * base).toInt())) return base
        val sideScale = MAX_SIDE_PX.toFloat() / maxOf(widthPt, heightPt)
        val byteScale = sqrt(REDUCED_MAX_BYTES.toDouble() / BYTES_PER_PIXEL / (widthPt.toDouble() * heightPt)).toFloat()
        return minOf(base, sideScale, byteScale)
    }
}

internal interface PdfPageReader : AutoCloseable {
    val pageCount: Int
    fun readPage(pageIndex: Int, render: (widthPt: Int, heightPt: Int, draw: (Bitmap) -> Unit) -> Bitmap?): Bitmap?
    fun readPagePixels(pageIndex: Int): PdfPagePixels?
}

private class PlatformPdfPageReader(descriptor: ParcelFileDescriptor) : PdfPageReader {
    private val renderer = PdfRenderer(descriptor)

    override val pageCount: Int
        get() = renderer.pageCount

    override fun readPage(
        pageIndex: Int,
        render: (widthPt: Int, heightPt: Int, draw: (Bitmap) -> Unit) -> Bitmap?,
    ): Bitmap? = renderer.openPage(pageIndex).use { page ->
        render(page.width, page.height) { bitmap ->
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        }
    }

    override fun readPagePixels(pageIndex: Int): PdfPagePixels? = renderer.openPage(pageIndex).use { page ->
        val size = PageContentDetector.rasterSize(page.width, page.height)
        val bitmap = createBitmap(size.widthPx, size.heightPx, Bitmap.Config.ARGB_8888)

        try {
            bitmap.eraseColor(BITMAP_WHITE)
            val matrix = Matrix().apply {
                setScale(size.widthPx / page.width.toFloat(), size.heightPx / page.height.toFloat())
            }
            page.render(bitmap, null, matrix, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            val argb = IntArray(size.widthPx * size.heightPx)
            bitmap.getPixels(argb, 0, size.widthPx, 0, 0, size.widthPx, size.heightPx)
            PdfPagePixels(page.width, page.height, size.widthPx, size.heightPx, argb)
        } finally {
            bitmap.recycle()
        }
    }

    override fun close() {
        renderer.close()
    }

    private companion object {
        const val BITMAP_WHITE = -1
    }
}

class PdfRendererCore(
    private val parcelFileDescriptor: ParcelFileDescriptor,
    val renderScale: Float = PdfBitmapTokens.PX_PER_DP,
) {
    internal var openPageReader: (ParcelFileDescriptor) -> PdfPageReader = ::PlatformPdfPageReader

    internal var analyzePixels: (PdfPagePixels) -> PageContentDetection =
        { pixels ->
            PageContentDetector.detect(pixels.widthPx, pixels.heightPx, pixels.argb)
        }

    @Volatile private var pageReader: PdfPageReader? = null

    @Volatile private var cachedPageCount = 0

    private val renderMutex = Mutex()

    private val renderScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    private val cacheLock = Any()

    private val retainedCounts = HashMap<Int, Int>()

    private val inFlight = HashMap<Int, Long>()

    private var nextRenderToken = 0L

    private val failedPageSet = mutableSetOf<Int>()

    private val pageScales = HashMap<Int, Float>()

    private val cache = BitmapLruCache<Int>()

    private val _pageBitmaps = mutableStateMapOf<Int, Bitmap>()
    val pageBitmaps: Map<Int, Bitmap> = _pageBitmaps

    private val failedPages = mutableStateMapOf<Int, Unit>()

    private val closed = AtomicBoolean(false)

    private val isClosed: Boolean
        get() = closed.get()

    val pageCount: Int
        get() = cachedPageCount

    suspend fun openRenderer(): Unit = withContext(Dispatchers.IO) {
        Log.d(TAG, "Opening renderer")
        try {
            val opened = openPageReader(parcelFileDescriptor)
            pageReader = opened
            cachedPageCount = opened.pageCount
            Log.d(TAG, "Document opened with $cachedPageCount pages")
        } catch (expected: Exception) {
            Log.e(TAG, "Failed to open document", expected)
            throw expected
        }
    }

    internal suspend fun detectPageContent(pageIndex: Int): PdfPageAnalysis? {
        val reader = pageReader ?: return null
        return try {
            renderPixels(reader, pageIndex)?.let { image ->
                analyze(image).also { analysis ->
                    Log.d(TAG, "crop analysis of page $pageIndex: ${analysis.detection.diagnostics}")
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (expected: Throwable) {
            Log.w(TAG, "Analysis render of page $pageIndex failed", expected)
            PdfPageAnalysis(0, 0, PageContentDetection(null, 0f, CropDetectionReason.RENDER_FAILED))
        }
    }

    private suspend fun renderPixels(reader: PdfPageReader, pageIndex: Int): PdfPagePixels? =
        withContext(Dispatchers.IO) {
            renderMutex.withLock {
                if (isClosed) return@withLock null
                reader.readPagePixels(pageIndex)
            }
        }

    private suspend fun analyze(image: PdfPagePixels): PdfPageAnalysis = withContext(Dispatchers.Default) {
        PdfPageAnalysis(image.widthPt, image.heightPt, analyzePixels(image))
    }
    fun retainPages(pages: Collection<Int>) {
        synchronized(cacheLock) {
            if (isClosed) return
            pages.forEach { page ->
                retainedCounts[page] = (retainedCounts[page] ?: 0) + 1
            }
        }
    }

    fun releasePages(pages: Collection<Int>) {
        val released = mutableListOf<Int>()
        synchronized(cacheLock) {
            if (isClosed) return
            pages.forEach { page ->
                val count = retainedCounts[page]
                when {
                    count == null -> {}

                    count <= 1 -> {
                        retainedCounts.remove(page)
                        released.add(page)
                    }

                    else -> retainedCounts[page] = count - 1
                }
            }
        }
        released.forEach { page ->
            _pageBitmaps.remove(page)
        }
    }

    fun requestPages(pagesToRender: List<Int>) {
        if (isClosed) return
        val totalPages = cachedPageCount
        if (totalPages <= 0) return
        Log.d(TAG, "Requesting pages: $pagesToRender")

        pagesToRender.forEach { pageIndex ->
            if (pageIndex !in 0 until totalPages) return@forEach
            if (_pageBitmaps.containsKey(pageIndex)) return@forEach
            if (failedPages.containsKey(pageIndex)) return@forEach

            val cachedBitmap = claimCachedOrStartRender(pageIndex)
            if (cachedBitmap != null) {
                Log.d(TAG, "Cache hit for page $pageIndex")
                publishOnMain(pageIndex, cachedBitmap)
            }
        }
    }

    private fun claimCachedOrStartRender(pageIndex: Int): Bitmap? {
        var launchToken: Long? = null
        val cachedBitmap = synchronized(cacheLock) {
            if (isClosed || pageIndex !in retainedCounts || pageIndex in failedPageSet) return null
            val hit = cache.get(pageIndex)
            if (hit == null && pageIndex !in inFlight) {
                val token = ++nextRenderToken
                inFlight[pageIndex] = token
                launchToken = token
            }
            hit
        }
        launchToken?.let { token -> launchRender(pageIndex, token) }
        return cachedBitmap
    }

    private fun launchRender(pageIndex: Int, token: Long) {
        Log.d(TAG, "Cache miss for page $pageIndex, triggering render")
        renderScope.launch {
            try {
                renderPageInternal(pageIndex, token)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (expected: Throwable) {
                Log.e(TAG, "Render of page $pageIndex failed", expected)
                markFailed(pageIndex)
            } finally {
                synchronized(cacheLock) {
                    clearInFlightLocked(pageIndex, token)
                }
            }
        }
    }

    private fun clearInFlightLocked(pageIndex: Int, token: Long) {
        if (inFlight[pageIndex] == token) {
            inFlight.remove(pageIndex)
        }
    }

    private fun publishOnMain(pageIndex: Int, bitmap: Bitmap) {
        val keep = synchronized(cacheLock) {
            !isClosed && pageIndex in retainedCounts
        }
        if (keep) {
            _pageBitmaps[pageIndex] = bitmap
        }
    }

    private suspend fun renderPageInternal(pageIndex: Int, token: Long, scale: Float = renderScale): Bitmap? {
        val reader = this.pageReader ?: return null

        return renderMutex.withLock {
            if (isClosed || !renderScope.isActive) return@withLock null

            val cached = synchronized(cacheLock) {
                if (isClosed || pageIndex !in retainedCounts) {
                    clearInFlightLocked(pageIndex, token)
                    return@withLock null
                }
                cache.get(pageIndex)
            }

            if (cached != null) {
                Log.d(TAG, "Double-check cache hit for page $pageIndex")
                publishOrDrop(pageIndex, token, cached)
                return@withLock cached
            }

            renderUncachedPage(pageIndex, token, reader, scale)
        }
    }

    private suspend fun renderUncachedPage(pageIndex: Int, token: Long, reader: PdfPageReader, scale: Float): Bitmap? {
        var owned: Bitmap? = null
        var rendered: Bitmap? = null

        fun renderInto(widthPt: Int, heightPt: Int, draw: (Bitmap) -> Unit): Bitmap? {
            val pageScale = PdfPageBudget.scaleFor(widthPt, heightPt, scale)
            val width = (widthPt * pageScale).toInt()
            val height = (heightPt * pageScale).toInt()

            if (!PdfPageBudget.accepts(width, height)) {
                Log.w(TAG, "Page $pageIndex renders at ${width}x$height, outside the bitmap budget")
                markFailed(pageIndex)
                return null
            }

            if (pageScale != scale) {
                Log.d(TAG, "Page $pageIndex renders at the reduced scale $pageScale (${width}x$height)")
            }
            Log.d(TAG, "Rendering page $pageIndex at scale $pageScale (${width}x$height)")
            val fresh = createBitmap(width, height, Bitmap.Config.ARGB_8888)
            owned = fresh
            rendered = fresh
            fresh.eraseColor(BITMAP_WHITE)
            draw(fresh)
            synchronized(cacheLock) { pageScales[pageIndex] = pageScale }
            return fresh
        }

        try {
            val fresh = reader.readPage(pageIndex, ::renderInto)
            if (fresh != null) {
                var shouldPublish = false
                synchronized(cacheLock) {
                    if (isClosed) {
                        fresh.recycle()
                        owned = null
                        rendered = null
                        clearInFlightLocked(pageIndex, token)
                    } else {
                        cache.put(pageIndex, fresh)
                        owned = null
                        shouldPublish = pageIndex in retainedCounts
                        if (!shouldPublish) {
                            clearInFlightLocked(pageIndex, token)
                        }
                    }
                }
                if (shouldPublish) {
                    publishOrDrop(pageIndex, token, fresh)
                }
            } else {
                synchronized(cacheLock) { clearInFlightLocked(pageIndex, token) }
            }
        } catch (e: CancellationException) {
            owned?.recycle()
            throw e
        } catch (expected: Error) {
            owned?.recycle()
            throw expected
        } catch (expected: Exception) {
            owned?.recycle()
            rendered = null
            Log.e(TAG, "Error rendering page $pageIndex", expected)
            markFailed(pageIndex)
            synchronized(cacheLock) { clearInFlightLocked(pageIndex, token) }
        }
        return if (isClosed) null else rendered
    }

    private suspend fun publishOrDrop(pageIndex: Int, token: Long, fresh: Bitmap) {
        if (!renderScope.isActive || isClosed) {
            synchronized(cacheLock) { clearInFlightLocked(pageIndex, token) }
            return
        }
        try {
            withContext(Dispatchers.Main) {
                val keep = synchronized(cacheLock) {
                    clearInFlightLocked(pageIndex, token)
                    !isClosed && pageIndex in retainedCounts
                }
                if (keep) {
                    _pageBitmaps[pageIndex] = fresh
                }
            }
        } catch (cancelled: CancellationException) {
            synchronized(cacheLock) { clearInFlightLocked(pageIndex, token) }
            throw cancelled
        }
    }

    private fun markFailed(pageIndex: Int) {
        synchronized(cacheLock) {
            if (isClosed) return
            failedPageSet.add(pageIndex)
        }
        renderScope.launch(Dispatchers.Main.immediate) {
            if (!isClosed) {
                failedPages[pageIndex] = Unit
            }
        }
    }

    fun isFailed(page: Int): Boolean = page in failedPages

    fun scaleOf(pageIndex: Int): Float = synchronized(cacheLock) { pageScales[pageIndex] } ?: renderScale

    private companion object {
        const val TAG = "PdfRendererCore"
        const val BITMAP_WHITE = -1
    }

    fun close() {
        if (!closed.compareAndSet(false, true)) return
        Log.d(TAG, "Closing PdfRendererCore and clearing cache")

        val reader = pageReader
        val pfd = parcelFileDescriptor
        pageReader = null
        cachedPageCount = 0

        renderScope.cancel()

        synchronized(cacheLock) {
            retainedCounts.clear()
            inFlight.clear()
            failedPageSet.clear()
            pageScales.clear()
            cache.evictAll()
        }

        CoroutineScope(Dispatchers.Main.immediate).launch {
            _pageBitmaps.clear()
            failedPages.clear()
        }

        CoroutineScope(Dispatchers.IO).launch {
            try {
                renderMutex.withLock {
                    if (reader != null) {
                        reader.close()
                    } else {
                        pfd.close()
                    }
                    Log.d(TAG, "PdfRenderer and PFD closed successfully")
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (expected: Throwable) {
                Log.e(TAG, "Error closing PdfRenderer", expected)
            }
        }
    }
}
