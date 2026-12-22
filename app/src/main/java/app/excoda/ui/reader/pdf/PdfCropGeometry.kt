package app.excoda.ui.reader.pdf

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import app.excoda.data.crop.PdfCropRect
import app.excoda.data.ink.InkStroke
import app.excoda.data.ink.PdfTextNote
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

internal enum class CropGrip {
    NONE,
    MOVE,
    LEFT,
    TOP,
    RIGHT,
    BOTTOM,
    TOP_LEFT,
    TOP_RIGHT,
    BOTTOM_LEFT,
    BOTTOM_RIGHT,
}

internal object PdfCropGeometry {

    internal fun cropRectPx(pageRect: Rect, rect: PdfCropRect): Rect = Rect(
        pageRect.left + rect.left * pageRect.width,
        pageRect.top + rect.top * pageRect.height,
        pageRect.left + rect.right * pageRect.width,
        pageRect.top + rect.bottom * pageRect.height,
    )

    internal fun normalizedCrop(rect: Rect, pageRect: Rect): PdfCropRect? {
        val minSidePx = PdfCropRect.MIN_SIDE * pageRect.width
        val minSideHeightPx = PdfCropRect.MIN_SIDE * pageRect.height
        val left = (rect.left - pageRect.left).coerceIn(0f, pageRect.width)
        val right = (rect.right - pageRect.left).coerceIn(0f, pageRect.width)
        val top = (rect.top - pageRect.top).coerceIn(0f, pageRect.height)
        val bottom = (rect.bottom - pageRect.top).coerceIn(0f, pageRect.height)
        return PdfCropRect.of(
            left = left / pageRect.width,
            top = top / pageRect.height,
            right = max(right, left + minSidePx) / pageRect.width,
            bottom = max(bottom, top + minSideHeightPx) / pageRect.height,
        )
    }

    internal fun cropGripAt(position: Offset, rect: Rect, touchRadiusPx: Float, handleRadiusPx: Float): CropGrip {
        val inside = rect.contains(position)
        val reach = if (inside) min(handleRadiusPx, touchRadiusPx) else touchRadiusPx
        val withinHeight = position.y >= rect.top - touchRadiusPx && position.y <= rect.bottom + touchRadiusPx
        val withinWidth = position.x >= rect.left - touchRadiusPx && position.x <= rect.right + touchRadiusPx
        val narrowWidth = inside && rect.width < 2 * touchRadiusPx
        val narrowHeight = inside && rect.height < 2 * touchRadiusPx
        val nearLeft = nearEdge(withinHeight, narrowWidth, abs(position.x - rect.left), reach)
        val nearRight = nearEdge(withinHeight, narrowWidth, abs(position.x - rect.right), reach)
        val nearTop = nearEdge(withinWidth, narrowHeight, abs(position.y - rect.top), reach)
        val nearBottom = nearEdge(withinWidth, narrowHeight, abs(position.y - rect.bottom), reach)
        return cornerGrip(nearLeft, nearRight, nearTop, nearBottom)
            ?: edgeGrip(nearLeft, nearRight, nearTop, nearBottom)
            ?: insideGrip(position, rect)
    }

    private fun nearEdge(within: Boolean, blocked: Boolean, distance: Float, reach: Float): Boolean =
        within && !blocked && distance <= reach

    private fun cornerGrip(nearLeft: Boolean, nearRight: Boolean, nearTop: Boolean, nearBottom: Boolean): CropGrip? =
        when {
            nearLeft && nearTop -> CropGrip.TOP_LEFT
            nearRight && nearTop -> CropGrip.TOP_RIGHT
            nearLeft && nearBottom -> CropGrip.BOTTOM_LEFT
            nearRight && nearBottom -> CropGrip.BOTTOM_RIGHT
            else -> null
        }

    private fun edgeGrip(nearLeft: Boolean, nearRight: Boolean, nearTop: Boolean, nearBottom: Boolean): CropGrip? =
        when {
            nearLeft -> CropGrip.LEFT
            nearRight -> CropGrip.RIGHT
            nearTop -> CropGrip.TOP
            nearBottom -> CropGrip.BOTTOM
            else -> null
        }

    private fun insideGrip(position: Offset, rect: Rect): CropGrip =
        if (rect.contains(position)) CropGrip.MOVE else CropGrip.NONE

