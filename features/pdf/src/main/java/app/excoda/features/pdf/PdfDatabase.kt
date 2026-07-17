package app.excoda.features.pdf

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import app.excoda.core.annotations.AnnotationConverters

@Database(
    entities = [AnnotationEntity::class],
    version = 1,
    exportSchema = true
)
@TypeConverters(AnnotationConverters::class)
abstract class PdfDatabase : RoomDatabase() {
    abstract fun annotationDao(): AnnotationDao
}