package app.excoda.ui.reader.alphatab

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AlphaTabModule {
    @Provides
    @Singleton
    fun provideScoreParser(): ScoreParser = ScoreParser()
}
