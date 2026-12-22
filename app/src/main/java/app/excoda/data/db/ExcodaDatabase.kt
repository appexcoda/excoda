package app.excoda.data.db

import androidx.room3.Database
import androidx.room3.RoomDatabase

@Database(
    entities = [
        TabEntity::class,
        ScoreEntity::class,
        ReaderFileSettingEntity::class,
        AppSettingEntity::class,
        LauncherStateEntity::class,
        TabStateEntity::class,
        PdfInkEntity::class,
        AlphaTabInkEntity::class,
        PdfTextNoteEntity::class,
        PdfPageCropEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class ExcodaDatabase : RoomDatabase() {
    abstract fun tabDao(): TabDao
    abstract fun scoreDao(): ScoreDao
    abstract fun readerFileSettingDao(): ReaderFileSettingDao
    abstract fun appSettingDao(): AppSettingDao
    abstract fun launcherStateDao(): LauncherStateDao
    abstract fun pdfInkDao(): PdfInkDao
    abstract fun alphaTabInkDao(): AlphaTabInkDao
    abstract fun pdfTextNoteDao(): PdfTextNoteDao
    abstract fun pdfPageCropDao(): PdfPageCropDao

    companion object {
        const val NAME = "excoda.db"
    }
}
