package app.excoda.features.pdf

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "annotations")
data class AnnotationEntity(
    @PrimaryKey val id: String,
    val documentId: String,
    val pageIndex: Int,
    val points: List<Float>,
    val widthRatio: Float,
    val colorArgb: Int,
    val alpha: Float,
    val minX: Float,
    val minY: Float,
    val maxX: Float,
    val maxY: Float,
    val version: Int = 1,
    val createdAt: Long = System.currentTimeMillis()
)