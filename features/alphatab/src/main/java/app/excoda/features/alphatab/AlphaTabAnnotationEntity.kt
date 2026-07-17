package app.excoda.features.alphatab

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "alphatab_annotations")
data class AlphaTabAnnotationEntity(
    @PrimaryKey val id: String,
    val documentId: String,
    val anchorStaffIndex: Int,
    val anchorStaffId: String,
    val pointBars: List<Int>,
    val pointBeats: List<Int>,
    val points: List<Float>,
    val widthScaledPx: Float,
    val colorArgb: Int,
    val alpha: Float,
    val createdAt: Long = System.currentTimeMillis()
)