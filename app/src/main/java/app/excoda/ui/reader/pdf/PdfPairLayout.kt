package app.excoda.ui.reader.pdf

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntSize

internal data class PdfPageSlot(
    val page: Int,
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
    val cropLeftPx: Float = 0f,
    val cropTopPx: Float = 0f,
    val pdfPointPerPx: Float? = null,
)

internal class PdfPairLayout(
    private val container: IntSize,
    private val row: IntSize,
    private val slots: List<PdfPageSlot>,
    val scale: Float,
    val offset: Offset,
    private val pdfPointPerPx: Float,
    val inkScale: Float = 1f,
) {
    val pxPerPdfPoint: Float get() = scale / pdfPointPerPx

    private val centerX = row.width / 2f
    private val centerY = row.height / 2f
    private val baseX = (container.width - row.width) / 2f + centerX * (1f - scale)
    private val baseY = (container.height - row.height) / 2f + centerY * (1f - scale)

    private fun toLocal(view: Offset): Offset = Offset(
        (view.x - offset.x - baseX) / scale,
        (view.y - offset.y - baseY) / scale,
    )

    fun rectOf(page: Int): Rect? = slots.find { it.page == page }?.let(::rectOfSlot)

    private fun rectOfSlot(slot: PdfPageSlot): Rect {
        val left = baseX + scale * slot.left + offset.x
        val top = baseY + scale * slot.top + offset.y
        return Rect(left, top, left + scale * slot.width, top + scale * slot.height)
    }

    fun pointAt(view: Offset): InkPoint? {
        val local = toLocal(view)
        val slot = slots.firstOrNull {
            local.x >= it.left && local.x <= it.left + it.width && local.y >= it.top && local.y <= it.top + it.height
        } ?: return null
        val pointsPerPx = slot.pdfPointPerPx ?: pdfPointPerPx
        return InkPoint(
            page = slot.page,
            x = (local.x - slot.left + slot.cropLeftPx) * pointsPerPx,
            y = (local.y - slot.top + slot.cropTopPx) * pointsPerPx,
        )
    }

    fun transformOf(page: Int): PageTransform? = slots.find { it.page == page }?.let { slot ->
        val rect = rectOfSlot(slot)
        val pointsPerPx = slot.pdfPointPerPx ?: pdfPointPerPx
        PageTransform(
            originX = rect.left - slot.cropLeftPx * scale,
            originY = rect.top - slot.cropTopPx * scale,
            scaleX = scale / pointsPerPx,
            scaleY = scale / pointsPerPx,
        )
    }

    fun zoomedAround(centroid: Offset, zoomFactor: Float, minScale: Float, maxScale: Float): PdfPairLayout {
        val target = (scale * zoomFactor).coerceIn(minScale, maxScale)
        val local = toLocal(centroid)
        val dx = (target - scale) * (centerX - local.x)
        val dy = (target - scale) * (centerY - local.y)
        return PdfPairLayout(
            container,
            row,
            slots,
            target,
            Offset(offset.x + dx, offset.y + dy),
            pdfPointPerPx,
            inkScale,
        )
    }

    fun pannedBy(pan: Offset): PdfPairLayout =
        PdfPairLayout(container, row, slots, scale, offset + pan, pdfPointPerPx, inkScale)
}
