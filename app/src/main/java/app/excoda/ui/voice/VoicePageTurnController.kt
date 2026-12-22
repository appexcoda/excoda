package app.excoda.ui.voice

import app.excoda.ui.gestures.Consent
import app.excoda.ui.gestures.ToggleOutcome
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import java.util.concurrent.Callable
import java.util.concurrent.ExecutionException
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

class VoicePageTurnController(
    private val host: VoicePageTurnHost,
    private val source: VoiceEngineSource,
    private val consent: Consent,
    private val supportTimeout: Duration = 5.seconds,
) {
    private val probeExecutor = PROBE_EXECUTOR

    private val mutableSupported = MutableStateFlow(false)
    val isSupported: StateFlow<Boolean> = mutableSupported

    private val mutableEnabled = MutableStateFlow(false)
    val isEnabled: StateFlow<Boolean> = mutableEnabled

    suspend fun detectSupport() {
        val supported = withContext(Dispatchers.IO) {
            val probe = probeExecutor.submit(Callable { source.isSupported() })
            try {
                probe.await(supportTimeout)
            } catch (bound: TimeoutException) {
                probe.cancel(true)
                VoiceLog.w(VoiceLog.TAG, "Support probe gave no answer in $supportTimeout", bound)
                false
            } catch (probeFailure: ExecutionException) {
                probe.cancel(true)
                VoiceLog.e(VoiceLog.TAG, "Support probe failed", probeFailure.cause ?: probeFailure)
                false
            } catch (waiter: CancellationException) {
                probe.cancel(true)
                throw waiter
            }
        }
        mutableSupported.value = supported
        if (!supported) disable()
    }

    fun enable() {
        if (!mutableSupported.value) return
        mutableEnabled.value = true
    }

    fun disable() {
        mutableEnabled.value = false
        host.setEnabled(false)
    }

    suspend fun requestToggle(): ToggleOutcome {
        if (!consent.consentGiven()) return ToggleOutcome.ConsentRequired
        if (mutableEnabled.value) disable() else enable()
        return ToggleOutcome.Toggled
    }

    suspend fun acceptConsentAndEnable(): ToggleOutcome {
        consent.recordConsent()
        enable()
        return ToggleOutcome.Toggled
    }

    private companion object {
        val PROBE_EXECUTOR: ExecutorService = Executors.newFixedThreadPool(PROBE_POOL_SIZE) { runnable ->
            Thread(runnable).apply {
                isDaemon = true
                name = "voice-support-probe"
            }
        }

        const val PROBE_POOL_SIZE = 1
    }
}

private suspend fun Future<Boolean>.await(bound: Duration): Boolean = runInterruptible {
    get(bound.inWholeMilliseconds, TimeUnit.MILLISECONDS)
}
