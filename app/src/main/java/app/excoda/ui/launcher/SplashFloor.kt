package app.excoda.ui.launcher

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

internal class SplashFloor(private val scope: CoroutineScope, private val uiState: StateFlow<LauncherUiState>) {
    private var job: Job? = null
    private val _done = MutableStateFlow(false)
    val done: StateFlow<Boolean> = _done.asStateFlow()

    fun onLauncherComposed() {
        if (job != null) return
        job = scope.launch {
            uiState.first { it.ready }
            delay(MINIMUM)
            _done.value = true
        }
    }

    private companion object {
        val MINIMUM: Duration = 1_000.milliseconds
    }
}
