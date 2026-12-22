package app.excoda.ui.reader.pdf

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.excoda.R
import app.excoda.ui.gestures.FaceGestures
import app.excoda.ui.reader.VoiceToolbarTokens
import app.excoda.ui.reader.VoiceToolbarWiring
import app.excoda.ui.reader.chrome.ChipActiveColors
import app.excoda.ui.reader.chrome.ReaderToolbarSlot
import app.excoda.ui.theme.selectedTabPillColors
import app.excoda.ui.voice.VoicePageTurns
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
internal fun pdfReaderToolbarSlots(
    navigator: PdfReaderNavigator,
    scope: CoroutineScope,
    onGoToPage: () -> Unit,
    onSettings: () -> Unit,
    onAnnotate: () -> Unit,
    onToggleAnnotations: () -> Unit,
    onStripAnnotations: () -> Unit,
    onCrop: () -> Unit,
    cropActive: Boolean,
    onHideToolbar: () -> Unit,
    faceGestures: FaceGestures,
    gesturesConfigured: Boolean,
    onToggleGestures: () -> Unit,
    voice: VoicePageTurns,
    onToggleVoice: () -> Unit,
    annotationsVisible: Boolean,
): List<ReaderToolbarSlot> {
    val gesturesEnabled by faceGestures.controller.isEnabled.collectAsStateWithLifecycle()
    val faceTracked by faceGestures.host.isFaceTracking.collectAsStateWithLifecycle()
    val voiceOn by voice.controller.isEnabled.collectAsStateWithLifecycle()
    val voiceListening by voice.host.isListening.collectAsStateWithLifecycle()
    val voiceSupported by voice.controller.isSupported.collectAsStateWithLifecycle()
    return PdfToolbarSlots.build(
        activeChipColors = ChipActiveColors(selectedTabPillColors()),
        labels = PdfToolbarLabels(
            firstPage = stringResource(R.string.reader_page_first_cd),
            previousPage = stringResource(R.string.reader_page_previous_cd),
            pageIndicator = stringResource(R.string.reader_page_indicator_cd),
            nextPage = stringResource(R.string.reader_page_next_cd),
            lastPage = stringResource(R.string.reader_page_last_cd),
            settings = stringResource(R.string.reader_pdf_settings_cd),
            annotate = stringResource(R.string.reader_annotate_cd),
            toggleAnnotations = stringResource(R.string.reader_toggle_annotations_cd),
            gestures = stringResource(R.string.reader_gestures_cd),
            voice = stringResource(R.string.reader_voice_cd),
            voiceOn = stringResource(R.string.reader_voice_state_on),
            voiceOff = stringResource(R.string.reader_voice_state_off),
            voiceUnavailable = stringResource(R.string.reader_voice_state_unavailable),
            stripAnnotations = stringResource(R.string.reader_strip_annotations_cd),
            crop = stringResource(R.string.reader_crop_cd),
            hideToolbar = stringResource(R.string.reader_hide_toolbar_cd),
        ),
        actions = PdfToolbarActions(
            onFirstPage = { scope.launch { navigator.first() } },
            onPreviousPage = { scope.launch { navigator.previous() } },
            onNextPage = { scope.launch { navigator.next() } },
            onLastPage = { scope.launch { navigator.last() } },
            onSettings = onSettings,
            onAnnotate = onAnnotate,
            onToggleAnnotations = onToggleAnnotations,
            onStripAnnotations = onStripAnnotations,
            onCrop = onCrop,
        ),
        currentPage = navigator.currentPage,
        pagesPerRow = navigator.pagesPerRow,
        pageCount = navigator.pageCount,
        onGoToPage = onGoToPage,
        onHideToolbar = onHideToolbar,
        gesturesEnabled = gesturesEnabled,
        gesturesConfigured = gesturesConfigured,
        faceTracked = faceTracked,
        onToggleGestures = onToggleGestures,
        voice = VoiceToolbarWiring(
            on = voiceOn,
            listening = voiceListening,
            supported = voiceSupported,
            waitingTint = MaterialTheme.colorScheme.primary.copy(alpha = VoiceToolbarTokens.WAITING_CONTENT_ALPHA),
            onToggle = onToggleVoice,
        ),
        annotationsVisible = annotationsVisible,
        cropActive = cropActive,
    )
}
