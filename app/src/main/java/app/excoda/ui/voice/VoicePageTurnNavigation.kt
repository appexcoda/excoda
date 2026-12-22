package app.excoda.ui.voice

fun voicePageTurnHandler(
    playbackActive: Boolean = false,
    suppressed: Boolean = false,
    onNextPage: () -> Unit,
    onPreviousPage: () -> Unit,
): (VoiceCommand) -> Unit {
    if (suppressed || playbackActive) {
        return { command ->
            val cause = if (suppressed) "annotate mode" else "playback"
            VoiceLog.d(VoiceLog.TAG, "$command suppressed while $cause runs")
        }
    }
    return { command ->
        when (command) {
            VoiceCommand.NextPage -> onNextPage()
            VoiceCommand.PreviousPage -> onPreviousPage()
        }
    }
}
