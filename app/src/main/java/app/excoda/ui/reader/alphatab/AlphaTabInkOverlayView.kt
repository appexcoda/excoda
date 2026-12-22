@file:OptIn(kotlin.contracts.ExperimentalContracts::class, ExperimentalUnsignedTypes::class)

package app.excoda.ui.reader.alphatab

import alphaTab.rendering.utils.BoundsLookup
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.HorizontalScrollView
import android.widget.ScrollView
import androidx.core.graphics.withTranslation
import app.excoda.data.ink.AlphaTabInkStroke
import kotlin.math.abs

internal interface AlphaTabInkScrollSource {
    val offsetX: Int
    val offsetY: Int
}

internal class AlphaTabInkViewScrollSource(
    private val horizontal: HorizontalScrollView,
    private val vertical: ScrollView,
) : AlphaTabInkScrollSource {
    override val offsetX: Int get() = horizontal.scrollX
    override val offsetY: Int get() = vertical.scrollY
}

internal fun alphaTabInkScrollSourceOf(root: ViewGroup): AlphaTabInkScrollSource? {
    var horizontal: HorizontalScrollView? = null
    var vertical: ScrollView? = null
    fun collect(group: ViewGroup) {
        for (i in 0 until group.childCount) {
            val child = group.getChildAt(i)
            if (horizontal == null && child is HorizontalScrollView) horizontal = child
            if (vertical == null && child is ScrollView) vertical = child
            if (horizontal == null || vertical == null) {
                (child as? ViewGroup)?.let { collect(it) }
            }
        }
    }
    collect(root)
    val foundHorizontal = horizontal
    val foundVertical = vertical
    return if (foundHorizontal != null && foundVertical != null) {
        AlphaTabInkViewScrollSource(foundHorizontal, foundVertical)
    } else {
        null
    }
}

internal class Reprojected(val points: FloatArray, val breaks: BooleanArray)

@SuppressLint("ClickableViewAccessibility")
@OptIn(kotlin.contracts.ExperimentalContracts::class, ExperimentalUnsignedTypes::class)
internal class AlphaTabInkOverlayView(context: Context) : View(context) {

    interface Host {
        fun commitStroke(
            anchorStaffIndex: Int,
            anchorStaffId: String,
            pointBars: List<Int>,
            pointBeats: List<Int>,
            points: List<Float>,
            widthUnits: Float,
            colorArgb: Int,
            alpha: Float,
        )

        fun onSelectionChanged(id: String?, anchorX: Float, anchorY: Float)

        fun deleteStrokes(ids: List<String>)
    }

    var host: Host? = null

    var onScrollChanged: (() -> Unit)? = null

    var isAnnotationMode: Boolean = false
        set(value) {
            field = value
            abandonStroke()
            invalidate()
        }

    var isSelectMode: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    var showAnnotations: Boolean = true
        set(value) {
            field = value
            invalidate()
        }

    var inkVisible: Boolean = true
        set(value) {
            field = value
            invalidate()
        }

    var strokeColorArgb: Int = DEFAULT_HIGHLIGHTER_COLOR
    var strokeWidthUnits: Float = DEFAULT_HIGHLIGHTER_WIDTH
    var strokeAlpha: Float = DEFAULT_HIGHLIGHTER_ALPHA

    var selectedStrokeId: String? = null
        set(value) {
            field = value
            if (value == null) selectionPoint = null
            invalidate()
        }

    private var selectionPoint: CapturedPoint? = null

    private var scrollSource: AlphaTabInkScrollSource? = null
    private var scrollObserver: ViewTreeObserver.OnScrollChangedListener? = null

    private var capture: AlphaTabInkCapture = AlphaTabInkCapture(null, 1f)
    private var displayScale: Float = 1f
    private var highDpi: Float = 1f

    private var strokes: List<AlphaTabInkStroke> = emptyList()
    private var reprojectedCache: Array<Reprojected?> = emptyArray()
    private val handoffStrokes = mutableListOf<AlphaTabInkStroke>()

