package app.excoda.ui.voice

enum class VoiceFailure {
    NoSpeech,
    Interrupted,
    Permission,
    Downloading,
    Unavailable,
    Exhausted,
}

sealed interface VoiceEngineEvent {
    data object Ready : VoiceEngineEvent
    data object DownloadScheduled : VoiceEngineEvent
    data object DownloadProgress : VoiceEngineEvent
    data object Heartbeat : VoiceEngineEvent
    data class Heard(val text: String, val final: Boolean) : VoiceEngineEvent
    data class Segment(val text: String) : VoiceEngineEvent
    data class Failed(val failure: VoiceFailure) : VoiceEngineEvent
}

interface VoiceEngine {
    fun prepare()

    fun start()

    fun cancel()

    fun destroy()
}

interface VoiceEngineSource {
    fun isSupported(): Boolean

    fun create(onEvent: (VoiceEngineEvent) -> Unit): VoiceEngine
}
