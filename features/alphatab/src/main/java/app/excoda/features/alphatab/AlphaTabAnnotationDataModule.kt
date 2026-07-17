package app.excoda.features.alphatab

import android.content.Context
import app.excoda.core.annotations.buildAnnotationDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AlphaTabAnnotationDataModule {

    @Provides
    @Singleton
    fun provideAlphaTabAnnotationDatabase(
        @ApplicationContext context: Context
    ): AlphaTabAnnotationDatabase {
        return context.buildAnnotationDatabase(
            "alphatab_annotations.db",
            *AlphaTabAnnotationMigrations.ALL
        )
    }

    @Provides
    @Singleton
    fun provideAlphaTabAnnotationDao(database: AlphaTabAnnotationDatabase): AlphaTabAnnotationDao {
        return database.annotationDao()
    }
}
