package app.excoda.ui.reader.pdf

import app.excoda.ui.reader.chrome.InkBrushDefaults
import app.excoda.ui.reader.chrome.InkBrushState
import app.excoda.ui.reader.chrome.InkTool
import app.excoda.ui.reader.chrome.InkToolState

internal object PdfInkTools {
    private val PEN_WIDTHS = listOf(0.6f, 1.2f, 2.4f, 3.6f, 4.8f)
    private val HIGHLIGHTER_WIDTHS = listOf(6f, 9f, 12f, 18f, 24f)
    private val TEXT_SIZES = listOf(10f, 14f, 18f, 24f, 32f)
    private const val PEN_WIDTH = 1.2f
    private const val HIGHLIGHTER_WIDTH = 12f

    fun ladder(tool: InkTool): List<Float> = when (tool) {
        InkTool.PEN -> PEN_WIDTHS
        InkTool.HIGHLIGHTER -> HIGHLIGHTER_WIDTHS
        InkTool.TEXT -> TEXT_SIZES
    }

    fun brush(tool: InkTool): InkBrushState = when (tool) {
        InkTool.PEN -> InkBrushDefaults.pen(PEN_WIDTH)
        InkTool.HIGHLIGHTER -> InkBrushDefaults.highlighter(HIGHLIGHTER_WIDTH)
        InkTool.TEXT -> InkBrushDefaults.text()
    }

    fun initial(): InkToolState = InkToolState.initial(brush(InkTool.PEN), brush(InkTool.HIGHLIGHTER))
}

internal object PdfInkTokens {
    const val REFERENCE_WIDTH_PT = 595f
    const val REFERENCE_HEIGHT_PT = 842f

    fun pageScale(widthPt: Float, heightPt: Float): Float {
        val frameWidth = maxOf(widthPt, heightPt * REFERENCE_WIDTH_PT / REFERENCE_HEIGHT_PT)
        return if (frameWidth.isFinite()) (frameWidth / REFERENCE_WIDTH_PT).coerceAtLeast(1f) else 1f
    }
}
