package app.excoda.data.sync

import app.excoda.data.localnet.LocalNetworkAccess
import app.excoda.data.settings.AppSettings
import app.excoda.di.ApplicationScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

enum class SyncPhase { Idle, Running, Failed }

data class SyncRunState(val phase: SyncPhase = SyncPhase.Idle, val errorName: String? = null)

fun interface SyncDestinationFactory {
    fun create(folder: String): SyncDestination?
}

fun interface SyncShareOpener {
    suspend fun open(settings: SyncSettings): SyncShare?
}

@Singleton
class SyncCoordinator @Inject constructor(
    private val store: AppSettings,
    private val shareOpener: SyncShareOpener,
    private val destinationFactory: SyncDestinationFactory,
    private val localNetworkAccess: LocalNetworkAccess,
    @ApplicationScope private val applicationScope: CoroutineScope,
) {
    private val mutableState = MutableStateFlow(SyncRunState())

    private val startLock = Any()

    private var failureClaimed = false

    val state: StateFlow<SyncRunState> = mutableState.asStateFlow()

    fun start() {
        synchronized(startLock) {
            if (mutableState.value.phase == SyncPhase.Running) return
            failureClaimed = false
            mutableState.value = SyncRunState(phase = SyncPhase.Running)
        }
        applicationScope.launch { runOnce() }
    }

    fun claimFailure(observed: SyncRunState): Boolean = synchronized(startLock) {
        if (observed.phase != SyncPhase.Failed || observed != mutableState.value || failureClaimed) {
            false
        } else {
            failureClaimed = true
            true
        }
    }

    @Suppress("TooGenericExceptionCaught")
    private suspend fun runOnce() {
        if (!localNetworkAccess.granted()) {
            fail(LOCAL_NETWORK_NOT_GRANTED)
            return
        }
        try {
            val settings = readSyncSettings(store)
            val folder = settings.localFolder.takeIf { settings.usable }
            val destination = folder?.let { destinationFactory.create(it) }
            if (folder == null || destination == null) {
                fail(NOT_CONFIGURED)
                return
            }
            settle(
                SyncEngine(
                    openShare = { shareOpener.open(settings) },
                    destination = destination,
                ).sync(),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            fail(e.javaClass.simpleName)
        }
    }

    private fun settle(summary: SyncSummary) {
        mutableState.value = if (summary.ok) {
            SyncRunState()
        } else {
            SyncRunState(phase = SyncPhase.Failed, errorName = summary.failed.first().errorName)
        }
    }

    private fun fail(errorName: String) {
        mutableState.value = SyncRunState(phase = SyncPhase.Failed, errorName = errorName)
    }

    companion object {
        private const val NOT_CONFIGURED = "SyncNotConfigured"
        const val LOCAL_NETWORK_NOT_GRANTED = "SyncLocalNetworkNotGranted"
    }
}
