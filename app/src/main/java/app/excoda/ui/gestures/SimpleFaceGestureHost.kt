package app.excoda.ui.gestures

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

class SimpleFaceGestureHost(
    private val scope: CoroutineScope,
    private val mainDispatcher: CoroutineDispatcher = Dispatchers.Main.immediate,
    private val cooldown: Duration = 1500.milliseconds,
) : FaceGestureHost {

    private val mutableEnabled = MutableStateFlow(false)
    override val isEnabled: StateFlow<Boolean> = mutableEnabled

    private val mutableFaceTracking = MutableStateFlow(false)
    val isFaceTracking: StateFlow<Boolean> = mutableFaceTracking

    private val lock = Any()
    private val activeCooldowns = mutableMapOf<FaceGestureType, Job>()
    private var onGestureDetected: ((FaceGestureType) -> Unit)? = null

    override fun setEnabled(enabled: Boolean) {
        synchronized(lock) {
            mutableEnabled.value = enabled
            if (!enabled) reset()
        }
        GestureLog.i("FaceGestures", "Host ${if (enabled) "enabled" else "disabled"}")
    }

    override fun setGestureHandler(handler: (FaceGestureType) -> Unit) {
        synchronized(lock) { onGestureDetected = handler }
    }

    override fun clearGestureHandler() {
        synchronized(lock) { onGestureDetected = null }
    }

    fun setFaceTracking(isTracking: Boolean) {
        synchronized(lock) {
            if (!isTracking || mutableEnabled.value) mutableFaceTracking.value = isTracking
        }
    }

    fun onGestureDetected(type: FaceGestureType, confidence: Float) {
        synchronized(lock) {
            if (!mutableEnabled.value || type in activeCooldowns) return
            GestureLog.i("FaceGestures", "Gesture ${type.name} triggered (conf=${fmt(confidence)})")
            val handler = onGestureDetected
            startCooldown(type)
            scope.launch(mainDispatcher) { handler?.invoke(type) }
        }
    }

    private fun startCooldown(type: FaceGestureType) {
        GestureLog.d("FaceGestures", "Cooldown started for ${type.name} ($cooldown)")
        val job = scope.launch(start = CoroutineStart.LAZY) {
            delay(cooldown)
            val removed = synchronized(lock) {
                if (activeCooldowns[type] === coroutineContext[Job]) {
                    activeCooldowns.remove(type)
                    true
                } else {
                    false
                }
            }
            if (removed) GestureLog.d("FaceGestures", "Cooldown expired for ${type.name}")
        }
        activeCooldowns[type] = job
        job.start()
    }

    private fun reset() {
        synchronized(lock) {
            activeCooldowns.values.forEach { it.cancel() }
            activeCooldowns.clear()
            mutableFaceTracking.value = false
            GestureLog.d("FaceGestures", "Host reset")
        }
    }
}

private fun fmt(value: Float): String = String.format(Locale.US, "%.3f", value)
