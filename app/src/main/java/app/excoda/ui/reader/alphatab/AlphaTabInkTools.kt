package app.excoda.ui.reader.alphatab

import app.excoda.ui.reader.chrome.InkBrushDefaults
import app.excoda.ui.reader.chrome.InkTool
import app.excoda.ui.reader.chrome.InkToolState

internal object AlphaTabInkTools {
    private const val PEN_WIDTH = 3f
    private const val HIGHLIGHTER_WIDTH = 13f
    val PEN_WIDTHS = listOf(1f, 2f, 3f, 5f, 8f)
    val HIGHLIGHTER_WIDTHS = listOf(6f, 9f, 13f, 18f, 24f)

    fun initial(): InkToolState = InkToolState.initial(
        InkBrushDefaults.pen(PEN_WIDTH),
        InkBrushDefaults.highlighter(HIGHLIGHTER_WIDTH),
    )

    fun widths(tool: InkTool): List<Float> = if (tool == InkTool.PEN) PEN_WIDTHS else HIGHLIGHTER_WIDTHS
}
