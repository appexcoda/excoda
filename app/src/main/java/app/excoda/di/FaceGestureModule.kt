package app.excoda.di

import app.excoda.data.settings.AppSettings
import app.excoda.ui.gestures.AppSettingsConsent
import app.excoda.ui.gestures.Consent
import app.excoda.ui.gestures.FaceGestureController
import app.excoda.ui.gestures.FaceGestureHost
import app.excoda.ui.gestures.GestureConfig
import app.excoda.ui.gestures.GestureController
import app.excoda.ui.gestures.SimpleFaceGestureHost
import app.excoda.ui.gestures.SimpleGestureFilter
import app.excoda.ui.settings.gestures.GestureSettingsRegistry
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object FaceGestureModule {
    @Provides
    @Singleton
    fun provideGestureConfig(): GestureConfig = GestureConfig()

    @Provides
    @Singleton
    fun provideGestureFilter(config: GestureConfig): SimpleGestureFilter = SimpleGestureFilter(config)

    @Provides
    @Singleton
    fun provideFaceGestureHost(
        @ApplicationScope scope: CoroutineScope,
        @MainDispatcher mainDispatcher: CoroutineDispatcher,
    ): SimpleFaceGestureHost = SimpleFaceGestureHost(scope, mainDispatcher)

    @Provides
    @Singleton
    fun provideAppSettingsConsent(store: AppSettings): AppSettingsConsent = AppSettingsConsent(
        store = store,
        sectionId = GestureSettingsRegistry.SECTION_ID,
        valueId = GestureSettingsRegistry.GESTURE_CONSENT_GIVEN.id,
    )
}

@Module
@InstallIn(SingletonComponent::class)
interface FaceGestureBindings {
    @Binds
    fun bindFaceGestureHost(impl: SimpleFaceGestureHost): FaceGestureHost

    @Binds
    fun bindConsent(impl: AppSettingsConsent): Consent

    @Binds
    @Singleton
    fun bindFaceGestureController(impl: GestureController): FaceGestureController
}
