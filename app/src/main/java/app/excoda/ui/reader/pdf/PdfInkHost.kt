package app.excoda.ui.reader.pdf

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.systemGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.excoda.R
import app.excoda.data.ink.InkStroke
import app.excoda.data.ink.PdfTextNote
import app.excoda.ui.reader.chrome.InkConfirmDialog
import app.excoda.ui.reader.chrome.InkDeleteButton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

internal object PdfInkHostTokens {
    const val LAYER = "inkLayer"
    const val NOTE_EDITOR_FIELD = "noteEditorField"
    const val NOTE_EDITOR_BOX = "noteEditorBox"
    const val NOTE_EDITOR_GRIP = "noteEditorGrip"
    const val NOTE_EDITOR_BAR = "noteEditorBar"
    const val MIN_FIELD_WIDTH_PX = 120f
    const val FIELD_MARGIN_PX = 24f
    val SELECTION_SLOP: Dp = 24.dp
}

internal class PdfInkScreenState {
    var selectionAnchor by mutableStateOf<InkPoint?>(null)
    var editorBounds by mutableStateOf<Rect?>(null)
    var pageAreaRoot by mutableStateOf(Offset.Zero)
}

internal class PdfInkContent(
    val annotating: Boolean,
    val visible: Boolean,
    val strokes: List<InkStroke>,
    val mark: InkStroke?,
    val pending: List<InkStroke>,
    val hidden: Set<String>,
    val selectedId: String?,
    val selectionAnchor: InkPoint?,
    val mapper: PdfInkMapper,
    val navigation: PdfInkNavigation,
    val viewport: () -> InkViewport,
    val scope: CoroutineScope,
    val selectionSlop: (zoom: Float) -> Float,
    val onStroke: (InkMark) -> Unit,
    val onProgress: (InkMark?) -> Unit,
    val onTap: (offset: Offset, slopPdf: Float) -> Unit,
    val onTapOffPage: (offset: Offset) -> Unit,
    val onDelete: () -> Unit,
    val noteRows: List<PdfTextNote>,
    val notePending: List<PdfTextNote>,
    val noteHidden: Set<String>,
    val noteSelectedId: String?,
    val textMeasurer: TextMeasurer,
    val editorBounds: Rect?,
    val pageAreaRoot: Offset,
    val onEditorBounds: (Rect?) -> Unit,
    val onPageAreaPositioned: (Offset) -> Unit,
    val noteCandidates: (page: Int) -> List<NoteCandidate>,
) {
    fun zoom(): Float = viewport().zoom

    fun tapSlopPdf(): Float = selectionSlop(zoom())
}

@Composable
internal fun Modifier.pdfInkPageGestures(
    annotating: Boolean,
    mapper: PdfInkMapper,
    navigation: PdfInkNavigation,
    scope: CoroutineScope,
    onStroke: (InkMark) -> Unit,
    onProgress: (InkMark?) -> Unit,
    onTap: (Offset) -> Unit,
    onOffPageTap: (Offset) -> Unit = {},
): Modifier {
    val viewConfiguration = LocalViewConfiguration.current
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val systemGestures = WindowInsets.systemGestures
    val edgeInsets = InkEdgeInsets(
        left = systemGestures.getLeft(density, layoutDirection).toFloat(),
        right = systemGestures.getRight(density, layoutDirection).toFloat(),
    )
    val latestOnStroke by rememberUpdatedState(onStroke)
    val latestOnTap by rememberUpdatedState(onTap)
    val latestOnOffPageTap by rememberUpdatedState(onOffPageTap)
    val latestOnProgress by rememberUpdatedState(onProgress)
    return pdfInkGestures(
        enabled = annotating,
        viewConfiguration = viewConfiguration,
        edgeInsets = edgeInsets,
        pointAt = mapper::pointAt,
        onStroke = { latestOnStroke(it) },
        onTap = { latestOnTap(it) },
        onOffPageTap = { latestOnOffPageTap(it) },
        onProgress = { latestOnProgress(it) },
        onTwoFinger = { pan, centroid, zoomFactor ->
            scope.launch { navigation.apply(pan, centroid, zoomFactor) }
        },
    )
}

