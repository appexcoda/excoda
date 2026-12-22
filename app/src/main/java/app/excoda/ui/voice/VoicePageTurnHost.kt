package app.excoda.ui.voice

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicReference
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class VoicePageTurnHost(
    private val scope: CoroutineScope,
    private val mainDispatcher: CoroutineDispatcher,
    private val source: VoiceEngineSource,
    private val retryDelay: Duration = 250.milliseconds,
    private val maxRetryDelay: Duration = 2.seconds,
    private val sessionLimit: Duration = 30.seconds,
    private val heartbeatLimit: Duration = 10.seconds,
    private val prepareLimit: Duration = 30.seconds,
    private val budgetResetDelay: Duration = 20.seconds,
    private val maxInterruptions: Int = 5,
) {
    private val mutableEnabled = MutableStateFlow(false)
    val isEnabled: StateFlow<Boolean> = mutableEnabled

    private val mutableListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = mutableListening

    private val pageTurnHandler = AtomicReference<((VoiceCommand) -> Unit)?>(null)
    private val failureListener = AtomicReference<((VoiceFailure) -> Unit)?>(null)

    private var generation = 0
    private var engine: VoiceEngine? = null
    private var sessionOpen = false
    private var sessionProven = false
    private var sessionSpent = false
    private var sawDownloadProgress = false
    private var interruptions = 0
    private var restartJob: Job? = null
    private var watchdogJob: Job? = null
    private var prepareBoundJob: Job? = null
    private var budgetResetJob: Job? = null

    fun setEnabled(enabled: Boolean) {
        if (mutableEnabled.value == enabled) return
        if (enabled) {
            mutableEnabled.value = true
            start()
        } else {
            stop(null)
        }
    }

    fun setPageTurnHandler(handler: (VoiceCommand) -> Unit) {
        pageTurnHandler.set(handler)
    }

    fun clearPageTurnHandler() {
        pageTurnHandler.set(null)
    }

    fun setFailureListener(listener: (VoiceFailure) -> Unit) {
        failureListener.set(listener)
    }

    fun clearFailureListener() {
        failureListener.set(null)
    }

    private fun start() {
        sawDownloadProgress = false
        val owned = ++generation
        val created = try {
            source.create { event -> if (generation == owned) onEvent(event) }
        } catch (createFailure: UnsupportedOperationException) {
            VoiceLog.e(VOICE, "On-device engine refused to build", createFailure)
            stop(VoiceFailure.Unavailable)
            return
        }
        engine = created
        VoiceLog.i(VOICE, "Engine prepared")
        armPrepareBound()
        created.prepare()
    }

    private fun stop(failure: VoiceFailure?) {
        mutableEnabled.value = false
        restartJob?.cancel()
        restartJob = null
        watchdogJob?.cancel()
        watchdogJob = null
        endPrepareBound()
        budgetResetJob?.cancel()
        budgetResetJob = null
        generation++
        engine?.destroy()
        engine = null
        sessionOpen = false
        sessionProven = false
        mutableListening.value = false
        interruptions = 0
        VoiceLog.i(VOICE, "Engine released")
        if (failure != null) failureListener.get()?.invoke(failure)
    }

    private fun onEvent(event: VoiceEngineEvent) {
        when (event) {
            VoiceEngineEvent.Ready -> {
                endPrepareBound()
                if (!sessionOpen) openSession()
            }

            VoiceEngineEvent.DownloadScheduled -> {
                endPrepareBound()
                stop(VoiceFailure.Downloading)
            }

            VoiceEngineEvent.DownloadProgress -> {
                sawDownloadProgress = true
                if (prepareBoundJob != null) armPrepareBound()
            }

            VoiceEngineEvent.Heartbeat -> if (sessionOpen) armWatchdog(heartbeatLimit, "heartbeat")

            is VoiceEngineEvent.Heard -> onHeard(event)

            is VoiceEngineEvent.Segment -> onSegment(event.text)

            is VoiceEngineEvent.Failed -> {
                endPrepareBound()
                onFailed(event.failure)
            }
        }
    }

    private fun onSegment(text: String) {
        if (!sessionOpen) return
        interruptions = 0
        sessionProven = true
        if (!sessionSpent) {
            val command = voiceCommandOf(text)
            if (command != null) {
                sessionSpent = true
                VoiceLog.d(VOICE, "$command segment turn")
                pageTurnHandler.get()?.invoke(command)
            }
        }
        sessionSpent = false
    }

    private fun onHeard(event: VoiceEngineEvent.Heard) {
        if (!sessionOpen) return
        interruptions = 0
        sessionProven = true
        if (!sessionSpent) {
            val command = voiceCommandOf(event.text)
            if (command != null) {
                sessionSpent = true
                VoiceLog.d(VOICE, "$command heard")
                pageTurnHandler.get()?.invoke(command)
            }
        }
        if (event.final) openSession()
    }

    private fun onFailed(failure: VoiceFailure) {
        if (!sessionOpen) {
            if (failure in PERMANENT) stop(failure)
            return
        }
        closeSession()
        when (failure) {
            VoiceFailure.NoSpeech -> restartAtFloor()

            VoiceFailure.Interrupted ->
                if (sessionProven) restartAtFloor() else retryAfterBackoff()

            else -> stop(failure)
        }
    }

    private fun restartAtFloor() {
        interruptions = 0
        mutableListening.value = true
        scheduleRestart(retryDelay)
    }

    private fun openSession() {
        if (!mutableEnabled.value) return
        restartJob?.cancel()
        restartJob = null
        sessionSpent = false
        sessionProven = false
        sessionOpen = true
        mutableListening.value = true
        armWatchdog(sessionLimit, "result")
        armBudgetReset()
        engine?.start()
    }

    private fun scheduleRestart(wait: Duration) {
        restartJob?.cancel()
        restartJob = scope.launch(mainDispatcher) {
            delay(wait)
            restartJob = null
            openSession()
        }
    }

    private fun armWatchdog(bound: Duration, what: String) {
        watchdogJob?.cancel()
        watchdogJob = scope.launch(mainDispatcher) {
            delay(bound)
            onWatchdog(bound, what)
        }
    }

    private fun armPrepareBound() {
        prepareBoundJob?.cancel()
        prepareBoundJob = scope.launch(mainDispatcher) {
            delay(prepareLimit)
            onPrepareBound()
        }
    }

    private fun armBudgetReset() {
        budgetResetJob?.cancel()
        budgetResetJob = scope.launch(mainDispatcher) {
            delay(budgetResetDelay)
            if (mutableEnabled.value && sessionOpen) {
                interruptions = 0
                sessionProven = true
            }
        }
    }

    private fun onPrepareBound() {
        prepareBoundJob = null
        if (!mutableEnabled.value) return
        if (sawDownloadProgress) {
            VoiceLog.w(VOICE, "Model download gave no progress in $prepareLimit")
            stop(VoiceFailure.Downloading)
        } else {
            VoiceLog.w(VOICE, "Engine gave no support answer in $prepareLimit")
            stop(VoiceFailure.Unavailable)
        }
    }

    private fun endPrepareBound() {
        prepareBoundJob?.cancel()
        prepareBoundJob = null
    }

    private fun closeSession() {
        sessionOpen = false
        mutableListening.value = false
        watchdogJob?.cancel()
        watchdogJob = null
        budgetResetJob?.cancel()
        budgetResetJob = null
    }

    private fun retryAfterBackoff() {
        interruptions++
        if (interruptions >= maxInterruptions) {
            stop(VoiceFailure.Exhausted)
            return
        }
        val wait = backoff()
        VoiceLog.w(VOICE, "Session interrupted, restarting in $wait")
        scheduleRestart(wait)
    }

    private fun backoff(): Duration {
        var wait = retryDelay
        repeat(interruptions - 1) { wait = minOf(wait * 2, maxRetryDelay) }
        return wait
    }

    private fun onWatchdog(bound: Duration, what: String) {
        if (!mutableEnabled.value || !sessionOpen) return
        VoiceLog.w(VOICE, "Session gave no $what in $bound")
        closeSession()
        engine?.cancel()
        retryAfterBackoff()
    }

    private companion object {
        const val VOICE = "VoicePageTurns"

        val PERMANENT = setOf(VoiceFailure.Permission, VoiceFailure.Downloading, VoiceFailure.Unavailable)
    }
}
