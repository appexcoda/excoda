package app.excoda.features.alphatab

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import app.excoda.core.annotations.AnnotationConverters

@Database(
    entities = [AlphaTabAnnotationEntity::class],
    version = 1,
    exportSchema = true
)
@TypeConverters(AnnotationConverters::class)
abstract class AlphaTabAnnotationDatabase : RoomDatabase() {
    abstract fun annotationDao(): AlphaTabAnnotationDao
}