package app.excoda.ui.reader.alphatab

class LoopRestartLatch {
    private var latched = false

    val isLatched: Boolean get() = latched

    fun arm() {
        latched = true
    }

    fun release() {
        latched = false
    }

    fun onPlayerState(playing: Boolean): Boolean {
        if (latched && !playing) return false
        latched = false
        return true
    }
}
