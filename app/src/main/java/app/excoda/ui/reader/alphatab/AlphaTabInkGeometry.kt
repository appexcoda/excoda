package app.excoda.ui.reader.alphatab

import android.graphics.Path
import app.excoda.data.ink.AlphaTabInkStroke
import kotlin.math.hypot

private object AlphaTabInkGeometryTokens {
    const val MINIMUM_CURVE_FLOATS = 4
    const val POINT_FLOATS_PER_SEGMENT = 2
    const val NEIGHBOUR_JOIN_LIMIT = 32f
}

internal data class AlphaTabInkViewport(val left: Float, val top: Float, val right: Float, val bottom: Float)

internal fun isDrawableCurve(size: Int): Boolean = size >= AlphaTabInkGeometryTokens.MINIMUM_CURVE_FLOATS

internal fun distToSegment(px: Float, py: Float, x1: Float, y1: Float, x2: Float, y2: Float): Float {
    val dx = x2 - x1
    val dy = y2 - y1
    val lengthSquared = dx * dx + dy * dy
    if (lengthSquared == 0f) return hypot(px - x1, py - y1)
    val along = (((px - x1) * dx) + ((py - y1) * dy)) / lengthSquared
    val clamped = along.coerceIn(0f, 1f)
    return hypot(px - (x1 + clamped * dx), py - (y1 + clamped * dy))
}

internal fun minDistanceToStroke(px: Float, py: Float, points: FloatArray, breaks: BooleanArray, size: Int): Float =
    when {
        size < 2 -> Float.MAX_VALUE
        size == 2 -> hypot(px - points[0], py - points[1])
        else -> nearestSegmentDistance(px, py, points, breaks, size)
    }

private fun nearestSegmentDistance(px: Float, py: Float, points: FloatArray, breaks: BooleanArray, size: Int): Float {
    var nearest = Float.MAX_VALUE
    var i = 0
    while (i < size - 2) {
        val segment = i / 2
        val a = pointDistance(px, py, points, i)
        val b = pointDistance(px, py, points, i + 2)
        val distance = if (isBroken(breaks, segment)) minOf(a, b) else segmentDistance(px, py, points, i)
        nearest = minOf(nearest, distance)
        i += 2
    }
    return nearest
}

private fun pointDistance(px: Float, py: Float, points: FloatArray, offset: Int): Float =
    hypot(px - points[offset], py - points[offset + 1])

private fun segmentDistance(px: Float, py: Float, points: FloatArray, offset: Int): Float {
    val stride = AlphaTabInkGeometryTokens.POINT_FLOATS_PER_SEGMENT
    val ax = points[offset]
    val ay = points[offset + 1]
    val bx = points[offset + stride]
    val by = points[offset + stride + 1]
    return distToSegment(px, py, ax, ay, bx, by)
}

internal fun isBroken(breaks: BooleanArray, index: Int): Boolean = index < breaks.size && breaks[index]

internal fun inkPathBreaks(points: FloatArray, tops: FloatArray): BooleanArray {
    val breaks = BooleanArray(tops.size)
    for (i in 1 until tops.size) {
        val dx = points[i * 2] - points[i * 2 - 2]
        val dy = points[i * 2 + 1] - points[i * 2 - 1]
        breaks[i - 1] = tops[i] != tops[i - 1] && hypot(dx, dy) > AlphaTabInkGeometryTokens.NEIGHBOUR_JOIN_LIMIT
    }
    return breaks
}

internal sealed interface InkPathCommand {
    data class MoveTo(val x: Float, val y: Float) : InkPathCommand

    data class LineTo(val x: Float, val y: Float) : InkPathCommand

    data class QuadTo(val controlX: Float, val controlY: Float, val x: Float, val y: Float) : InkPathCommand
}

internal fun inkPathCommands(points: FloatArray, breaks: BooleanArray, size: Int): List<InkPathCommand> {
    if (size < AlphaTabInkGeometryTokens.MINIMUM_CURVE_FLOATS) return emptyList()
    val commands = mutableListOf<InkPathCommand>()
    commands += InkPathCommand.MoveTo(points[0], points[1])
    var i = 0
    while (i < size - 2) {
        val segment = i / 2
        val x1 = points[i]
        val y1 = points[i + 1]
        val x2 = points[i + 2]
        val y2 = points[i + 3]
        if (isBroken(breaks, segment)) {
            commands += InkPathCommand.LineTo(x1, y1)
            commands += InkPathCommand.MoveTo(x2, y2)
        } else if (segment > 0) {
            commands += InkPathCommand.QuadTo(x1, y1, (x1 + x2) / 2f, (y1 + y2) / 2f)
        }
        i += 2
    }
    commands += InkPathCommand.LineTo(points[size - 2], points[size - 1])
    return commands
}

internal fun buildSmoothPath(path: Path, points: FloatArray, breaks: BooleanArray, size: Int) {
    path.rewind()
    for (command in inkPathCommands(points, breaks, size)) {
        when (command) {
            is InkPathCommand.MoveTo -> path.moveTo(command.x, command.y)
            is InkPathCommand.LineTo -> path.lineTo(command.x, command.y)
            is InkPathCommand.QuadTo -> path.quadTo(command.controlX, command.controlY, command.x, command.y)
        }
    }
}

internal fun reprojectedX(beatX: Float, xOffsetFromBeat: Float, scale: Float, barLeft: Float, barRight: Float): Float =
    (beatX + xOffsetFromBeat * scale).coerceIn(barLeft, barRight)

internal fun reprojectedY(staffTop: Float, yOffset: Float, scale: Float): Float = staffTop + yOffset * scale

internal fun visibleStrokes(
    persisted: List<AlphaTabInkStroke>,
    pending: List<AlphaTabInkStroke>,
    live: AlphaTabInkStroke?,
    hidden: Set<String>,
): List<AlphaTabInkStroke> {
    val shown = persisted.filterNot { it.id in hidden }
    val carried = shown.mapTo(mutableSetOf()) { it.id }
    val liveShown = pending.filterNot { it.id in hidden || it.id in carried }
    val carriedAll = carried + liveShown.mapTo(mutableSetOf()) { it.id }
    val liveList = if (live != null && live.id !in hidden && live.id !in carriedAll) listOf(live) else emptyList()
    return shown + liveShown + liveList
}

internal fun strokeOverlapsViewport(points: FloatArray, padding: Float, viewport: AlphaTabInkViewport): Boolean {
    val empty = points.size < 2 || viewport.right <= viewport.left || viewport.bottom <= viewport.top
    if (empty) return false
    val offsets = points.indices step 2
    return offsets.any { i -> i + 1 < points.size && overlapsViewport(points[i], points[i + 1], padding, viewport) }
}

private fun overlapsViewport(x: Float, y: Float, padding: Float, viewport: AlphaTabInkViewport): Boolean {
    val touchesX = x + padding >= viewport.left && x - padding <= viewport.right
    val touchesY = y + padding >= viewport.top && y - padding <= viewport.bottom
    return touchesX && touchesY
}
