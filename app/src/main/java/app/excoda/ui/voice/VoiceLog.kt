package app.excoda.ui.voice

import android.util.Log

internal object VoiceLog {

    const val TAG = "VoicePageTurns"

    enum class Level { DEBUG, INFO, WARN, ERROR }

    fun interface Writer {
        fun log(level: Level, tag: String, message: String, throwable: Throwable?)
    }

    var writer: Writer = AndroidVoiceLogWriter

    fun d(tag: String, message: String) = writer.log(Level.DEBUG, tag, message, null)

    fun i(tag: String, message: String) = writer.log(Level.INFO, tag, message, null)

    fun w(tag: String, message: String) = writer.log(Level.WARN, tag, message, null)

    fun w(tag: String, message: String, throwable: Throwable) = writer.log(Level.WARN, tag, message, throwable)

    fun e(tag: String, message: String) = writer.log(Level.ERROR, tag, message, null)

    fun e(tag: String, message: String, throwable: Throwable) = writer.log(Level.ERROR, tag, message, throwable)
}

private object AndroidVoiceLogWriter : VoiceLog.Writer {

    override fun log(level: VoiceLog.Level, tag: String, message: String, throwable: Throwable?) {
        val text = if (tag == VoiceLog.TAG) message else "$tag: $message"
        when (level) {
            VoiceLog.Level.DEBUG -> Log.d(VoiceLog.TAG, text, throwable)
            VoiceLog.Level.INFO -> Log.i(VoiceLog.TAG, text, throwable)
            VoiceLog.Level.WARN -> Log.w(VoiceLog.TAG, text, throwable)
            VoiceLog.Level.ERROR -> Log.e(VoiceLog.TAG, text, throwable)
        }
    }
}
