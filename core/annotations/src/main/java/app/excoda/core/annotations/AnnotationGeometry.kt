package app.excoda.core.annotations

import kotlin.math.pow
import kotlin.math.sqrt

object AnnotationGeometry {
    data class RectF(val minX: Float, val minY: Float, val maxX: Float, val maxY: Float)

    fun minDistanceToStroke(px: Float, py: Float, points: List<Float>): Float {
        if (points.size < 2) return Float.MAX_VALUE
        if (points.size == 2) {
            return sqrt((px - points[0]).pow(2) + (py - points[1]).pow(2))
        }

        var minDocDist = Float.MAX_VALUE
        for (i in 0 until points.size - 2 step 2) {
            val d = distToSegment(
                px, py,
                points[i], points[i + 1],
                points[i + 2], points[i + 3]
            )
            if (d < minDocDist) minDocDist = d
        }
        return minDocDist
    }

    fun distToSegment(px: Float, py: Float, x1: Float, y1: Float, x2: Float, y2: Float): Float {
        val l2 = (x2 - x1).pow(2) + (y2 - y1).pow(2)
        if (l2 == 0f) return sqrt((px - x1).pow(2) + (py - y1).pow(2))

        var t = ((px - x1) * (x2 - x1) + (py - y1) * (y2 - y1)) / l2
        t = t.coerceIn(0f, 1f)

        return sqrt((px - (x1 + t * (x2 - x1))).pow(2) + (py - (y1 + t * (y2 - y1))).pow(2))
    }

    fun computeBounds(points: List<Float>): RectF {
        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = Float.MIN_VALUE
        var maxY = Float.MIN_VALUE

        for (i in points.indices step 2) {
            val x = points[i]
            val y = points[i + 1]
            minX = minOf(minX, x)
            minY = minOf(minY, y)
            maxX = maxOf(maxX, x)
            maxY = maxOf(maxY, y)
        }
        return RectF(minX, minY, maxX, maxY)
    }
}