internal fun inkedPages(
    strokes: List<InkStroke>,
    mark: InkStroke?,
    pending: List<InkStroke>,
    laidOut: Set<Int>,
    notes: List<PdfTextNote> = emptyList(),
): Set<Int> = (
    strokes.map { it.page } +
        pending.map { it.page } +
        notes.map { it.page } +
        listOfNotNull(mark?.page)
    ).intersect(laidOut)

@Composable
internal fun BoxScope.PdfInkOverlay(
    strokes: List<InkStroke>,
    mark: InkStroke?,
    pending: List<InkStroke>,
    hidden: Set<String>,
    laidOutPages: Set<Int>,
    visible: Boolean,
    selectedId: String?,
    mapper: PdfInkMapper,
    viewport: () -> InkViewport,
    noteRows: List<PdfTextNote>,
    notePending: List<PdfTextNote>,
    noteSelectedId: String?,
    textMeasurer: TextMeasurer,
    noteHidden: Set<String>,
    editingNoteId: String? = null,
    tagged: Boolean = true,
    clip: Modifier = Modifier,
) {
    val notes = visibleNotes(noteRows, notePending, noteHidden, editingNoteId)
    val pages = inkedPages(strokes, mark, pending, laidOutPages, notes)
    val layerModifier = if (tagged) {
        Modifier.matchParentSize().testTag(PdfInkHostTokens.LAYER)
    } else {
        Modifier.matchParentSize()
    }.then(clip)
    PdfInkLayer(
        strokes = visibleStrokes(strokes, mark, pending, hidden),
        viewport = viewport,
        transforms = { _ -> mapper.transforms(pages) },
        selectedId = selectedId,
        visible = visible,
        notes = notes,
        noteSelectedId = noteSelectedId,
        textMeasurer = textMeasurer,
        modifier = layerModifier,
    )
}

@Composable
internal fun BoxScope.PdfInkSelectionOverlay(
    laidOutPages: Set<Int>,
    container: IntSize,
    selectedId: String?,
    selectionAnchor: InkPoint?,
    mapper: PdfInkMapper,
    viewport: () -> InkViewport,
    onDelete: () -> Unit,
) {
    if (selectedId != null && selectionAnchor != null && selectionAnchor.page in laidOutPages) {
        InkDeleteButton(
            position = {
                viewport()
                mapper.offsetOf(selectionAnchor)
            },
            container = container,
            onDelete = onDelete,
        )
    }
}

internal class PdfInkConfirms {
    var stripVisible by mutableStateOf(false)
    var clearVisible by mutableStateOf(false)
}

@Composable
internal fun PdfInkConfirmHost(
    confirms: PdfInkConfirms,
    twoPages: Boolean,
    viewPages: List<Int>,
    onClearView: (List<Int>) -> Unit,
    onStripAllInk: () -> Unit,
) {
    if (confirms.stripVisible) {
        InkConfirmDialog(
            title = stringResource(R.string.reader_ink_strip_title),
            body = stringResource(R.string.reader_ink_strip_body),
            onConfirm = {
                confirms.stripVisible = false
                onStripAllInk()
            },
            onDismiss = { confirms.stripVisible = false },
        )
    }
    if (confirms.clearVisible) {
        PdfInkClearDialog(
            twoPages = twoPages,
            onClear = {
                confirms.clearVisible = false
                onClearView(viewPages)
            },
            onDismiss = { confirms.clearVisible = false },
        )
    }
}

@Composable
internal fun PdfInkClearDialog(twoPages: Boolean, onClear: () -> Unit, onDismiss: () -> Unit) {
    val title = if (twoPages) R.string.reader_ink_clear_title_spread else R.string.reader_ink_clear_title_page
    val body = if (twoPages) R.string.reader_ink_clear_body_spread else R.string.reader_ink_clear_body_page
    InkConfirmDialog(
        title = stringResource(title),
        body = stringResource(body),
        onConfirm = onClear,
        onDismiss = onDismiss,
    )
}
