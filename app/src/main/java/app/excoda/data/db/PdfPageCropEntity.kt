package app.excoda.data.db

import androidx.room3.Entity
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "pdf_page_crop", primaryKeys = ["fileUri", "page"])
data class PdfPageCropEntity(
    val fileUri: String,
    val page: Int,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
)
