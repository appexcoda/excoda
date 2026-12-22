package app.excoda.di

import app.excoda.data.backup.BackupEngine
import app.excoda.data.backup.DatabaseBackupEngine
import app.excoda.data.db.ExcodaDatabase
import app.excoda.data.updates.InstalledVersion
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object BackupModule {

    @Provides
    @Singleton
    fun provideBackupEngine(database: ExcodaDatabase, installedVersion: InstalledVersion): BackupEngine =
        DatabaseBackupEngine(database, installedVersion, Json)
}
