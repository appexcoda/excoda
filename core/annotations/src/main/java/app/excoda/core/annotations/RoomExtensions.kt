package app.excoda.core.annotations

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration

inline fun <reified T : RoomDatabase> Context.buildAnnotationDatabase(
    name: String,
    vararg migrations: Migration
): T {
    return Room.databaseBuilder(this, T::class.java, name)
        .addMigrations(*migrations)
        .build()
}
