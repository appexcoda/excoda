package app.excoda.di

import android.content.Context
import app.excoda.data.files.ScoreFileStore
import app.excoda.data.localnet.LocalNetworkAccess
import app.excoda.data.registra.FileProviderPreviewUriIssuer
import app.excoda.data.registra.PreviewUriIssuer
import app.excoda.data.registra.RegistraCertificateStore
import app.excoda.data.registra.RegistraRepository
import app.excoda.data.registra.RegistraRepositoryImpl
import app.excoda.data.settings.AppSettings
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import kotlin.time.Duration.Companion.seconds

@Module
@InstallIn(SingletonComponent::class)
object RegistraModule {

    @Provides
    @Singleton
    fun provideRegistraRepository(
        @ApplicationContext context: Context,
        store: AppSettings,
        certificateStore: RegistraCertificateStore,
        fileStore: ScoreFileStore,
        localNetworkAccess: LocalNetworkAccess,
    ): RegistraRepository = RegistraRepositoryImpl(
        context = context,
        store = store,
        certificateStore = certificateStore,
        fileStore = fileStore,
        localNetworkAccess = localNetworkAccess,
        defaultCallTimeout = CALL_TIMEOUT,
    )

    @Provides
    @Singleton
    fun providePreviewUriIssuer(impl: FileProviderPreviewUriIssuer): PreviewUriIssuer = impl

    private val CALL_TIMEOUT = 60.seconds
}
