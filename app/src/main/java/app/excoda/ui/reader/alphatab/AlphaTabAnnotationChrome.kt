package app.excoda.ui.reader.alphatab

import androidx.compose.runtime.Composable
import app.excoda.ui.reader.chrome.InkToolState
import app.excoda.ui.reader.chrome.ReaderToolbarSlot
import app.excoda.ui.reader.chrome.inkToolbarSlots

@Composable
internal fun alphaTabAnnotationSlots(
    tool: InkToolState,
    onTool: (app.excoda.ui.reader.chrome.InkTool) -> Unit,
    onColor: (Int) -> Unit,
    onWidth: (Float) -> Unit,
    onSelect: () -> Unit,
    onClear: () -> Unit,
    onClose: () -> Unit,
): List<ReaderToolbarSlot> = inkToolbarSlots(
    state = tool,
    sizes = AlphaTabInkTools.widths(tool.tool),
    tools = listOf(app.excoda.ui.reader.chrome.InkTool.PEN, app.excoda.ui.reader.chrome.InkTool.HIGHLIGHTER),
    onTool = onTool,
    onColor = onColor,
    onWidth = onWidth,
    onSelect = onSelect,
    onClear = onClear,
    onClose = onClose,
)
