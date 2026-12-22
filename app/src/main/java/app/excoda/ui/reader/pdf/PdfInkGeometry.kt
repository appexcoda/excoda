package app.excoda.ui.reader.pdf

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import app.excoda.data.ink.InkStroke
import app.excoda.data.ink.PdfTextNote
import app.excoda.ui.reader.chrome.InkToolState
import kotlin.math.hypot

internal fun tapHitsEditor(bounds: Rect?, containerRoot: Offset, tap: Offset): Boolean =
    bounds != null && bounds.contains(containerRoot + tap)

internal data class InkBox(val x: Float, val y: Float, val width: Float, val height: Float)

internal object PdfNoteBoxTokens {
    const val CHAR_WIDTH_FRACTION = 0.6f

    const val WIDE_CHAR_FRACTION = 1f

    const val LINE_HEIGHT_FACTOR = 1.3f
}

internal fun estimatedNoteBox(note: PdfTextNote): InkBox {
    val lines = note.text.split('\n')
    return InkBox(
        note.x,
        note.y,
        lines.maxOf { estimatedLineWidth(it, note.sizePt) },
        lines.size * note.sizePt * PdfNoteBoxTokens.LINE_HEIGHT_FACTOR,
    )
}

internal fun estimatedLineWidth(line: String, sizePt: Float): Float {
    var narrow = 0
    var wide = 0
    var index = 0
    while (index < line.length) {
        val unit = line[index]
        val next = index + 1
        val codePoint = when {
            next < line.length && Character.isHighSurrogate(unit) && Character.isLowSurrogate(line[next]) -> {
                index = next
                Character.toCodePoint(unit, line[next])
            }

            else -> unit.code
        }
        if (isWideGlyph(codePoint)) wide++ else narrow++
        index++
    }
    return (narrow * PdfNoteBoxTokens.CHAR_WIDTH_FRACTION + wide * PdfNoteBoxTokens.WIDE_CHAR_FRACTION) * sizePt
}

internal fun isWideGlyph(codePoint: Int): Boolean = WIDE_CODE_POINT_RANGES.any { range -> codePoint in range }

private val WIDE_CODE_POINT_RANGES = listOf(
    0x1100..0x115F,
    0x2E80..0x303E,
    0x3041..0x33FF,
    0x3400..0x4DBF,
    0x4E00..0x9FFF,
    0xA000..0xA4CF,
    0xA960..0xA97F,
    0xAC00..0xD7A3,
    0xF900..0xFAFF,
    0xFE10..0xFE19,
    0xFE30..0xFE6F,
    0xFF00..0xFF60,
    0xFFE0..0xFFE6,
    0x1B000..0x1B001,
    0x1F200..0x1F64F,
    0x1F900..0x1F9FF,
    0x20000..0x2FFFD,
    0x30000..0x3FFFD,
)

internal data class NoteCandidate(val note: PdfTextNote, val box: InkBox)

internal fun boxContains(box: InkBox, slop: Float, x: Float, y: Float): Boolean =
    x >= box.x - slop && x <= box.x + box.width + slop && y >= box.y - slop && y <= box.y + box.height + slop

internal fun boxDistance(x: Float, y: Float, box: InkBox): Float {
    val dx = maxOf(box.x - x, 0f, x - (box.x + box.width))
    val dy = maxOf(box.y - y, 0f, y - (box.y + box.height))
    return hypot(dx, dy)
}

internal fun hitNote(candidates: List<NoteCandidate>, page: Int, x: Float, y: Float, slopPdf: Float): PdfTextNote? {
    var hit: PdfTextNote? = null
    var nearest = Float.MAX_VALUE
    var nearestStamp = Long.MIN_VALUE
    candidates.forEach { candidate ->
        if (candidate.note.page != page) return@forEach
        if (!boxContains(candidate.box, slopPdf, x, y)) return@forEach
        val distance = boxDistance(x, y, candidate.box)
        val stamp = candidate.note.createdAt
        if (distance < nearest || (distance == nearest && stamp > nearestStamp)) {
            nearest = distance
            nearestStamp = stamp
            hit = candidate.note
        }
    }
    return hit
}

