package app.excoda.data.ink

data class AlphaTabInkStroke(
    val id: String,
    val anchorStaffIndex: Int,
    val anchorStaffId: String,
    val pointBars: List<Int>,
    val pointBeats: List<Int>,
    val points: List<Float>,
    val width: Float,
    val colorArgb: Int,
    val alpha: Float,
    val createdAt: Long,
)
