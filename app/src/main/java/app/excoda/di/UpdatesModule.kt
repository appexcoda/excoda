package app.excoda.di

import android.content.Context
import app.excoda.data.updates.HttpUpdateRepository
import app.excoda.data.updates.InstalledVersion
import app.excoda.data.updates.PackageManagerVersion
import app.excoda.data.updates.UpdateRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import javax.inject.Singleton
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.toJavaDuration

@Module
@InstallIn(SingletonComponent::class)
object UpdatesModule {

    @Provides
    @Singleton
    fun provideUpdateRepository(): UpdateRepository = HttpUpdateRepository(
        client = OkHttpClient.Builder()
            .connectTimeout(CHECK_TIMEOUT.toJavaDuration())
            .readTimeout(CHECK_TIMEOUT.toJavaDuration())
            .callTimeout(CHECK_TIMEOUT.toJavaDuration())
            .build(),
        endpoint = LATEST_RELEASE_URL.toHttpUrl(),
        timeout = CHECK_TIMEOUT,
    )

    @Provides
    @Singleton
    fun provideInstalledVersion(@ApplicationContext context: Context): InstalledVersion = PackageManagerVersion(context)

    private const val LATEST_RELEASE_URL =
        "https://api.github.com/repos/appexcoda/excoda/releases/latest"
    private val CHECK_TIMEOUT: Duration = 10.seconds
}
