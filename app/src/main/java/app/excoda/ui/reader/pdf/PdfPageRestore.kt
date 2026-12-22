package app.excoda.ui.reader.pdf

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

internal class PdfPageRestore(private val sink: (Int) -> Unit, val target: Int?) {
    var applied: Boolean by mutableStateOf(target == null)
        private set

    var repositioned: Boolean by mutableStateOf(target == null)
        private set

    var settled: Boolean by mutableStateOf(target == null)
        private set

    val showing: Boolean get() = applied && repositioned && settled

    fun markApplied() {
        applied = true
    }

    fun markRepositioned() {
        repositioned = true
    }

    fun markSettled() {
        settled = true
    }

    fun onPageChanged(page: Int) {
        if (applied) sink(page)
    }
}

internal class PdfSessionGate(startOpen: Boolean = false) {
    var open by mutableStateOf(startOpen)
        private set

    fun onFrame(restoreShowing: Boolean, firstPainted: Boolean) {
        if (restoreShowing && firstPainted) {
            open = true
        }
    }
}
