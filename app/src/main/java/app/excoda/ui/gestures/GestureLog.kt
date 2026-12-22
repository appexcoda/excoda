package app.excoda.ui.gestures

import android.util.Log

internal object GestureLog {

    enum class Level { DEBUG, INFO, WARN, ERROR }

    fun interface Writer {
        fun log(level: Level, tag: String, message: String, throwable: Throwable?)
    }

    var writer: Writer = AndroidLogWriter

    fun d(tag: String, message: String) = writer.log(Level.DEBUG, tag, message, null)

    fun i(tag: String, message: String) = writer.log(Level.INFO, tag, message, null)

    fun w(tag: String, message: String, throwable: Throwable? = null) = writer.log(Level.WARN, tag, message, throwable)

    fun e(tag: String, message: String, throwable: Throwable? = null) = writer.log(Level.ERROR, tag, message, throwable)
}

private object AndroidLogWriter : GestureLog.Writer {

    private const val TAG = "FaceGestures"

    override fun log(level: GestureLog.Level, tag: String, message: String, throwable: Throwable?) {
        val text = "$tag: $message"
        when (level) {
            GestureLog.Level.DEBUG -> Log.d(TAG, text, throwable)
            GestureLog.Level.INFO -> Log.i(TAG, text, throwable)
            GestureLog.Level.WARN -> Log.w(TAG, text, throwable)
            GestureLog.Level.ERROR -> Log.e(TAG, text, throwable)
        }
    }
}
