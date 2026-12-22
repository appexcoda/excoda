package app.excoda.data.ink

data class InkStroke(
    val id: String,
    val page: Int,
    val points: List<Float>,
    val width: Float,
    val colorArgb: Int,
    val alpha: Float,
    val createdAt: Long,
)
