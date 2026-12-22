package app.excoda.ui.reader.chrome

enum class InkTool { PEN, HIGHLIGHTER, TEXT }

enum class InkSelectionKind { STROKE, NOTE }

internal data class InkBrushState(val colorArgb: Int, val width: Float, val alpha: Float)

object InkPalette {
    val colors: List<Int> = listOf(
        0xFFD62828.toInt(),
        0xFF2563EB.toInt(),
        0xFF16834A.toInt(),
        0xFFF8E16C.toInt(),
        0xFFF28C28.toInt(),
        0xFFE66B9A.toInt(),
    )
}

internal object InkBrushDefaults {
    val PEN_COLOR = 0xFFD62828.toInt()
    val HIGHLIGHTER_COLOR = 0xFFF8E16C.toInt()
    val TEXT_COLOR = 0xFFD62828.toInt()
    const val TEXT_SIZE = 14f
    const val PEN_ALPHA = 1f
    const val HIGHLIGHTER_ALPHA = 0.4f
    const val TEXT_ALPHA = 1f

    fun pen(width: Float): InkBrushState = InkBrushState(PEN_COLOR, width, PEN_ALPHA)

    fun highlighter(width: Float): InkBrushState = InkBrushState(HIGHLIGHTER_COLOR, width, HIGHLIGHTER_ALPHA)

    fun text(): InkBrushState = InkBrushState(TEXT_COLOR, TEXT_SIZE, TEXT_ALPHA)
}

@ConsistentCopyVisibility
data class InkToolState private constructor(
    val tool: InkTool,
    val colorArgb: Int,
    val width: Float,
    val alpha: Float,
    val annotating: Boolean,
    val visible: Boolean,
    val selecting: Boolean,
    val selectedId: String?,
    val selectedKind: InkSelectionKind?,
    private val stored: Map<InkTool, InkBrushState>,
) {
    fun selectTool(chosen: InkTool): InkToolState {
        val state = stored.getValue(chosen)
        return copy(
            tool = chosen,
            colorArgb = state.colorArgb,
            width = state.width,
            alpha = state.alpha,
            selecting = false,
            selectedId = null,
            selectedKind = null,
        )
    }

    fun selectColor(colorArgb: Int): InkToolState = withActive(InkBrushState(colorArgb, width, alpha)).leaveModes()

    fun selectWidth(width: Float): InkToolState = withActive(InkBrushState(colorArgb, width, alpha)).leaveModes()

    private fun leaveModes(): InkToolState = copy(selecting = false, selectedId = null, selectedKind = null)

    fun enterAnnotating(): InkToolState = copy(annotating = true, visible = true)

    fun exitAnnotating(): InkToolState =
        copy(annotating = false, selecting = false, selectedId = null, selectedKind = null)

    fun toggleVisible(): InkToolState = copy(visible = !visible)

    fun toggleSelecting(): InkToolState =
        if (selecting) copy(selecting = false, selectedId = null, selectedKind = null) else copy(selecting = true)

    fun select(kind: InkSelectionKind, id: String): InkToolState =
        copy(selecting = true, selectedId = id, selectedKind = kind)

    val drawsInk: Boolean get() = !selecting && tool != InkTool.TEXT

    fun clearSelection(): InkToolState = copy(selecting = false, selectedId = null, selectedKind = null)

    fun clearSelectedId(): InkToolState = copy(selectedId = null, selectedKind = null)

    private fun withActive(updated: InkBrushState): InkToolState = copy(
        stored = stored + (tool to updated),
        colorArgb = updated.colorArgb,
        width = updated.width,
        alpha = updated.alpha,
    )

    companion object {
        internal fun initial(
            pen: InkBrushState,
            highlighter: InkBrushState,
            text: InkBrushState = InkBrushDefaults.text(),
        ): InkToolState = InkToolState(
            tool = InkTool.HIGHLIGHTER,
            colorArgb = highlighter.colorArgb,
            width = highlighter.width,
            alpha = highlighter.alpha,
            annotating = false,
            visible = true,
            selecting = false,
            selectedId = null,
            selectedKind = null,
            stored = mapOf(InkTool.PEN to pen, InkTool.HIGHLIGHTER to highlighter, InkTool.TEXT to text),
        )
    }
}
