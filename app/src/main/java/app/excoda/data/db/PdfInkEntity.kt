package app.excoda.data.db

import androidx.room3.Entity
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "pdf_ink", primaryKeys = ["fileUri", "id"])
data class PdfInkEntity(
    val fileUri: String,
    val id: String,
    val page: Int,
    val points: String,
    val width: Float,
    val colorArgb: Int,
    val alpha: Float,
    val createdAt: Long,
)
