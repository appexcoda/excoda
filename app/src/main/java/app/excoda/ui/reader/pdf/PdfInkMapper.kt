package app.excoda.ui.reader.pdf

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.geometry.Offset

internal data class InkViewport(val zoom: Float, val scroll: Offset, val inkScale: Float = 1f) {
    val sizePerPoint: Float get() = zoom * inkScale
}

internal class PdfInkMapper(private val layout: () -> PdfPairLayout?) {
    fun pointAt(offset: Offset): InkPoint? = layout()?.pointAt(offset)

    fun offsetOf(point: InkPoint): Offset? = layout()?.let { pair ->
        pair.transformOf(point.page)?.let { transform ->
            Offset(transform.originX + point.x * transform.scaleX, transform.originY + point.y * transform.scaleY)
        }
    }

    fun transforms(pages: Set<Int>): Map<Int, PageTransform> =
        pages.mapNotNull { page -> layout()?.transformOf(page)?.let { page to it } }.toMap()
}

@Composable
internal fun rememberPdfInkMapper(layout: () -> PdfPairLayout?): PdfInkMapper {
    val latest by rememberUpdatedState(layout)
    return remember { PdfInkMapper { latest.invoke() } }
}

@Composable
internal fun rememberInkViewport(layout: () -> PdfPairLayout?): () -> InkViewport {
    val latest by rememberUpdatedState(layout)
    return remember(latest) {
        {
            val pair = latest.invoke()
            InkViewport(
                zoom = pair?.pxPerPdfPoint ?: 1f,
                scroll = pair?.offset ?: Offset.Zero,
                inkScale = pair?.inkScale ?: 1f,
            )
        }
    }
}

internal class PdfInkNavigation(
    private val state: () -> PdfSpreadState?,
    private val layout: () -> PdfPairLayout?,
    private val zoomBounds: ClosedFloatingPointRange<Float>,
    private val onZoom: (Float) -> Unit,
) {
    fun apply(pan: Offset, centroid: Offset, zoomFactor: Float): Boolean {
        val current = layout()
        val target = state()
        if (current == null || target == null) return false
        val zoomed = if (inkZoomTarget(current.scale, zoomFactor, zoomBounds) != null) {
            current.zoomedAround(centroid - pan, zoomFactor, zoomBounds.start, zoomBounds.endInclusive)
        } else {
            current
        }
        val panned = zoomed.pannedBy(pan)
        target.steer(panned.scale, panned.offset)
        if (zoomed !== current) onZoom(panned.scale)
        return true
    }
}

@Composable
internal fun rememberPdfInkNavigation(
    state: () -> PdfSpreadState?,
    layout: () -> PdfPairLayout?,
    zoomBounds: ClosedFloatingPointRange<Float>,
    onZoom: (Float) -> Unit,
): PdfInkNavigation {
    val latestLayout by rememberUpdatedState(layout)
    val latestState by rememberUpdatedState(state)
    val latestZoom by rememberUpdatedState(onZoom)
    return remember(zoomBounds) {
        PdfInkNavigation({ latestState.invoke() }, { latestLayout.invoke() }, zoomBounds) { latestZoom.invoke(it) }
    }
}