    internal fun dragCrop(
        start: Rect,
        grip: CropGrip,
        from: Offset,
        to: Offset,
        pageRect: Rect,
        minWidthPx: Float,
        minHeightPx: Float,
    ): Rect {
        val fromInside = start.contains(from)
        val dragged = when (grip) {
            CropGrip.NONE -> drawNewRect(start, from, to, pageRect, minWidthPx, minHeightPx)

            CropGrip.MOVE -> movedRect(start, to - from, pageRect)

            CropGrip.LEFT -> Rect(
                draggedSide(fromInside, to.x, start.left, from.x).coerceIn(pageRect.left, start.right - minWidthPx),
                start.top,
                start.right,
                start.bottom,
            )

            CropGrip.RIGHT -> Rect(
                start.left,
                start.top,
                draggedSide(fromInside, to.x, start.right, from.x).coerceIn(start.left + minWidthPx, pageRect.right),
                start.bottom,
            )

            CropGrip.TOP -> Rect(
                start.left,
                draggedSide(fromInside, to.y, start.top, from.y).coerceIn(pageRect.top, start.bottom - minHeightPx),
                start.right,
                start.bottom,
            )

            CropGrip.BOTTOM -> Rect(
                start.left,
                start.top,
                start.right,
                draggedSide(fromInside, to.y, start.bottom, from.y).coerceIn(start.top + minHeightPx, pageRect.bottom),
            )

            CropGrip.TOP_LEFT -> Rect(
                draggedSide(fromInside, to.x, start.left, from.x).coerceIn(pageRect.left, start.right - minWidthPx),
                draggedSide(fromInside, to.y, start.top, from.y).coerceIn(pageRect.top, start.bottom - minHeightPx),
                start.right,
                start.bottom,
            )

            CropGrip.TOP_RIGHT -> Rect(
                start.left,
                draggedSide(fromInside, to.y, start.top, from.y).coerceIn(pageRect.top, start.bottom - minHeightPx),
                draggedSide(fromInside, to.x, start.right, from.x).coerceIn(start.left + minWidthPx, pageRect.right),
                start.bottom,
            )

            CropGrip.BOTTOM_LEFT -> Rect(
                draggedSide(fromInside, to.x, start.left, from.x).coerceIn(pageRect.left, start.right - minWidthPx),
                start.top,
                start.right,
                draggedSide(fromInside, to.y, start.bottom, from.y).coerceIn(start.top + minHeightPx, pageRect.bottom),
            )

            CropGrip.BOTTOM_RIGHT -> Rect(
                start.left,
                start.top,
                draggedSide(fromInside, to.x, start.right, from.x).coerceIn(start.left + minWidthPx, pageRect.right),
                draggedSide(fromInside, to.y, start.bottom, from.y).coerceIn(start.top + minHeightPx, pageRect.bottom),
            )
        }
        return dragged
    }

    private fun draggedSide(fromInside: Boolean, to: Float, start: Float, from: Float): Float =
        if (fromInside) start + to - from else to

    private fun drawNewRect(
        start: Rect,
        from: Offset,
        to: Offset,
        pageRect: Rect,
        minWidthPx: Float,
        minHeightPx: Float,
    ): Rect {
        if (from == to) return start
        val left = min(from.x, to.x).coerceIn(pageRect.left, pageRect.right)
        val top = min(from.y, to.y).coerceIn(pageRect.top, pageRect.bottom)
        val right = max(from.x, to.x).coerceIn(pageRect.left, pageRect.right)
        val bottom = max(from.y, to.y).coerceIn(pageRect.top, pageRect.bottom)
        return Rect(left, top, max(right, left + minWidthPx), max(bottom, top + minHeightPx))
    }

    private fun movedRect(start: Rect, delta: Offset, pageRect: Rect): Rect {
        val left = (start.left + delta.x).coerceIn(pageRect.left, pageRect.right - start.width)
        val top = (start.top + delta.y).coerceIn(pageRect.top, pageRect.bottom - start.height)
        return Rect(left, top, left + start.width, top + start.height)
    }

    internal fun veilRects(pageRect: Rect, rect: Rect): List<Rect> = listOf(
        Rect(pageRect.left, pageRect.top, pageRect.right, rect.top),
        Rect(pageRect.left, rect.bottom, pageRect.right, pageRect.bottom),
        Rect(pageRect.left, rect.top, rect.left, rect.bottom),
        Rect(rect.right, rect.top, pageRect.right, rect.bottom),
    )

    internal fun annotationBounds(
        page: Int,
        strokes: List<InkStroke>,
        notes: List<PdfTextNote>,
        pageWidthPt: Int,
        pageHeightPt: Int,
        paddingFraction: Float,
    ): PdfCropRect? {
        val onPageStrokes = strokes.filter { it.page == page }
        val onPageNotes = notes.filter { it.page == page }
        if (onPageStrokes.isEmpty() && onPageNotes.isEmpty()) return null
        val padding = paddingFraction * max(pageWidthPt, pageHeightPt)
        val inkScale = PdfInkTokens.pageScale(pageWidthPt.toFloat(), pageHeightPt.toFloat())
        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        onPageStrokes.forEach { stroke ->
            val reach = stroke.width * inkScale / 2f + 2f
            var index = 0
            while (index + 1 < stroke.points.size) {
                val x = stroke.points[index]
                val y = stroke.points[index + 1]
                minX = min(minX, x - reach)
                maxX = max(maxX, x + reach)
                minY = min(minY, y - reach)
                maxY = max(maxY, y + reach)
                index += 2
            }
        }
        onPageNotes.forEach { note ->
            val box = estimatedNoteBox(note)
            minX = min(minX, box.x)
            maxX = max(maxX, box.x + box.width * inkScale)
            minY = min(minY, box.y)
            maxY = max(maxY, box.y + box.height * inkScale)
        }
        val rect = PdfCropRect(
            left = ((minX - padding) / pageWidthPt).coerceIn(0f, 1f),
            top = ((minY - padding) / pageHeightPt).coerceIn(0f, 1f),
            right = ((maxX + padding) / pageWidthPt).coerceIn(0f, 1f),
            bottom = ((maxY + padding) / pageHeightPt).coerceIn(0f, 1f),
        )
        return rect.takeIf { it.right > it.left && it.bottom > it.top }
    }
}
