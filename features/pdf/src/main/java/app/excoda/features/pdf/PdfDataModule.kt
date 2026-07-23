package app.excoda.features.pdf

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
object PdfDataModule {

    @Provides
    @Singleton
    fun providePdfDatabase(
        @ApplicationContext context: Context
    ): PdfDatabase {
        return context.buildAnnotationDatabase(
            "pdf_annotations.db",
            *PdfAnnotationMigrations.ALL
        )
    }

    @Provides
    @Singleton
    fun provideAnnotationDao(database: PdfDatabase): AnnotationDao {
        return database.annotationDao()
    }
}
