package app.excoda.ui.launcher

import androidx.core.net.toUri
import androidx.lifecycle.SavedStateHandle
import app.excoda.data.registra.MsczOpenResult
import app.excoda.data.registra.MsczOpener
import app.excoda.ui.MsczOpenGate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

internal class MsczOpenEngine(
    private val opener: MsczOpener,
    private val savedStateHandle: SavedStateHandle,
    private val scope: CoroutineScope,
    private val sendEvent: suspend (LauncherEvent) -> Unit,
    private val report: (LauncherSnackbar) -> Unit,
    private val onOpeningChange: (String?) -> Unit,
) {
    private companion object {
        const val PENDING_KEY = "launcher.pendingMsczOpen"
        const val MUSICXML_EXTENSION = "musicxml"
    }

    private val gate = MsczOpenGate()
    private var opening: String? = null
    private var token = 0

    fun invalidate() {
        token++
    }

    fun restore() {
        savedStateHandle.get<String>(PENDING_KEY)?.takeIf { it.isNotEmpty() }?.let(::open)
    }

    fun open(source: String) {
        scope.launch {
            val opened = gate.open(source) {
                val admitted = ++token
                setOpening(source)
                savedStateHandle[PENDING_KEY] = source
                admitted to opener.open(source.toUri())
            } ?: return@launch
            val (admitted, result) = opened
            if (opening == source) setOpening(null)
            if (savedStateHandle.get<String>(PENDING_KEY) == source) savedStateHandle[PENDING_KEY] = null
            if (admitted == token) {
                when (result) {
                    is MsczOpenResult.Opened ->
                        sendEvent(LauncherEvent.OpenDocument(result.uri, MUSICXML_EXTENSION, result.source))

                    is MsczOpenResult.Snackbar -> report(msczSnackbar(result))
                }
            }
        }
    }

    private fun setOpening(source: String?) {
        opening = source
        onOpeningChange(source)
    }

    private fun msczSnackbar(result: MsczOpenResult.Snackbar): LauncherSnackbar = when (result) {
        MsczOpenResult.NotConfigured -> LauncherSnackbar.MsczNotConfigured
        is MsczOpenResult.Failed -> LauncherSnackbar.MsczFailed(result.reason, result.detail)
    }
}
