package app.excoda.features.alphatab

import android.graphics.Path
import app.excoda.core.annotations.AnnotationGeometry

object AlphaTabAnnotationGeometry {

    fun minDistanceToStroke(px: Float, py: Float, points: FloatArray, staveTops: FloatArray, size: Int): Float {
        if (size < 2) return Float.MAX_VALUE
        if (size == 2) {
            return kotlin.math.sqrt((px - points[0]) * (px - points[0]) + (py - points[1]) * (py - points[1]))
        }
        var minDocDist = Float.MAX_VALUE
        var i = 0
        while (i < size - 2) {
            val idx = i / 2
            val nextIdx = idx + 1
            if (nextIdx < staveTops.size && staveTops[idx] != staveTops[nextIdx]) {
                i += 2
                continue
            }
            val d = AnnotationGeometry.distToSegment(
                px, py,
                points[i], points[i + 1],
                points[i + 2], points[i + 3]
            )
            if (d < minDocDist) minDocDist = d
            i += 2
        }
        return minDocDist
    }

    fun buildSmoothPath(path: Path, points: FloatArray, staveTops: FloatArray, size: Int) {
        if (size < 4) return
        path.rewind()
        path.moveTo(points[0], points[1])
        var i = 2
        while (i < size - 2) {
            val x1 = points[i]
            val y1 = points[i + 1]
            val x2 = points[i + 2]
            val y2 = points[i + 3]
            val idx = i / 2
            val nextIdx = idx + 1
            if (nextIdx < staveTops.size && staveTops[idx] != staveTops[nextIdx]) {
                path.lineTo(x1, y1)
                path.moveTo(x2, y2)
            } else {
                path.quadTo(x1, y1, (x1 + x2) / 2f, (y1 + y2) / 2f)
            }
            i += 2
        }
        val lastX = points[size - 2]
        val lastY = points[size - 1]
        path.lineTo(lastX, lastY)
    }
}