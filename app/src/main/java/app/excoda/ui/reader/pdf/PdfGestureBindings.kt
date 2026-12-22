package app.excoda.ui.reader.pdf

import androidx.compose.runtime.Composable
import app.excoda.ui.gestures.FaceGestureType
import app.excoda.ui.gestures.FaceGestures
import app.excoda.ui.reader.GesturePageTurnEffect
import app.excoda.ui.reader.VoicePageTurnEffect
import app.excoda.ui.voice.VoicePageTurns
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
internal fun PdfPageTurnBindings(
    faceGestures: FaceGestures,
    navigator: PdfReaderNavigator,
    scope: CoroutineScope,
    forwardGesture: FaceGestureType,
    backwardGesture: FaceGestureType,
    suppress: Boolean,
) {
    GesturePageTurnEffect(
        host = faceGestures.host,
        forwardGesture = forwardGesture,
        backwardGesture = backwardGesture,
        suppressed = suppress,
        onNextPage = { scope.launch { navigator.next() } },
        onPreviousPage = { scope.launch { navigator.previous() } },
    )
}

@Composable
internal fun PdfVoicePageTurnBindings(
    voice: VoicePageTurns,
    navigator: PdfReaderNavigator,
    scope: CoroutineScope,
    suppress: Boolean,
) {
    VoicePageTurnEffect(
        host = voice.host,
        suppressed = suppress,
        onNextPage = { scope.launch { navigator.next() } },
        onPreviousPage = { scope.launch { navigator.previous() } },
    )
}