internal fun visibleNotes(
    persisted: List<PdfTextNote>,
    pending: List<PdfTextNote>,
    hidden: Set<String>,
    editingId: String? = null,
): List<PdfTextNote> {
    val suppressed = if (editingId == null) hidden else hidden + editingId
    val pendingById = pending.associateBy { it.id }
    val replaced = persisted.map { pendingById[it.id] ?: it }.filterNot { it.id in suppressed }
    val persistedIds = persisted.mapTo(mutableSetOf()) { it.id }
    val appended = pending.filterNot { it.id in suppressed || it.id in persistedIds }
    return replaced + appended
}

internal fun apply(transform: PageTransform, points: List<Float>): List<Float> {
    val transformed = ArrayList<Float>(points.size)
    var index = 0
    while (index + 1 < points.size) {
        transformed.add(transform.originX + points[index] * transform.scaleX)
        transformed.add(transform.originY + points[index + 1] * transform.scaleY)
        index += 2
    }
    return transformed
}

internal fun distanceTo(x: Float, y: Float, stroke: InkStroke): Float {
    val points = stroke.points
    return when {
        points.size < 2 -> Float.MAX_VALUE
        points.size == 2 -> hypot(x - points[0], y - points[1])
        else -> nearestSegmentDistance(x, y, points)
    }
}

private fun nearestSegmentDistance(x: Float, y: Float, points: List<Float>): Float {
    var nearest = Float.MAX_VALUE
    var index = 0
    while (index + 2 < points.size - 1) {
        val next = index + 2
        val distance = distanceToSegment(x, y, points[index], points[index + 1], points[next], points[next + 1])
        nearest = minOf(nearest, distance)
        index = next
    }
    return nearest
}

private fun distanceToSegment(x: Float, y: Float, ax: Float, ay: Float, bx: Float, by: Float): Float {
    val dx = bx - ax
    val dy = by - ay
    val lengthSquared = dx * dx + dy * dy
    if (lengthSquared == 0f) return hypot(x - ax, y - ay)
    val along = (((x - ax) * dx) + ((y - ay) * dy)) / lengthSquared
    val clamped = along.coerceIn(0f, 1f)
    return hypot(x - (ax + clamped * dx), y - (ay + clamped * dy))
}

internal fun widthPx(width: Float, sizePerPoint: Float): Float = width * sizePerPoint

internal fun slopPdf(slopPx: Float, zoom: Float): Float = if (zoom <= 0f) slopPx else slopPx / zoom

internal fun hitStroke(
    strokes: List<InkStroke>,
    page: Int,
    x: Float,
    y: Float,
    slopPdf: Float,
    inkScale: Float,
): InkStroke? {
    var hit: InkStroke? = null
    var nearest = Float.MAX_VALUE
    strokes.forEach { stroke ->
        if (stroke.page != page) return@forEach
        val distance = distanceTo(x, y, stroke)
        if (distance > stroke.width * inkScale / 2f + slopPdf) return@forEach
        if (distance < nearest) {
            nearest = distance
            hit = stroke
        }
    }
    return hit
}

internal fun visibleStrokes(
    persisted: List<InkStroke>,
    mark: InkStroke?,
    pending: List<InkStroke>,
    hidden: Set<String>,
): List<InkStroke> {
    val shown = persisted.filterNot { it.id in hidden }
    val carried = shown.mapTo(mutableSetOf()) { it.id }
    val extra = pending.filterNot { it.id in hidden || it.id in carried }
    return if (mark == null) shown + extra else shown + extra + mark
}

internal fun liveStroke(mark: InkMark, state: InkToolState): InkStroke = InkStroke(
    id = "",
    page = mark.page,
    points = mark.points,
    width = state.width,
    colorArgb = state.colorArgb,
    alpha = state.alpha,
    createdAt = 0,
)

internal fun clampZoom(zoom: Float, bounds: ClosedFloatingPointRange<Float>): Float = zoom.coerceIn(bounds)

internal fun inkZoomTarget(zoom: Float, zoomFactor: Float, bounds: ClosedFloatingPointRange<Float>): Float? {
    if (zoomFactor <= 0f || zoomFactor == 1f) return null
    return clampZoom(zoom * zoomFactor, bounds)
}
