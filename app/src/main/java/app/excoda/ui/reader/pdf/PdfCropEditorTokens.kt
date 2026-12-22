package app.excoda.ui.reader.pdf

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.excoda.ui.theme.ReaderChromeTokens

internal object PdfCropEditorTokens {
    const val EDITOR = "pdfCropEditor"
    const val PAGE = "pdfCropPage"
    const val BOUNDARY = "pdfCropBoundary"
    const val VEIL = "pdfCropVeil"
    const val HANDLE_TOP_LEFT = "pdfCropHandleTopLeft"
    const val HANDLE_TOP = "pdfCropHandleTop"
    const val HANDLE_TOP_RIGHT = "pdfCropHandleTopRight"
    const val HANDLE_LEFT = "pdfCropHandleLeft"
    const val HANDLE_RIGHT = "pdfCropHandleRight"
    const val HANDLE_BOTTOM_LEFT = "pdfCropHandleBottomLeft"
    const val HANDLE_BOTTOM = "pdfCropHandleBottom"
    const val HANDLE_BOTTOM_RIGHT = "pdfCropHandleBottomRight"
    val HANDLES = listOf(
        HANDLE_TOP_LEFT,
        HANDLE_TOP,
        HANDLE_TOP_RIGHT,
        HANDLE_LEFT,
        HANDLE_RIGHT,
        HANDLE_BOTTOM_LEFT,
        HANDLE_BOTTOM,
        HANDLE_BOTTOM_RIGHT,
    )
    val HANDLE_SIZE: Dp = 20.dp
    val HANDLE_TOUCH_RADIUS: Dp = 24.dp
    val PAGE_FRAME: Dp = HANDLE_TOUCH_RADIUS
    val TOOLBAR_GAP: Dp = 16.dp
    val TOOL_DIVIDER_SPACING: Dp = ReaderChromeTokens.TOOL_DIVIDER_SPACING + 2.dp
    const val VEIL_ALPHA = 0.6f
}
