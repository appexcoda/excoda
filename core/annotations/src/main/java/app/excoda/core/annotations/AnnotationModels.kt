package app.excoda.core.annotations

enum class ToolType { PEN, HIGHLIGHTER }

data class ToolState(
    val color: Int,
    val width: Float,
    val alpha: Float
)