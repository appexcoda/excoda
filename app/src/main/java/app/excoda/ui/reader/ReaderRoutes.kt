package app.excoda.ui.reader

import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import app.excoda.R
import app.excoda.data.files.DocumentType
import app.excoda.ui.gestures.FaceGestures
import app.excoda.ui.reader.alphatab.AlphaTabReaderScreen
import app.excoda.ui.reader.pdf.PdfReaderScreen
import app.excoda.ui.voice.VoicePageTurns

object ReaderRoutes {
    const val LAUNCHER = "launcher"
    const val READER = "reader?uri={uri}&ext={ext}&src={src}"
}

fun readerRoute(uri: String, extension: String, source: String? = null): String {
    val base = "reader?uri=${Uri.encode(uri)}&ext=${Uri.encode(extension)}"
    return if (source == null) base else "$base&src=${Uri.encode(source)}"
}

@Composable
fun ReaderHost(
    uri: String,
    extension: String,
    onDocumentFailure: (ReaderDocumentFailure) -> Unit,
    faceGestures: FaceGestures,
    voicePageTurns: VoicePageTurns,
    modifier: Modifier = Modifier,
    settingsUri: String? = null,
) {
    when (val documentType = DocumentType.fromExtension(extension)) {
        DocumentType.PDF -> PdfReaderScreen(
            uri = uri,
            onDocumentFailure = onDocumentFailure,
            modifier = modifier,
            faceGestures = faceGestures,
            voicePageTurns = voicePageTurns,
        )

        DocumentType.MSCZ -> UnopenableDocument(uri, extension, onDocumentFailure, modifier)

        DocumentType.GP,
        DocumentType.GP3,
        DocumentType.GP4,
        DocumentType.GP5,
        DocumentType.GPX,
        DocumentType.MUSICXML,
        DocumentType.XML,
        -> AlphaTabReaderScreen(
            uri = uri,
            documentType = documentType,
            onDocumentFailure = onDocumentFailure,
            modifier = modifier,
            faceGestures = faceGestures,
            voicePageTurns = voicePageTurns,
            settingsUri = settingsUri,
        )

        null -> UnopenableDocument(uri, extension, onDocumentFailure, modifier)
    }
}

@Composable
private fun UnopenableDocument(
    uri: String,
    extension: String,
    onDocumentFailure: (ReaderDocumentFailure) -> Unit,
    modifier: Modifier,
) {
    val label = stringResource(
        R.string.reader_cannot_open_named,
        readerFileLabel(uri, extension),
    )
    LaunchedEffect(label) {
        onDocumentFailure(
            ReaderDocumentFailure(uri, ReaderFailureReason.UNSUPPORTED, label),
        )
    }
    Box(modifier)
}

private fun readerFileLabel(uri: String, extension: String): String {
    val segment = uri.toUri().lastPathSegment?.takeIf { it.isNotBlank() }.orEmpty()
    val suffix = ".$extension"
    return if (segment.endsWith(suffix, ignoreCase = true)) segment else segment + suffix
}
