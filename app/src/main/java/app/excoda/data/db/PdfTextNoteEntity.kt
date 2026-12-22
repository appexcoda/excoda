package app.excoda.data.db

import androidx.room3.Entity
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "pdf_text_notes", primaryKeys = ["fileUri", "id"])
data class PdfTextNoteEntity(
    val fileUri: String,
    val id: String,
    val page: Int,
    val x: Float,
    val y: Float,
    val text: String,
    val colorArgb: Int,
    val sizePt: Float,
    val createdAt: Long,
)
