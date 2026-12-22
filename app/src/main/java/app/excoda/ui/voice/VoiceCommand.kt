package app.excoda.ui.voice

import java.util.Locale

enum class VoiceCommand {
    NextPage,
    PreviousPage,
}

private val Whitespace = Regex("\\s+")

fun voiceCommandOf(transcript: String): VoiceCommand? = transcript
    .lowercase(Locale.ROOT)
    .split(Whitespace)
    .firstNotNullOfOrNull { token -> commandWord(token.trim { !it.isLetter() }) }

private fun commandWord(word: String): VoiceCommand? = when (word) {
    "next" -> VoiceCommand.NextPage
    "back" -> VoiceCommand.PreviousPage
    else -> null
}
