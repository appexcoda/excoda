package app.excoda.di

import android.content.Context
import app.excoda.data.settings.AppSettings
import app.excoda.ui.gestures.AppSettingsConsent
import app.excoda.ui.voice.AndroidVoiceEngineSource
import app.excoda.ui.voice.VoiceEngineSource
import app.excoda.ui.voice.VoicePageTurnController
import app.excoda.ui.voice.VoicePageTurnHost
import app.excoda.ui.voice.VoiceSettings
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object VoiceModule {
    @Provides
    @Singleton
    fun provideVoiceEngineSource(@ApplicationContext context: Context): VoiceEngineSource =
        AndroidVoiceEngineSource(context)

    @Provides
    @Singleton
    fun provideVoicePageTurnHost(
        @ApplicationScope scope: CoroutineScope,
        @MainDispatcher mainDispatcher: CoroutineDispatcher,
        source: VoiceEngineSource,
    ): VoicePageTurnHost = VoicePageTurnHost(scope, mainDispatcher, source)

    @Provides
    @Singleton
    fun provideVoiceController(
        host: VoicePageTurnHost,
        source: VoiceEngineSource,
        store: AppSettings,
    ): VoicePageTurnController = VoicePageTurnController(
        host = host,
        source = source,
        consent = AppSettingsConsent(store, VoiceSettings.SECTION_ID, VoiceSettings.CONSENT_GIVEN.id),
    )
}
