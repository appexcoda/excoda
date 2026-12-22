package app.excoda.ui.reader.pdf

import app.excoda.data.crop.PageContentDetection

internal class PdfPagePixels(
    val widthPt: Int,
    val heightPt: Int,
    val widthPx: Int,
    val heightPx: Int,
    val argb: IntArray,
)

internal data class PdfPageAnalysis(val widthPt: Int, val heightPt: Int, val detection: PageContentDetection)
