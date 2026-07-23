package app.excoda.core.facegestures

import app.excoda.core.logging.LxLog
import kotlinx.coroutines.CoroutineScope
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
    private val cooldown: Duration = 1500.milliseconds
) : FaceGestureHost {

    private val mutableEnabled = MutableStateFlow(false)
    override val isEnabled: StateFlow<Boolean> = mutableEnabled

    private val mutableFaceTracking = MutableStateFlow(false)
    val isFaceTracking: StateFlow<Boolean> = mutableFaceTracking

    private val lock = Any()
    private var isInCooldown = false
    private var cooldownJob: Job? = null
    private var onGestureDetected: ((FaceGestureType) -> Unit)? = null

    override fun setEnabled(enabled: Boolean) {
        synchronized(lock) {
            mutableEnabled.value = enabled
            if (!enabled) {
                reset()
            }
        }
        LxLog.i("FaceGestures", "Host ${if (enabled) "enabled" else "disabled"}")
    }

    override fun setGestureHandler(handler: (FaceGestureType) -> Unit) {
        synchronized(lock) {
            onGestureDetected = handler
        }
    }

    override fun clearGestureHandler() {
        synchronized(lock) {
            onGestureDetected = null
        }
    }

    fun setFaceTracking(isTracking: Boolean) {
        mutableFaceTracking.value = isTracking
    }

    fun onGestureDetected(type: FaceGestureType, confidence: Float) {
        synchronized(lock) {
            if (!mutableEnabled.value || isInCooldown) return

            LxLog.i("FaceGestures", "Gesture ${type.name} triggered (conf=${String.format(Locale.US, "%.3f", confidence)})")

            val handler = onGestureDetected
            scope.launch(Dispatchers.Main) {
                handler?.invoke(type)
            }

            startCooldown()
        }
    }

    private fun startCooldown() {
        cooldownJob?.cancel()
        isInCooldown = true
        LxLog.d("FaceGestures", "Cooldown started ($cooldown)")

        cooldownJob = scope.launch {
            delay(cooldown)
            synchronized(lock) {
                isInCooldown = false
            }
            LxLog.d("FaceGestures", "Cooldown expired, ready for next gesture")
        }
    }

    fun reset() {
        synchronized(lock) {
            cooldownJob?.cancel()
            isInCooldown = false
            mutableFaceTracking.value = false
            LxLog.d("FaceGestures", "Host reset")
        }
    }
}