package app.excoda.di

import app.excoda.data.settings.InkWriteRegistry
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object InkModule {
    @Provides
    @Singleton
    fun provideInkWriteRegistry(@ApplicationScope scope: CoroutineScope): InkWriteRegistry = InkWriteRegistry(scope)
}
