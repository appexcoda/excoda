package app.excoda.data.db

import androidx.room3.Entity
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "alphatab_ink", primaryKeys = ["fileUri", "id"])
data class AlphaTabInkEntity(
    val fileUri: String,
    val id: String,
    val anchorStaffIndex: Int,
    val anchorStaffId: String,
    val payload: String,
    val width: Float,
    val colorArgb: Int,
    val alpha: Float,
    val createdAt: Long,
)
