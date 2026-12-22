package app.excoda.ui.voice

import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class VoicePageTurns @Inject constructor(val controller: VoicePageTurnController, val host: VoicePageTurnHost)
