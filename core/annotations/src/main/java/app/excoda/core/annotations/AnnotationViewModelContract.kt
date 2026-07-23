package app.excoda.core.annotations

interface AnnotationViewModelContract {
    val currentTool: ToolType
    val isSelectMode: Boolean
    val strokeColor: Int
    val strokeWidth: Float

    fun toggleAnnotationMode()
    fun updateTool(tool: ToolType)
    fun updateStrokeColor(color: Int)
    fun updateStrokeWidth(width: Float)
    fun toggleSelectMode()
}