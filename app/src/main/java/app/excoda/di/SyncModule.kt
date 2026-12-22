package app.excoda.di

import android.content.Context
import androidx.core.net.toUri
import app.excoda.data.localnet.LocalNetworkAccess
import app.excoda.data.sync.DocumentTreeDestination
import app.excoda.data.sync.SmbConnectionProbe
import app.excoda.data.sync.SmbShare
import app.excoda.data.sync.SyncConnectionProbe
import app.excoda.data.sync.SyncDestinationFactory
import app.excoda.data.sync.SyncProbeResult
import app.excoda.data.sync.SyncShareOpener
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object SyncModule {
    @Provides
    @Singleton
    fun provideSyncConnectionProbe(localNetworkAccess: LocalNetworkAccess): SyncConnectionProbe {
        val delegate = SmbConnectionProbe.openShare()
        return SyncConnectionProbe { request ->
            if (localNetworkAccess.granted()) delegate.probe(request) else SyncProbeResult.LocalNetworkNotGranted
        }
    }

    @Provides
    @Singleton
    fun provideSyncShareOpener(): SyncShareOpener = SyncShareOpener { settings ->
        val host = settings.server.trim()
        val folder = settings.remoteFolder.trim()
        val user = settings.username.trim()
        if (host.isEmpty() || folder.isEmpty() || user.isEmpty()) return@SyncShareOpener null
        SmbShare(
            host = host,
            shareName = folder,
            username = user,
            password = settings.password,
        ).apply { connect() }
    }

    @Provides
    @Singleton
    fun provideSyncDestinationFactory(@ApplicationContext context: Context) = SyncDestinationFactory { folder ->
        if (folder.isBlank()) null else DocumentTreeDestination(context.contentResolver, folder.toUri())
    }
}
