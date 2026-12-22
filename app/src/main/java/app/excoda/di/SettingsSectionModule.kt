package app.excoda.di

import app.excoda.data.settings.AppSettings
import app.excoda.data.settings.AppSettingsStore
import app.excoda.data.settings.StrictSettingsReader
import app.excoda.ui.settings.SettingsSection
import app.excoda.ui.settings.backup.BackupSection
import app.excoda.ui.settings.gestures.GesturesSection
import app.excoda.ui.settings.registra.RegistraSection
import app.excoda.ui.settings.sync.SyncSection
import app.excoda.ui.settings.updates.UpdatesSection
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
interface SettingsModule {
    @Binds
    @Singleton
    fun bindAppSettings(impl: AppSettingsStore): AppSettings

    @Binds
    @Singleton
    fun bindStrictSettingsReader(impl: AppSettingsStore): StrictSettingsReader
}

@Module
@InstallIn(SingletonComponent::class)
object SettingsSectionModule {
    @Provides
    @IntoSet
    fun provideGesturesSection(): SettingsSection = GesturesSection

    @Provides
    @IntoSet
    fun provideSyncSection(): SettingsSection = SyncSection

    @Provides
    @IntoSet
    fun provideRegistraSection(): SettingsSection = RegistraSection

    @Provides
    @IntoSet
    fun provideUpdatesSection(): SettingsSection = UpdatesSection

    @Provides
    @IntoSet
    fun provideBackupSection(): SettingsSection = BackupSection
}
