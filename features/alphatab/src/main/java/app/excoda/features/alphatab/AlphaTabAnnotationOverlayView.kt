package app.excoda.features.alphatab

import alphaTab.rendering.utils.BoundsLookup
import alphaTab.rendering.utils.MasterBarBounds
import alphaTab.rendering.utils.StaffSystemBounds
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.view.MotionEvent
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.ScrollView
import androidx.core.graphics.withTranslation
import app.excoda.core.logging.LxLog
import kotlin.math.abs
import kotlin.math.sqrt

@SuppressLint("ClickableViewAccessibility")
@OptIn(kotlin.contracts.ExperimentalContracts::class, ExperimentalUnsignedTypes::class)
class AlphaTabAnnotationOverlayView(
    context: Context
) : View(context) {

    interface Host {
        fun commitStroke(
            anchorStaffIndex: Int,
            anchorStaffId: String,
            pointBars: List<Int>,
            pointBeats: List<Int>,
            points: List<Float>,
            widthScaledPx: Float,
            colorArgb: Int,
            alpha: Float
        )
        fun onSelectionChanged(id: String?, handleScreenPxX: Float, handleScreenPxY: Float)
        fun deleteStrokes(ids: List<String>)
    }

    var host: Host? = null

    var isAnnotationMode: Boolean = false
        set(value) {
            field = value
            if (!value) {
                currentPoints.clear()
                currentPointBars.clear()
                currentPointBeats.clear()
                hasMoved = false
            }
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

    var strokeColorArgb: Int = 0xFFF8E16C.toInt()
    var strokeWidthScaledPx: Float = DEFAULT_HIGHLIGHTER_WIDTH
    var strokeAlpha: Float = 0.4f

    var selectedStrokeId: String? = null
        set(value) {
            field = value
            invalidate()
        }

    private var boundsLookup: BoundsLookup? = null
    private var density: Float = 1f
    private var displayScale: Float = 1f
    private var vScroll: ScrollView? = null
    private var hScroll: HorizontalScrollView? = null

    private var strokes: List<AlphaTabAnnotationEntity> = emptyList()

    private val currentPoints = mutableListOf<Float>()
    private val currentPointBars = mutableListOf<Int>()
    private val currentPointBeats = mutableListOf<Int>()
    private var hasMoved = false
    private var capturedStaffIndex: Int = 0
    private var capturedStaffId: String = ""
    private var lastTouchX: Float = 0f
    private var lastTouchY: Float = 0f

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
        alpha = 128
    }
    private val tmpPath = Path()
    private var absPxBuffer = FloatArray(0)
    private var absTopBuffer = FloatArray(0)

    fun getScoreScrollX(): Int = hScroll?.scrollX ?: 0
    fun getScoreScrollY(): Int = vScroll?.scrollY ?: 0

    private fun absPxBuffer(size: Int): FloatArray {
        if (absPxBuffer.size < size) {
            absPxBuffer = FloatArray(size)
        }
        return absPxBuffer
    }

    private fun absTopBuffer(size: Int): FloatArray {
        if (absTopBuffer.size < size) {
            absTopBuffer = FloatArray(size)
        }
        return absTopBuffer
    }

    private var scrollObserver: android.view.ViewTreeObserver.OnScrollChangedListener? = null

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        val host = parent as? android.view.ViewGroup
        if (host != null) {
            findScrollViewsIn(host)
        }
        scrollObserver = android.view.ViewTreeObserver.OnScrollChangedListener { invalidate() }
        viewTreeObserver.addOnScrollChangedListener(scrollObserver)
        LxLog.d(TAG, "onAttachedToWindow: vScroll=${vScroll != null}, hScroll=${hScroll != null}")
    }

    private fun findScrollViewsIn(root: android.view.ViewGroup) {
        for (i in 0 until root.childCount) {
            val child = root.getChildAt(i)
            if (child === this) continue
            if (hScroll == null && child is HorizontalScrollView) hScroll = child
            if (vScroll == null && child is ScrollView) vScroll = child
            if (vScroll == null || hScroll == null) {
                (child as? android.view.ViewGroup)?.let { findScrollViewsIn(it) }
            }
        }
    }

    override fun onDetachedFromWindow() {
        scrollObserver?.let { viewTreeObserver.removeOnScrollChangedListener(it) }
        scrollObserver = null
        vScroll = null
        hScroll = null
        super.onDetachedFromWindow()
    }

    private fun scrollX(): Float = hScroll?.scrollX?.toFloat() ?: 0f
    private fun scrollY(): Float = vScroll?.scrollY?.toFloat() ?: 0f

    private fun toContentX(touchPxX: Float): Float = touchPxX + scrollX()
    private fun toContentY(touchPxY: Float): Float = touchPxY + scrollY()

    fun setGeometry(lookup: BoundsLookup?, density: Float, displayScale: Float) {
        val changed = lookup !== this.boundsLookup || density != this.density || displayScale != this.displayScale
        this.boundsLookup = lookup
        this.density = density
        this.displayScale = displayScale
        if (changed) {
            LxLog.d(TAG, "setGeometry: lookup=${lookup != null}, density=$density, displayScale=$displayScale, systems=${lookup?.staffSystems?.length ?: 0}")
            invalidate()
        }
    }

    fun setStrokes(strokes: List<AlphaTabAnnotationEntity>) {
        this.strokes = strokes
        invalidate()
    }

    fun deleteVisibleAnnotations() {
        if (boundsLookup == null) {
            LxLog.w(TAG, "deleteVisibleAnnotations: boundsLookup null")
            return
        }
        val sx = scrollX()
        val sy = scrollY()
        val ex = sx + width
        val ey = sy + height
        if (width <= 0 || height <= 0) return
        val d = density
        val toDelete = mutableListOf<String>()
        for (entity in strokes) {
            val n = entity.pointBars.size * 2
            val out = absPxBuffer(n)
            if (!reprojectToScore(entity.pointBars, entity.pointBeats, entity.points, entity.anchorStaffIndex, entity.anchorStaffId, out)) continue
            val px = out[0] * d
            val py = out[1] * d
            if (px in sx..ex && py in sy..ey) {
                toDelete.add(entity.id)
            }
        }
        if (toDelete.isNotEmpty()) {
            LxLog.d(TAG, "deleteVisibleAnnotations: removing ${toDelete.size} visible strokes (viewport=[$sx,$sy]-[$ex,$ey])")
            host?.deleteStrokes(toDelete)
        } else {
            LxLog.d(TAG, "deleteVisibleAnnotations: no visible strokes to remove")
        }
        selectedStrokeId = null
        host?.onSelectionChanged(null, 0f, 0f)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (!showAnnotations && !isAnnotationMode) return
        val lookup = boundsLookup
        val d = density

        canvas.withTranslation(x = -scrollX(), y = -scrollY()) {
            if (lookup != null) {
                for (entity in strokes) {
                    if (entity.id == selectedStrokeId) continue
                    drawStroke(canvas, entity, d, selected = false)
                }
                strokes.firstOrNull { it.id == selectedStrokeId }?.let { sel ->
                    drawStroke(canvas, sel, d, selected = true)
                }
            }

            if (isAnnotationMode && !isSelectMode && currentPoints.isNotEmpty()) {
                val n = currentPoints.size
                val numPoints = n / 2
                val absPx = absPxBuffer(n)
                val tops = absTopBuffer(numPoints)
                if (reprojectToScore(currentPointBars, currentPointBeats, currentPoints, capturedStaffIndex, capturedStaffId, absPx, tops)) {
                    var i = 0
                    while (i < n) {
                        absPx[i] *= d
                        absPx[i + 1] *= d
                        i += 2
                    }
                    strokePaint.color = strokeColorArgb
                    strokePaint.alpha = (strokeAlpha * 255).toInt().coerceIn(0, 255)
                    strokePaint.strokeWidth = strokeWidthScaledPx
                    if (n < 4) {
                        dotPaint.color = strokeColorArgb
                        dotPaint.alpha = (strokeAlpha * 255).toInt().coerceIn(0, 255)
                        canvas.drawCircle(absPx[0], absPx[1], strokeWidthScaledPx / 2f, dotPaint)
                    } else {
                        AlphaTabAnnotationGeometry.buildSmoothPath(tmpPath, absPx, tops, n)
                        canvas.drawPath(tmpPath, strokePaint)
                    }
                }
            }
        }
    }

    private fun drawStroke(
        canvas: Canvas,
        entity: AlphaTabAnnotationEntity,
        d: Float,
        selected: Boolean
    ) {
        val n = entity.points.size
        val numPoints = n / 2
        val absPx = absPxBuffer(n)
        val tops = absTopBuffer(numPoints)
        if (!reprojectToScore(entity.pointBars, entity.pointBeats, entity.points, entity.anchorStaffIndex, entity.anchorStaffId, absPx, tops)) return
        var i = 0
        while (i < n) {
            absPx[i] *= d
            absPx[i + 1] *= d
            i += 2
        }

        val widthPx = entity.widthScaledPx
        if (selected) {
            haloPaint.strokeWidth = widthPx + 8f
            if (n < 4) {
                canvas.drawCircle(absPx[0], absPx[1], (widthPx / 2f) + 8f, haloPaint)
            } else {
                AlphaTabAnnotationGeometry.buildSmoothPath(tmpPath, absPx, tops, n)
                canvas.drawPath(tmpPath, haloPaint)
            }
        }

        strokePaint.color = entity.colorArgb
        strokePaint.alpha = (entity.alpha * 255).toInt().coerceIn(0, 255)
        strokePaint.strokeWidth = widthPx
        if (n < 4) {
            dotPaint.color = entity.colorArgb
            dotPaint.alpha = (entity.alpha * 255).toInt().coerceIn(0, 255)
            canvas.drawCircle(absPx[0], absPx[1], widthPx / 2f, dotPaint)
        } else {
            AlphaTabAnnotationGeometry.buildSmoothPath(tmpPath, absPx, tops, n)
            canvas.drawPath(tmpPath, strokePaint)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!isAnnotationMode) return false
        val contentX = toContentX(event.x)
        val contentY = toContentY(event.y)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (isSelectMode) {
                    handleSelectTap(contentX, contentY)
                } else {
                    startStroke(contentX, contentY)
                }
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (!isSelectMode) {
                    val hist = event.historySize
                    for (i in 0 until hist) {
                        continueStroke(toContentX(event.getHistoricalX(i)),
                                       toContentY(event.getHistoricalY(i)))
                    }
                    continueStroke(contentX, contentY)
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (!isSelectMode) {
                    endStroke()
                }
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                if (!isSelectMode) {
                    currentPoints.clear()
                    currentPointBars.clear()
                    currentPointBeats.clear()
                    hasMoved = false
                    invalidate()
                }
                return true
            }
        }
        return false
    }

    private fun startStroke(touchPxX: Float, touchPxY: Float) {
        val lookup = boundsLookup
        val d = density
        val s = displayScale
        if (lookup == null) {
            LxLog.w(TAG, "startStroke: boundsLookup is null, ignoring")
            return
        }
        if (s <= 0f) {
            LxLog.w(TAG, "startStroke: displayScale=$s invalid, ignoring")
            return
        }
        val scoreX = touchPxX / d
        val scoreY = touchPxY / d
        val cp = capturePoint(lookup, scoreX, scoreY, s)
        if (cp == null) {
            LxLog.w(TAG, "startStroke: no stave/bar at scoreX=$scoreX scoreY=$scoreY")
            return
        }
        capturedStaffIndex = cp.staffIndex
        capturedStaffId = cp.staffId
        currentPoints.clear()
        currentPoints.add(cp.xOffsetFromBeat)
        currentPoints.add(cp.yMusical)
        currentPointBars.clear()
        currentPointBars.add(cp.barIndex)
        currentPointBeats.clear()
        currentPointBeats.add(cp.beatId)
        lastTouchX = touchPxX
        lastTouchY = touchPxY
        hasMoved = false
        LxLog.d(TAG, "startStroke: firstBar=${cp.barIndex}, beat=${cp.beatId}, staff=${capturedStaffId}/${capturedStaffIndex}, " +
            "xOffsetFromBeat=${cp.xOffsetFromBeat}, yMusical=${cp.yMusical}, displayScale=$s, density=$d")
        invalidate()
    }

    private fun continueStroke(touchPxX: Float, touchPxY: Float) {
        if (currentPoints.isEmpty()) return
        if (!hasMoved || abs(touchPxX - lastTouchX) > 2f || abs(touchPxY - lastTouchY) > 2f) {
            val d = density
            val s = displayScale
            if (s <= 0f) return
            val scoreX = touchPxX / d
            val scoreY = touchPxY / d
            val pp = normalizePoint(scoreX, scoreY, capturedStaffIndex, capturedStaffId)
            if (pp != null) {
                currentPoints.add(pp.xOffsetFromBeat)
                currentPoints.add(pp.yMusical)
                currentPointBars.add(pp.barIndex)
                currentPointBeats.add(pp.beatId)
            } else {
                val lastBeat = currentPointBeats.last()
                val lastBar = currentPointBars.last()
                val lastY = currentPoints[currentPoints.size - 1]
                val lookup = boundsLookup ?: return
                val bb = lookup.findBeatBoundsById(lastBeat.toDouble(), capturedStaffId)
                if (bb != null) {
                    val beatX = bb.realBounds.x.toFloat()
                    val xOffset = if (s > 0f) (scoreX - beatX) / s else 0f
                    currentPoints.add(xOffset)
                    currentPoints.add(lastY)
                    currentPointBars.add(lastBar)
                    currentPointBeats.add(lastBeat)
                }
            }
            lastTouchX = touchPxX
            lastTouchY = touchPxY
            hasMoved = true
            invalidate()
        }
    }

    private fun endStroke() {
        if (currentPoints.isEmpty()) {
            currentPointBars.clear()
            currentPointBeats.clear()
            return
        }
        val staffIndex = capturedStaffIndex
        val staffId = capturedStaffId
        val pointBars = currentPointBars.toList()
        val pointBeats = currentPointBeats.toList()
        val points = currentPoints.toList()
        currentPoints.clear()
        currentPointBars.clear()
        currentPointBeats.clear()
        if (points.isEmpty()) return
        LxLog.d(TAG, "endStroke: points=${points.size / 2}, hasMoved=$hasMoved, " +
            "bars=${pointBars.toSet().size} distinct, beats=${pointBeats.toSet().size} distinct, " +
            "staff=$staffId/$staffIndex, barList=$pointBars, beatList=$pointBeats")
        host?.commitStroke(
            anchorStaffIndex = staffIndex,
            anchorStaffId = staffId,
            pointBars = pointBars,
            pointBeats = pointBeats,
            points = points,
            widthScaledPx = strokeWidthScaledPx,
            colorArgb = strokeColorArgb,
            alpha = strokeAlpha
        )
        hasMoved = false
    }

    private fun handleSelectTap(touchPxX: Float, touchPxY: Float) {
        if (boundsLookup == null) {
            checkHandleHit(touchPxX, touchPxY)
            return
        }
        val d = density
        val scoreX = touchPxX / d
        val scoreY = touchPxY / d

        if (checkHandleHit(touchPxX, touchPxY)) return

        var bestId: String? = null
        var bestHandleX = 0f
        var bestHandleY = 0f
        var minDist = Float.MAX_VALUE
        for (entity in strokes) {
            val n = entity.points.size
            val numPoints = n / 2
            val absScore = absPxBuffer(n)
            val tops = absTopBuffer(numPoints)
            if (!reprojectToScore(entity.pointBars, entity.pointBeats, entity.points, entity.anchorStaffIndex, entity.anchorStaffId, absScore, tops)) continue
            val dist = AlphaTabAnnotationGeometry.minDistanceToStroke(scoreX, scoreY, absScore, tops, n)
            val threshold = (entity.widthScaledPx / 2f + 12f) / d
            if (dist < threshold && dist < minDist) {
                minDist = dist
                bestId = entity.id
                bestHandleX = absScore[0] * d
                bestHandleY = absScore[1] * d
            }
        }
        LxLog.d(TAG, "handleSelectTap: selected=${bestId != null}, minDist=$minDist")
        selectedStrokeId = bestId
        host?.onSelectionChanged(bestId, bestHandleX, bestHandleY)
        invalidate()
    }

    private fun checkHandleHit(touchPxX: Float, touchPxY: Float): Boolean {
        val id = selectedStrokeId ?: return false
        if (boundsLookup == null) return false
        val entity = strokes.firstOrNull { it.id == id } ?: return false
        val n = entity.pointBars.size * 2
        val out = absPxBuffer(n)
        if (!reprojectToScore(entity.pointBars, entity.pointBeats, entity.points, entity.anchorStaffIndex, entity.anchorStaffId, out)) return false
        val d = density
        val px = out[0] * d
        val py = out[1] * d
        val hitR = (HANDLE_RADIUS * d) + 16f
        val dist = sqrt((touchPxX - px) * (touchPxX - px) + (touchPxY - py) * (touchPxY - py))
        if (dist <= hitR) {
            LxLog.d(TAG, "handle hit -> delete ${entity.id}")
            host?.deleteStrokes(listOf(entity.id))
            selectedStrokeId = null
            host?.onSelectionChanged(null, 0f, 0f)
            invalidate()
            return true
        }
        return false
    }

    private fun reprojectToScore(
        pointBars: List<Int>,
        pointBeats: List<Int>,
        points: List<Float>,
        staffIndex: Int,
        staffId: String,
        out: FloatArray,
        outTops: FloatArray? = null
    ): Boolean {
        val lookup = boundsLookup ?: return false
        val s = displayScale
        val numPoints = pointBeats.size
        if (numPoints == 0 || numPoints != pointBars.size) return false
        var cachedBeat = -1
        var cachedBeatX = 0f
        var cachedBarLeft = 0f
        var cachedBarRight = 0f
        var cachedTop = 0f
        for (i in 0 until numPoints) {
            val beatId = pointBeats[i]
            val barIdx = pointBars[i]
            if (beatId != cachedBeat) {
                val bb = lookup.findBeatBoundsById(beatId.toDouble(), staffId)
                if (bb != null) {
                    val mb = bb.barBounds.masterBarBounds
                    cachedBeatX = bb.realBounds.x.toFloat()
                    cachedBarLeft = mb.realBounds.x.toFloat()
                    cachedBarRight = cachedBarLeft + mb.realBounds.w.toFloat()
                    cachedTop = staveTopFor(mb, staffIndex, staffId)
                        ?: bb.barBounds.realBounds.y.toFloat()
                } else {
                    val mb = lookup.findMasterBarByIndex(barIdx.toDouble()) ?: return false
                    cachedBeatX = mb.realBounds.x.toFloat()
                    cachedBarLeft = mb.realBounds.x.toFloat()
                    cachedBarRight = cachedBarLeft + mb.realBounds.w.toFloat()
                    cachedTop = staveTopFor(mb, staffIndex, staffId) ?: return false
                    LxLog.w(TAG, "reprojectToScore: beat $beatId not found, falling back to bar $barIdx left=${mb.realBounds.x}")
                }
                cachedBeat = beatId
            }
            val pi = i * 2
            val xOffsetFromBeat = points[pi]
            val yMusical = points[pi + 1]
            out[pi] = (cachedBeatX + xOffsetFromBeat * s).coerceIn(cachedBarLeft, cachedBarRight)
            out[pi + 1] = cachedTop + yMusical * s
            outTops?.set(i, cachedTop)
        }
        return true
    }

    private data class CapturedPoint(
        val staffIndex: Int,
        val staffId: String,
        val barIndex: Int,
        val beatId: Int,
        val xOffsetFromBeat: Float,
        val yMusical: Float
    )

    /**
     * Finds the beat within a master bar's bars that matches the given staffId/staffIndex,
     * then finds the nearest beat to scoreX. Returns the beat ID and the x-offset from
     * the beat (in unscaled score units).
     */
    private fun findBeatInMasterBar(
        mb: MasterBarBounds,
        scoreX: Float,
        staffIndex: Int,
        staffId: String,
        displayScale: Float
    ): Triple<Int, Float, Float>? {
        var matchedBar: alphaTab.rendering.utils.BarBounds? = null
        for (bar in mb.bars) {
            if (bar.staffId == staffId && staffIndexOf(bar) == staffIndex) {
                matchedBar = bar
                break
            }
        }
        val bar = matchedBar ?: run {
            if (mb.bars.length > 0.0) mb.bars[0] else null
        } ?: return null

        val beatBounds = bar.findBeatAtPos(scoreX.toDouble()) ?: return null
        val beatId = beatBounds.beat.id.toInt()
        val beatX = beatBounds.realBounds.x.toFloat()
        val xOffset = if (displayScale > 0f) (scoreX - beatX) / displayScale else 0f
        return Triple(beatId, xOffset, beatX)
    }

    private fun capturePoint(lookup: BoundsLookup, scoreX: Float, scoreY: Float, displayScale: Float): CapturedPoint? {
        var best: CapturedPoint? = null
        var bestDist = Float.MAX_VALUE
        for (sys in lookup.staffSystems) {
            val mb = findMasterBarInSystem(sys, scoreX) ?: continue
            val barWidth = mb.realBounds.w.toFloat()
            if (barWidth <= 0f) continue
            var staffIndex = 0
            var staffId = ""
            var staveTop: Float? = null
            var bestStaveDist = Float.MAX_VALUE
            for (bar in mb.bars) {
                val vTop = bar.visualBounds.y.toFloat()
                val vBottom = vTop + bar.visualBounds.h.toFloat()
                val dst = if (scoreY in vTop..vBottom) 0f else abs(scoreY - (vTop + vBottom) / 2f)
                if (dst < bestStaveDist) {
                    val idx = staffIndexOf(bar) ?: continue
                    bestStaveDist = dst
                    staffIndex = idx
                    staffId = bar.staffId
                    staveTop = bar.realBounds.y.toFloat()
                }
            }
            val top = staveTop ?: topmostStaveTop(mb) ?: continue
            val yMusical = if (displayScale > 0f) (scoreY - top) / displayScale else 0f
            val beatData = findBeatInMasterBar(mb, scoreX, staffIndex, staffId, displayScale)
            val beatId: Int
            val xOffsetFromBeat: Float
            if (beatData != null) {
                beatId = beatData.first
                xOffsetFromBeat = beatData.second
            } else {
                LxLog.w(TAG, "capturePoint: no beat found at scoreX=$scoreX in bar ${mb.index}, skipping")
                continue
            }
            val sysTop = sys.visualBounds.y.toFloat()
            val sysH = sys.visualBounds.h.toFloat()
            val contains = scoreY in sysTop..(sysTop + sysH)
            val dist = if (contains) 0f else abs(scoreY - (sysTop + sysH / 2f))
            if (dist < bestDist) {
                bestDist = dist
                best = CapturedPoint(staffIndex, staffId, mb.index.toInt(), beatId, xOffsetFromBeat, yMusical)
            }
        }
        return best
    }

    private fun normalizePoint(scoreX: Float, scoreY: Float, staffIndex: Int, staffId: String): CapturedPoint? {
        val lookup = boundsLookup ?: return null
        val s = displayScale
        var targetBar = -1
        var beatId = -1
        var xOffsetFromBeat = 0f
        var staveTop: Float? = null
        var bestFallbackSys: StaffSystemBounds? = null
        var bestFallbackDist = Float.MAX_VALUE
        for (sys in lookup.staffSystems) {
            val sysTop = sys.visualBounds.y.toFloat()
            val sysH = sys.visualBounds.h.toFloat()
            val sysBottom = sysTop + sysH
            if (scoreY in sysTop..sysBottom) {
                val mb = findMasterBarInSystem(sys, scoreX) ?: continue
                targetBar = mb.index.toInt()
                val beatData = findBeatInMasterBar(mb, scoreX, staffIndex, staffId, s)
                if (beatData != null) {
                    beatId = beatData.first
                    xOffsetFromBeat = beatData.second
                } else {
                    continue
                }
                staveTop = staveTopFor(mb, staffIndex, staffId)
                break
            }
            val sysLeft = sys.realBounds.x.toFloat()
            val sysRight = sysLeft + sys.realBounds.w.toFloat()
            if (scoreX in sysLeft..sysRight) {
                val mid = sysTop + sysH / 2f
                val dist = abs(scoreY - mid)
                if (dist < bestFallbackDist) {
                    bestFallbackDist = dist
                    bestFallbackSys = sys
                }
            }
        }
        if (targetBar < 0) {
            val sys = bestFallbackSys ?: return null
            val mb = findMasterBarInSystem(sys, scoreX) ?: return null
            targetBar = mb.index.toInt()
            val beatData = findBeatInMasterBar(mb, scoreX, staffIndex, staffId, s) ?: return null
            beatId = beatData.first
            xOffsetFromBeat = beatData.second
            staveTop = staveTopFor(mb, staffIndex, staffId)
        }
        val top = staveTop ?: return null
        val yMusical = if (s > 0f) (scoreY - top) / s else 0f
        return CapturedPoint(staffIndex, staffId, targetBar, beatId, xOffsetFromBeat, yMusical)
    }

    private fun findMasterBarInSystem(sys: StaffSystemBounds, scoreX: Float): MasterBarBounds? {
        for (mb in sys.bars) {
            val left = mb.realBounds.x.toFloat()
            val w = mb.realBounds.w.toFloat()
            if (scoreX in left..(left + w)) return mb
        }
        return null
    }

    private fun topmostStaveTop(mb: MasterBarBounds): Float? {
        var top: Float? = null
        for (bar in mb.bars) {
            val y = bar.realBounds.y.toFloat()
            if (top == null || y < top) top = y
        }
        return top
    }

    private fun staveTopFor(mb: MasterBarBounds, staffIndex: Int, staffId: String): Float? {
        for (bar in mb.bars) {
            if (bar.staffId == staffId && staffIndexOf(bar) == staffIndex) {
                return bar.realBounds.y.toFloat()
            }
        }
        return null
    }

    private fun staffIndexOf(bar: alphaTab.rendering.utils.BarBounds): Int? {
        return try {
            bar.bar.staff.index.toInt()
        } catch (_: UninitializedPropertyAccessException) {
            null
        }
    }

    companion object {
        private const val TAG = "AlphaTabAnnot"
        private const val HANDLE_RADIUS = 22f
        const val DEFAULT_PEN_WIDTH = 6f
        const val DEFAULT_HIGHLIGHTER_WIDTH = 26f
    }
}
