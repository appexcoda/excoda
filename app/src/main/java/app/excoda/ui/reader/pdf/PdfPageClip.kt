package app.excoda.ui.reader.pdf

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import app.excoda.data.crop.PdfCropRect

internal fun pageClipRects(layout: PdfPairLayout?, pages: Set<Int>, crops: Map<Int, PdfCropRect>): List<Rect> = when {
    layout == null -> emptyList()
    pages.any { page -> crops[page]?.let { it != PdfCropRect.FULL } == true } -> pages.mapNotNull { layout.rectOf(it) }
    else -> emptyList()
}

internal fun Modifier.clipToPageCrops(
    layout: () -> PdfPairLayout?,
    pages: () -> Set<Int>,
    crops: () -> Map<Int, PdfCropRect>,
): Modifier = this.drawWithContent {
    val rects = pageClipRects(layout(), pages(), crops())
    if (rects.isEmpty()) {
        drawContent()
    } else {
        val visible = Path()
        rects.forEach { visible.addRect(it) }
        clipPath(visible, ClipOp.Intersect) {
            this@drawWithContent.drawContent()
        }
    }
}
