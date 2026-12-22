package app.excoda.di

import android.content.Context
import androidx.room3.Room
import app.excoda.data.db.ExcodaDatabase
import app.excoda.data.files.ContentResolverUriPermissionGranter
import app.excoda.data.files.ContentResolverWritableUriPermissionGranter
import app.excoda.data.files.ScoreFileStore
import app.excoda.data.files.UriGrantReader
import app.excoda.data.files.UriGrantSweeper
import app.excoda.data.files.UriPermissionGranter
import app.excoda.data.files.UriPermissionReleaser
import app.excoda.data.files.UriReferenceSource
import app.excoda.data.files.WritableUriPermissionGranter
import app.excoda.data.repo.LauncherRepository
import app.excoda.data.repo.LauncherRepositoryImpl
import app.excoda.data.settings.SequentialWriter
import app.excoda.ui.settings.sync.SyncFolderUriReferenceSource
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import javax.inject.Qualifier
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): ExcodaDatabase =
        Room.databaseBuilder(context, ExcodaDatabase::class.java, ExcodaDatabase.NAME)
            .fallbackToDestructiveMigration()
            .build()
}

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ApplicationScope

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class MainDispatcher

@Module
@InstallIn(SingletonComponent::class)
object CoroutineModule {
    @Provides
    @Singleton
    @ApplicationScope
    fun provideApplicationScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Provides
    @Singleton
    fun provideSettingsWriter(@ApplicationScope scope: CoroutineScope): SequentialWriter = SequentialWriter(scope)

    @Provides
    @Singleton
    @MainDispatcher
    fun provideMainDispatcher(): CoroutineDispatcher = Dispatchers.Main.immediate
}

@Module
@InstallIn(SingletonComponent::class)
interface RepositoryModule {
    @Binds
    fun bindLauncherRepository(impl: LauncherRepositoryImpl): LauncherRepository
}

@Module
@InstallIn(SingletonComponent::class)
object UriReferenceModule {
    @Provides
    @IntoSet
    fun provideScoreUriReferences(repository: LauncherRepository): UriReferenceSource =
        UriReferenceSource { repository.allScoreUris() }

    @Provides
    @IntoSet
    fun provideSyncFolderUriReferences(source: SyncFolderUriReferenceSource): UriReferenceSource = source
}

@Module
@InstallIn(SingletonComponent::class)
interface FilePermissionModule {
    @Binds
    fun bindUriPermissionGranter(impl: ContentResolverUriPermissionGranter): UriPermissionGranter

    @Binds
    fun bindWritableUriPermissionGranter(
        impl: ContentResolverWritableUriPermissionGranter,
    ): WritableUriPermissionGranter

    @Binds
    @Singleton
    fun bindUriPermissionReleaser(impl: ScoreFileStore): UriPermissionReleaser

    @Binds
    @Singleton
    fun bindUriGrantReader(impl: ScoreFileStore): UriGrantReader

    @Binds
    @Singleton
    fun bindUriGrantSweeper(impl: ScoreFileStore): UriGrantSweeper
}