    private val currentPoints = mutableListOf<Float>()
    private val currentPointBars = mutableListOf<Int>()
    private val currentPointBeats = mutableListOf<Int>()
    private var capturedStaffIndex: Int = 0
    private var capturedStaffId: String = ""
    private var hasMoved = false
    private var lastTouchX = 0f
    private var lastTouchY = 0f
    private var gestureAbandoned = false

    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = Color.CYAN
        alpha = HALO_ALPHA
    }
    private val tmpPath = Path()

    private var drawnStrokes = 0

    fun setGeometry(lookup: BoundsLookup?, highDpi: Float, displayScale: Float) {
        this.highDpi = highDpi
        this.displayScale = displayScale
        this.capture = AlphaTabInkCapture(lookup, displayScale)
        clearReprojection()
        invalidate()
    }

    fun setStrokes(strokes: List<AlphaTabInkStroke>) {
        this.strokes = strokes
        handoffStrokes.clear()
        clearReprojection()
        invalidate()
    }

    fun clearVisibleAnnotations() {
        val view = viewport() ?: return
        val toDelete = strokes
            .mapIndexedNotNull { index, stroke ->
                val points = reprojectedOf(stroke, index)?.points ?: return@mapIndexedNotNull null
                if (strokeOverlapsViewport(points, strokePadding(stroke), view)) stroke.id else null
            }
        if (toDelete.isNotEmpty()) {
            host?.deleteStrokes(toDelete)
        }
    }

    fun scrollOffsets(): Pair<Int, Int> {
        val source = scrollSource ?: return 0 to 0
        return source.offsetX to source.offsetY
    }

    fun selectedStrokeAnchor(): Pair<Float, Float>? {
        val captured = selectionPoint?.let { point ->
            val out = FloatArray(2)
            val ok = capture.reprojectToScore(
                listOf(point.masterBarIndex),
                listOf(point.beatId),
                listOf(point.xOffsetFromBeat, point.yMusical),
                point.staffIndex,
                point.staffId,
                out,
            )
            if (ok) (out[0] * highDpi) to (out[1] * highDpi) else null
        }
        if (captured != null) return captured
        return selectedStrokeId?.let { id -> strokes.indexOfFirst { it.id == id } }
            ?.takeIf { it >= 0 }
            ?.let { index -> reprojectedOf(strokes[index], index) }
            ?.let { it.points[0] to it.points[1] }
    }

    internal fun inFlightPointCount(): Int = currentPoints.size / 2

    internal fun drawnStrokeCount(): Int = drawnStrokes

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        drawOverlay(canvas)
    }

    internal fun drawOverlay(canvas: Canvas) {
        drawnStrokes = 0
        if (!inkVisible || (!showAnnotations && !isAnnotationMode)) return
        val (scrollX, scrollY) = scrollOffsets()
        canvas.withTranslation(-scrollX.toFloat(), -scrollY.toFloat()) {
            if (showAnnotations) {
                strokes.forEachIndexed { index, stroke ->
                    if (stroke.id != selectedStrokeId) drawStroke(canvas, stroke, index, selected = false)
                }
                strokes.forEachIndexed { index, stroke ->
                    if (stroke.id == selectedStrokeId) drawStroke(canvas, stroke, index, selected = true)
                }
                handoffStrokes.forEach { stroke ->
                    drawProjectedStroke(
                        canvas,
                        stroke.pointBars,
                        stroke.pointBeats,
                        stroke.points,
                        stroke.anchorStaffIndex,
                        stroke.anchorStaffId,
                        stroke.width,
                        stroke.colorArgb,
                        stroke.alpha,
                    )
                }
            }
            if (isAnnotationMode && !isSelectMode && currentPoints.isNotEmpty()) {
                drawLive(canvas)
            }
        }
    }

    private fun drawStroke(canvas: Canvas, stroke: AlphaTabInkStroke, index: Int, selected: Boolean) {
        val reprojected = reprojectedOf(stroke, index) ?: return
        val widthPx = stroke.width * displayScale * highDpi
        if (selected) {
            haloPaint.strokeWidth = widthPx + HALO_WIDTH_DP * highDpi
            paintStroke(canvas, reprojected, stroke.colorArgb, stroke.alpha, haloPaint, haloWidth = widthPx)
        }
        strokePaint.color = stroke.colorArgb
        strokePaint.alpha = (stroke.alpha * ALPHA_SCALE).toInt().coerceIn(0, ALPHA_SCALE)
        strokePaint.strokeWidth = widthPx
        paintStroke(canvas, reprojected, stroke.colorArgb, stroke.alpha, strokePaint, haloWidth = 0f)
        drawnStrokes += 1
    }

    private fun paintStroke(
        canvas: Canvas,
        reprojected: Reprojected,
        colorArgb: Int,
        alpha: Float,
        paint: Paint,
        haloWidth: Float,
    ) {
        val points = reprojected.points
        if (!isDrawableCurve(points.size)) {
            dotPaint.color = colorArgb
            dotPaint.alpha = (alpha * ALPHA_SCALE).toInt().coerceIn(0, ALPHA_SCALE)
            canvas.drawCircle(points[0], points[1], paint.strokeWidth / 2f + haloWidth, dotPaint)
            return
        }
        buildSmoothPath(tmpPath, points, reprojected.breaks, points.size)
        canvas.drawPath(tmpPath, paint)
    }

    private fun drawLive(canvas: Canvas) {
        drawProjectedStroke(
            canvas,
            currentPointBars,
            currentPointBeats,
            currentPoints,
            capturedStaffIndex,
            capturedStaffId,
            strokeWidthUnits,
            strokeColorArgb,
            strokeAlpha,
        )
    }

    private fun drawProjectedStroke(
        canvas: Canvas,
        pointBars: List<Int>,
        pointBeats: List<Int>,
        points: List<Float>,
        staffIndex: Int,
        staffId: String,
        widthUnits: Float,
        colorArgb: Int,
        alpha: Float,
    ) {
        val n = points.size
        if (n < 2) return
        val rendered = FloatArray(n)
        val tops = FloatArray(n / 2)
        val ok = capture.reprojectToScore(pointBars, pointBeats, points, staffIndex, staffId, rendered, tops)
        if (!ok) {
            return
        }
        val breaks = inkPathBreaks(rendered, tops)
        strokePaint.color = colorArgb
        strokePaint.alpha = (alpha * ALPHA_SCALE).toInt().coerceIn(0, ALPHA_SCALE)
        strokePaint.strokeWidth = widthUnits * displayScale * highDpi
        paintStroke(canvas, Reprojected(toDevice(rendered), breaks), colorArgb, alpha, strokePaint, haloWidth = 0f)
        drawnStrokes += 1
    }

    private fun reprojectedOf(stroke: AlphaTabInkStroke, index: Int): Reprojected? =
        reprojectedCache.getOrNull(index) ?: computeReprojected(stroke, index)

    private fun computeReprojected(stroke: AlphaTabInkStroke, index: Int): Reprojected? {
        val n = stroke.points.size
        val rendered = FloatArray(n)
        val tops = FloatArray(n / 2)
        val projected = capture.reprojectToScore(
            stroke.pointBars,
            stroke.pointBeats,
            stroke.points,
            stroke.anchorStaffIndex,
            stroke.anchorStaffId,
            rendered,
            tops,
        )
        if (!projected) return null
        val breaks = inkPathBreaks(rendered, tops)
        val computed = Reprojected(toDevice(rendered), breaks)
        if (reprojectedCache.size != strokes.size) {
            reprojectedCache = arrayOfNulls(strokes.size)
        }
        reprojectedCache[index] = computed
        return computed
    }

    private fun toDevice(rendered: FloatArray): FloatArray {
        val device = FloatArray(rendered.size)
        var i = 0
        while (i < rendered.size) {
            device[i] = rendered[i] * highDpi
            device[i + 1] = rendered[i + 1] * highDpi
            i += 2
        }
        return device
    }

    private fun clearReprojection() {
        reprojectedCache = arrayOfNulls(strokes.size)
    }

    private fun strokePadding(stroke: AlphaTabInkStroke): Float = stroke.width * displayScale * highDpi / 2f

    private fun viewport(): AlphaTabInkViewport? {
        if (width <= 0 || height <= 0) return null
        val (scrollX, scrollY) = scrollOffsets()
        return AlphaTabInkViewport(
            left = scrollX.toFloat(),
            top = scrollY.toFloat(),
            right = scrollX + width.toFloat(),
            bottom = scrollY + height.toFloat(),
        )
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        (parent as? ViewGroup)?.let { root ->
            scrollSource = alphaTabInkScrollSourceOf(root)
        }
        scrollObserver = ViewTreeObserver.OnScrollChangedListener {
            onScrollChanged?.invoke()
            invalidate()
        }
        viewTreeObserver.addOnScrollChangedListener(scrollObserver)
    }

    override fun onDetachedFromWindow() {
        scrollObserver?.let { viewTreeObserver.removeOnScrollChangedListener(it) }
        scrollObserver = null
        super.onDetachedFromWindow()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!isAnnotationMode) return false
        val (scrollX, scrollY) = scrollOffsets()
        handleInkAction(event, scrollX, scrollY)
        return true
    }

    private fun handleInkAction(event: MotionEvent, scrollX: Int, scrollY: Int) {
        val contentX = event.x + scrollX
        val contentY = event.y + scrollY
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> beginTouch(contentX, contentY)
            MotionEvent.ACTION_MOVE -> followTouch(event, scrollX, scrollY, contentX, contentY)
            MotionEvent.ACTION_POINTER_DOWN -> if (!isSelectMode) abandonStroke()
            MotionEvent.ACTION_UP -> if (!isSelectMode) endStroke()
            MotionEvent.ACTION_CANCEL -> if (!isSelectMode) abandonStroke()
            else -> {}
        }
    }

    private fun beginTouch(contentX: Float, contentY: Float) {
        gestureAbandoned = false
        if (isSelectMode) {
            handleSelectTap(contentX, contentY)
        } else {
            startStroke(contentX, contentY)
        }
    }

    private fun followTouch(event: MotionEvent, scrollX: Int, scrollY: Int, contentX: Float, contentY: Float) {
        if (gestureAbandoned || isSelectMode) return
        for (i in 0 until event.historySize) {
            continueStroke(event.getHistoricalX(i) + scrollX, event.getHistoricalY(i) + scrollY)
        }
        continueStroke(contentX, contentY)
    }

    private fun startStroke(contentX: Float, contentY: Float) {
        currentPoints.clear()
        currentPointBars.clear()
        currentPointBeats.clear()
        hasMoved = false
        val captured = capture.capturePoint(contentX / highDpi, contentY / highDpi)
        if (captured == null) {
            abandonStroke()
            return
        }
        capturedStaffIndex = captured.staffIndex
        capturedStaffId = captured.staffId
        currentPoints.add(captured.xOffsetFromBeat)
        currentPoints.add(captured.yMusical)
        currentPointBars.add(captured.masterBarIndex)
        currentPointBeats.add(captured.beatId)
        lastTouchX = contentX
        lastTouchY = contentY
        invalidate()
    }

    private fun continueStroke(contentX: Float, contentY: Float) {
        if (currentPoints.isEmpty()) return
        val moved = !hasMoved ||
            abs(contentX - lastTouchX) > MOVEMENT_THRESHOLD_PX ||
            abs(contentY - lastTouchY) > MOVEMENT_THRESHOLD_PX
        if (!moved) return
        val normalized = capture.normalizePoint(
            contentX / highDpi,
            contentY / highDpi,
            capturedStaffIndex,
            capturedStaffId,
        )
        if (normalized != null) {
            currentPoints.add(normalized.xOffsetFromBeat)
            currentPoints.add(normalized.yMusical)
            currentPointBars.add(normalized.masterBarIndex)
            currentPointBeats.add(normalized.beatId)
        } else {
            val lastBeat = currentPointBeats.last()
            val lastBar = currentPointBars.last()
            val lastY = currentPoints[currentPoints.size - 1]
            val bb = capture.findBeatBoundsById(lastBeat, capturedStaffId)
            if (bb != null) {
                val beatX = bb.realBounds.x.toFloat()
                val musicX = contentX / highDpi
                val xOffset = if (displayScale > 0f) (musicX - beatX) / displayScale else 0f
                currentPoints.add(xOffset)
                currentPoints.add(lastY)
                currentPointBars.add(lastBar)
                currentPointBeats.add(lastBeat)
            }
        }
        lastTouchX = contentX
        lastTouchY = contentY
        hasMoved = true
        invalidate()
    }

    private fun endStroke() {
        if (gestureAbandoned || currentPoints.isEmpty()) {
            abandonStroke()
            return
        }
        val staffIndex = capturedStaffIndex
        val staffId = capturedStaffId
        val bars = currentPointBars.toList()
        val beats = currentPointBeats.toList()
        val points = currentPoints.toList()
        abandonStroke()
        handoffStrokes += AlphaTabInkStroke(
            id = "",
            anchorStaffIndex = staffIndex,
            anchorStaffId = staffId,
            pointBars = bars,
            pointBeats = beats,
            points = points,
            width = strokeWidthUnits,
            colorArgb = strokeColorArgb,
            alpha = strokeAlpha,
            createdAt = 0L,
        )
        host?.commitStroke(
            anchorStaffIndex = staffIndex,
            anchorStaffId = staffId,
            pointBars = bars,
            pointBeats = beats,
            points = points,
            widthUnits = strokeWidthUnits,
            colorArgb = strokeColorArgb,
            alpha = strokeAlpha,
        )
    }

    private fun abandonStroke() {
        currentPoints.clear()
        currentPointBars.clear()
        currentPointBeats.clear()
        hasMoved = false
        gestureAbandoned = true
        invalidate()
    }

    private fun handleSelectTap(contentX: Float, contentY: Float) {
        var bestId: String? = null
        var bestAnchorX = 0f
        var bestAnchorY = 0f
        var bestDistance = Float.MAX_VALUE
        strokes.forEachIndexed { index, stroke ->
            val reprojected = reprojectedOf(stroke, index) ?: return@forEachIndexed
            val distance = minDistanceToStroke(
                contentX,
                contentY,
                reprojected.points,
                reprojected.breaks,
                reprojected.points.size,
            )
            val threshold = strokePadding(stroke) + SELECT_SLOP_PX
            if (distance < threshold && distance < bestDistance) {
                bestDistance = distance
                bestId = stroke.id
                bestAnchorX = contentX
                bestAnchorY = contentY
            }
        }
        selectedStrokeId = bestId
        selectionPoint = if (bestId != null) {
            capture.capturePoint(contentX / highDpi, contentY / highDpi)
        } else {
            null
        }
        host?.onSelectionChanged(bestId, bestAnchorX, bestAnchorY)
    }

    private companion object {
        private const val HALO_WIDTH_DP = 8f
        private const val HALO_ALPHA = 128
        private const val ALPHA_SCALE = 255
        private const val MOVEMENT_THRESHOLD_PX = 2f
        private const val SELECT_SLOP_PX = 12f
        const val DEFAULT_HIGHLIGHTER_WIDTH = 13f
        const val DEFAULT_HIGHLIGHTER_COLOR = 0xFFF8E16C.toInt()
        const val DEFAULT_HIGHLIGHTER_ALPHA = 0.4f
    }
}
