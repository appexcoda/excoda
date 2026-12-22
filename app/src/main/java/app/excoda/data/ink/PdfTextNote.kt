package app.excoda.data.ink

data class PdfTextNote(
    val id: String,
    val page: Int,
    val x: Float,
    val y: Float,
    val text: String,
    val colorArgb: Int,
    val sizePt: Float,
    val createdAt: Long,
)
