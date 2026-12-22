package app.excoda.ui.reader.pdf

import android.net.Uri
import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.excoda.R
import app.excoda.data.crop.CropDetectionReason
import app.excoda.data.crop.PageContentDetection
import app.excoda.data.crop.PageContentDetector
import app.excoda.data.crop.PdfCropRect
import app.excoda.data.crop.PdfPageCropStore
import app.excoda.data.ink.InkStroke
import app.excoda.data.ink.PdfInkStore
import app.excoda.data.ink.PdfTextNote
import app.excoda.data.ink.PdfTextNoteStore
import app.excoda.data.settings.InkWriteRegistry
import app.excoda.data.settings.ReaderFileSettingStore
import app.excoda.data.settings.SequentialWriter
import app.excoda.di.ApplicationScope
import app.excoda.ui.reader.chrome.InkBrushState
import app.excoda.ui.reader.chrome.InkSelectionKind
import app.excoda.ui.reader.chrome.InkTool
import app.excoda.ui.reader.chrome.InkToolState
import app.excoda.ui.recoveringFlow
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject

internal data class NoteDraft(
    val page: Int,
    val x: Float,
    val y: Float,
    val text: String,
    val editingId: String?,
    val session: Long = 0,
)

@HiltViewModel
class PdfReaderViewModel @Inject constructor(
    private val source: PdfDocumentSource,
    private val savedStateHandle: SavedStateHandle,
    @ApplicationScope private val applicationScope: CoroutineScope,
    private val settingsWrites: SequentialWriter,
    private val fileSettings: ReaderFileSettingStore,
    private val ink: PdfInkStore,
    private val notes: PdfTextNoteStore,
    inkRegistry: InkWriteRegistry,
    private val cropStore: PdfPageCropStore,
) : ViewModel() {
    internal companion object {
        const val PDF_PAGE_KEY = "reader.pdf.page"
    }

    private val _uiState = MutableStateFlow<PdfReaderUiState>(PdfReaderUiState.Loading)
    val uiState: StateFlow<PdfReaderUiState> = _uiState.asStateFlow()

    private val _inkStrokes = MutableStateFlow<List<InkStroke>>(emptyList())
    val inkStrokes: StateFlow<List<InkStroke>> = _inkStrokes.asStateFlow()

    private val _liveMark = MutableStateFlow<InkStroke?>(null)
    val liveMark: StateFlow<InkStroke?> = _liveMark.asStateFlow()

    private val _pendingStrokes = MutableStateFlow<List<InkStroke>>(emptyList())
    val pendingStrokes: StateFlow<List<InkStroke>> = _pendingStrokes.asStateFlow()

    private val _hiddenStrokes = MutableStateFlow<Set<String>>(emptySet())
    val hiddenStrokes: StateFlow<Set<String>> = _hiddenStrokes.asStateFlow()

    private val _textNotes = MutableStateFlow<List<PdfTextNote>>(emptyList())
    val textNotes: StateFlow<List<PdfTextNote>> = _textNotes.asStateFlow()

    private val _pendingNotes = MutableStateFlow<List<PdfTextNote>>(emptyList())
    val pendingNotes: StateFlow<List<PdfTextNote>> = _pendingNotes.asStateFlow()

    private val _hiddenNotes = MutableStateFlow<Set<String>>(emptySet())
    val hiddenNotes: StateFlow<Set<String>> = _hiddenNotes.asStateFlow()

    private val noteDraftFlow = MutableStateFlow<NoteDraft?>(null)
    private var nextNoteSession = 0L
    internal val noteDraft: StateFlow<NoteDraft?> = noteDraftFlow.asStateFlow()

    private val _inkTool = MutableStateFlow(PdfInkTools.initial())
    val inkTool: StateFlow<InkToolState> = _inkTool.asStateFlow()

    private val _pageTurn = MutableStateFlow(PdfPageTurn.SPREAD)
    val pageTurn: StateFlow<PdfPageTurn> = _pageTurn.asStateFlow()

    private val _manualScale = MutableStateFlow<Float?>(null)
    val manualScale: StateFlow<Float?> = _manualScale.asStateFlow()

    private val cropSession: PdfCropSession by lazy {
        PdfCropSession(cropStore, settingsWrites, viewModelScope) { _manualScale.value = null }
    }

    val crops: StateFlow<Map<Int, PdfCropRect>> get() = cropSession.crops

    internal val cropEditor: StateFlow<PdfCropEditorState?> get() = cropSession.editor

    internal val editing: StateFlow<Boolean> get() = cropSession.editing

    internal val cropMessages: StateFlow<List<PdfCropQueuedMessage>> get() = cropSession.messages

    internal fun cropShownRect(page: Int): PdfCropRect? = cropSession.shownRect(page)

    internal fun onCropMessageShown(id: Int) {
        cropSession.messageShown(id)
    }

    val document: PdfRendererCore? get() = openDocument

    val documentUri: Uri? get() = openDocumentUri

    private var openDocument: PdfRendererCore? = null
    private var openDocumentUri: Uri? = null
    private var currentUri: Uri? = null
    private var closed = false
    private var openToken = 0
    private var pageCount = 0
    private var inkJob: kotlinx.coroutines.Job? = null
    private var noteJob: kotlinx.coroutines.Job? = null
    private var parkedTextStyle: InkBrushState? = null
    private val inkWrites = inkRegistry::writerFor
    private val inkStamps = inkRegistry::nextStamp
    private val inkSeeds = inkRegistry::seed

    fun open(uri: Uri) {
        if (currentUri != null && uri != currentUri) savedStateHandle.remove<Int>(PDF_PAGE_KEY)
        if (uri != currentUri) cropSession.forgetDocument()
        currentUri = uri
        val token = ++openToken
        collectInk(uri, token)
        collectNotes(uri, token)
        viewModelScope.launch {
            _uiState.value = PdfReaderUiState.Loading
            if (token != openToken) return@launch
            settingsWrites.awaitPriorWrites()
            val readCrops = cropSession.read(uri)
            if (token != openToken) return@launch
            cropSession.adopt(readCrops)
            closeOpenDocument()
            val storedPage = fileSettings.readValue(uri, PdfFileSettings.lastPage)
            val storedTurn = fileSettings.readValue(uri, PdfFileSettings.pageTurn)
            if (token == openToken) {
                _pageTurn.value = storedTurn ?: PdfPageTurn.SPREAD
                _manualScale.value = null
            }
            if (token != openToken) return@launch
            when (val result = source.open(uri)) {
                is PdfOpenResult.Opened -> adopt(result.document, token, storedPage)
                is PdfOpenResult.Failed -> fail(result.reason, token)
            }
        }
    }

    private fun collectInk(uri: Uri, token: Int) {
        inkJob?.cancel()
        _inkStrokes.value = emptyList()
        _liveMark.value = null
        _pendingStrokes.value = emptyList()
        _hiddenStrokes.value = emptySet()
        inkJob = viewModelScope.launch {
            recoveringFlow(lastValue = emptyList(), source = { ink.strokes(uri) }, onFailure = ::onInkReadFailed)
                .collect { rows ->
                    if (token == openToken) {
                        _inkStrokes.value = rows
                        _liveMark.value = null
                        supersedePending(rows)
                        revealSettled(rows)
                        seedStamps(uri)
                    }
                }
        }
    }

    private fun collectNotes(uri: Uri, token: Int) {
        noteJob?.cancel()
        _textNotes.value = emptyList()
        _pendingNotes.value = emptyList()
        _hiddenNotes.value = emptySet()
        closeNoteDraft()
        noteJob = viewModelScope.launch {
            recoveringFlow(lastValue = emptyList(), source = { notes.notes(uri) }, onFailure = ::onNoteReadFailed)
                .collect { rows ->
                    if (token == openToken) {
                        _textNotes.value = rows
                        supersedePendingNotes(rows)
                        revealSettledNotes(rows)
                        seedStamps(uri)
                    }
                }
        }
    }

    private fun supersedePendingNotes(rows: List<PdfTextNote>) {
        val answered = rows.associateBy { it.id }
        _pendingNotes.update { list -> list.filterNot { pending -> answered[pending.id] == pending } }
    }

    private fun revealSettledNotes(rows: List<PdfTextNote>) {
        val carried = rows.mapTo(mutableSetOf()) { it.id }
        val pending = _pendingNotes.value.mapTo(mutableSetOf()) { it.id }
        _hiddenNotes.update { hidden -> hidden.filterNotTo(mutableSetOf()) { it !in carried && it !in pending } }
    }

    private fun seedStamps(uri: Uri) {
        val greatest = listOf(
            _inkStrokes.value.maxOfOrNull(InkStroke::createdAt),
            _textNotes.value.maxOfOrNull(PdfTextNote::createdAt),
        ).filterNotNull().maxOrNull() ?: return
        inkSeeds(uri, greatest)
    }

    private fun onNoteReadFailed() {
        Log.w("PdfReaderViewModel", "note read failed")
    }

    private fun supersedePending(rows: List<InkStroke>) {
        val carried = rows.mapTo(mutableSetOf()) { it.id }
        _pendingStrokes.update { list -> list.filterNot { it.id in carried } }
    }

    private fun revealSettled(rows: List<InkStroke>) {
        val carried = rows.mapTo(mutableSetOf()) { it.id }
        val pending = _pendingStrokes.value.mapTo(mutableSetOf()) { it.id }
        _hiddenStrokes.update { hidden -> hidden.filterNotTo(mutableSetOf()) { it !in carried && it !in pending } }
    }

    fun ensureOpen(uri: Uri) {
        if (uri == currentUri && !closed && _uiState.value !is PdfReaderUiState.Failed) return
        open(uri)
    }

    fun onPageChanged(uri: Uri, page: Int) {
        if (uri != currentUri) return
        savedStateHandle[PDF_PAGE_KEY] = page
        settingsWrites.enqueueLatest(uri) {
            fileSettings.writeValue(uri, PdfFileSettings.lastPage, page)
        }
    }

    val pageMirror: Int?
        get() = savedStateHandle.get<Int>(PDF_PAGE_KEY)

    fun onPageTurnSelect(turn: PdfPageTurn, currentPage: Int) {
        savedStateHandle[PDF_PAGE_KEY] = currentPage
        _pageTurn.value = turn
        val uri = currentUri ?: return
        settingsWrites.enqueueLatest(uri) {
            fileSettings.writeValue(uri, PdfFileSettings.lastPage, currentPage)
            fileSettings.writeValue(uri, PdfFileSettings.pageTurn, turn)
        }
    }

    fun updateManualScale(scale: Float) {
        _manualScale.value = scale
    }

    fun onSeedRenderFailed() {
        if (_uiState.value !is PdfReaderUiState.Ready) return
        _uiState.value = PdfReaderUiState.Failed(
            PdfOpenFailure.UNSUPPORTED,
            R.string.reader_cannot_render_body,
        )
    }

    fun onOrientationChanged() {
        _manualScale.value = null
        _inkTool.value = _inkTool.value.clearSelection()
    }

    fun resetZoom() {
        _manualScale.value = null
    }

    fun onAnnotateToggle() {
        if (_inkTool.value.annotating) {
            commitNoteDraft()
            _inkTool.value = _inkTool.value.exitAnnotating()
        } else {
            _inkTool.value = _inkTool.value.enterAnnotating()
        }
        _liveMark.value = null
    }

    fun onInkVisibilityToggle() {
        _inkTool.value = _inkTool.value.toggleVisible()
    }

    fun onToolSelect(tool: InkTool) {
        if (_inkTool.value.tool == InkTool.TEXT && tool != InkTool.TEXT) commitNoteDraft()
        _inkTool.value = _inkTool.value.selectTool(tool)
    }

    fun onColorSelect(colorArgb: Int) {
        _inkTool.value = _inkTool.value.selectColor(colorArgb)
    }

    fun onWidthSelect(width: Float) {
        _inkTool.value = _inkTool.value.selectWidth(width)
    }

    fun onSelectModeToggle() {
        commitNoteDraft()
        _inkTool.value = _inkTool.value.toggleSelecting()
    }

    internal fun onInkProgress(mark: InkMark?) {
        if (!_inkTool.value.drawsInk) {
            _liveMark.value = null
            return
        }
        _liveMark.value = mark?.let { liveStroke(it, _inkTool.value) }
    }

    fun onInkCommitted(page: Int, points: List<Float>) {
        if (points.isEmpty() || !_inkTool.value.drawsInk) return
        val uri = currentUri ?: return
        val state = _inkTool.value
        val stroke = InkStroke(
            id = UUID.randomUUID().toString(),
            page = page,
            points = points,
            width = state.width,
            colorArgb = state.colorArgb,
            alpha = state.alpha,
            createdAt = inkStamps(uri),
        )
        _liveMark.value = null
        _pendingStrokes.update { it + stroke }
        inkWrites(uri).enqueue {
            if (!ink.add(uri, stroke)) discardPending(stroke.id)
        }
    }

    private fun discardPending(id: String) {
        _pendingStrokes.update { list -> list.filterNot { it.id == id } }
    }

    private fun hideStrokes(ids: Collection<String>) {
        _hiddenStrokes.update { hidden -> hidden + ids }
    }

    private fun revealStrokes(ids: Collection<String>) {
        _hiddenStrokes.update { hidden -> hidden - ids.toSet() }
    }

    private fun onInkReadFailed() {
        Log.w("PdfReaderViewModel", "ink read failed")
    }

    internal fun onInkTap(
        page: Int,
        x: Float,
        y: Float,
        slopPdf: Float,
        noteHits: List<NoteCandidate>,
        inkScale: Float,
    ) {
        if (_inkTool.value.selecting) {
            val noteHit = hitNote(noteHits, page, x, y, slopPdf)
            val strokeHit = if (noteHit == null) {
                hitStroke(
                    (_inkStrokes.value + _pendingStrokes.value).filterNot { it.id in _hiddenStrokes.value },
                    page,
                    x,
                    y,
                    slopPdf,
                    inkScale,
                )
            } else {
                null
            }
            _inkTool.value = when {
                noteHit != null -> _inkTool.value.select(InkSelectionKind.NOTE, noteHit.id)
                strokeHit != null -> _inkTool.value.select(InkSelectionKind.STROKE, strokeHit.id)
                else -> _inkTool.value.clearSelectedId()
            }
            return
        }
        if (_inkTool.value.tool == InkTool.TEXT) {
            if (noteDraftFlow.value != null) {
                commitNoteDraft()
                return
            }
            val hit = hitNote(noteHits, page, x, y, slopPdf)
            noteDraftFlow.value = if (hit == null) NoteDraft(page, x, y, "", null, nextNoteSession++) else openEdit(hit)
        }
    }

    private fun openEdit(note: PdfTextNote): NoteDraft {
        val tool = _inkTool.value
        parkedTextStyle = InkBrushState(tool.colorArgb, tool.width, tool.alpha)
        _inkTool.value = tool.selectColor(note.colorArgb).selectWidth(note.sizePt)
        return NoteDraft(note.page, note.x, note.y, note.text, note.id, nextNoteSession++)
    }

    private fun closeNoteDraft() {
        noteDraftFlow.value = null
        val parked = parkedTextStyle ?: return
        parkedTextStyle = null
        _inkTool.value = _inkTool.value.selectColor(parked.colorArgb).selectWidth(parked.width)
    }

    internal fun onNoteDraftText(text: String) {
        val draft = noteDraftFlow.value ?: return
        noteDraftFlow.value = draft.copy(text = text)
    }

    internal fun onNoteDraftAnchored(point: InkPoint) {
        noteDraftFlow.update { draft ->
            if (draft != null && point.page == draft.page) draft.copy(x = point.x, y = point.y) else draft
        }
    }

    internal fun commitNoteDraftText(text: String) {
        val draft = noteDraftFlow.value ?: return
        noteDraftFlow.value = draft.copy(text = text)
        commitNoteDraft()
    }

    internal fun commitNoteDraft() {
        val draft = noteDraftFlow.value ?: return
        val style = _inkTool.value
        closeNoteDraft()
        val uri = currentUri
        if (uri == null || draft.text.isBlank()) {
            if (uri != null && draft.editingId != null) deleteNote(uri, draft.editingId)
            return
        }
        val existing = (_textNotes.value + _pendingNotes.value).firstOrNull { it.id == draft.editingId }
        val note = PdfTextNote(
            id = draft.editingId ?: UUID.randomUUID().toString(),
            page = draft.page,
            x = draft.x,
            y = draft.y,
            text = draft.text,
            colorArgb = style.colorArgb,
            sizePt = style.width,
            createdAt = existing?.createdAt ?: inkStamps(uri),
        )
        _pendingNotes.update { list -> list.filterNot { it.id == note.id } + note }
        inkWrites(uri).enqueue {
            val answered = if (draft.editingId == null) notes.add(uri, note) else notes.update(uri, note)
            if (!answered) discardPendingNote(note)
        }
    }

    private fun deleteNote(uri: Uri, id: String) {
        _hiddenNotes.update { hidden -> hidden + id }
        inkWrites(uri).enqueue {
            if (notes.remove(uri, id)) {
                discardPendingNote(id)
            } else {
                _hiddenNotes.update { hidden -> hidden - id }
            }
        }
    }

    private fun discardPendingNote(id: String) {
        _pendingNotes.update { list -> list.filterNot { it.id == id } }
    }

    private fun discardPendingNote(note: PdfTextNote) {
        _pendingNotes.update { list -> list.filterNot { it === note } }
    }

    fun onSelectionDelete() {
        val selection = _inkTool.value.selectedKind?.let { kind ->
            _inkTool.value.selectedId?.let { id -> kind to id }
        } ?: return
        val uri = currentUri ?: return
        val (kind, id) = selection
        _inkTool.value = _inkTool.value.clearSelectedId()
        when (kind) {
            InkSelectionKind.STROKE -> deleteStroke(uri, id)
            InkSelectionKind.NOTE -> deleteNote(uri, id)
        }
    }

    fun onCropEditorOpen() {
        onAnnotateToggleIfAnnotating()
        val page = savedStateHandle.get<Int>(PDF_PAGE_KEY) ?: 0
        val pageCount = openDocument?.pageCount ?: return
        cropSession.openEditor(page, pageCount)
        if (crops.value[page.coerceIn(0, (pageCount - 1).coerceAtLeast(0))] == null) {
            cropSession.autoDetect(page, ::detectCrop)
        }
    }

    fun onCropEditorCancel() {
        cropSession.closeEditor()
    }

    fun onCropEditorDone() {
        val uri = currentUri ?: return
        val pageCount = openDocument?.pageCount ?: return
        cropSession.done(doc(uri, pageCount))
    }

    fun onCropDraftChange(rect: PdfCropRect?) {
        cropSession.setDraft(rect)
    }

    fun onCropPageSelect(page: Int) {
        selectCropPage(page)
    }

    fun onCropPreviousPage() {
        selectCropPage((cropSession.editorPage() ?: 0) - 1)
    }

    fun onCropNextPage() {
        selectCropPage((cropSession.editorPage() ?: 0) + 1)
    }

    fun onCropResetPage() {
        cropSession.resetPage()
    }

    private fun selectCropPage(page: Int) {
        val before = cropSession.editorPage() ?: return
        cropSession.selectPage(page)
        val target = cropSession.editorPage() ?: return
        if (target != before) detectOnArrival(target)
    }

    private fun detectOnArrival(page: Int) {
        val state = cropSession.editor.value ?: return
        val settled = crops.value[page] != null || page in state.drafts || page in state.reset
        if (!settled) cropSession.autoDetect(page, ::detectCrop)
    }

    fun onCropAutoDetect() {
        val page = cropSession.editorPage() ?: return
        if (openDocument == null) return
        cropSession.autoDetect(page, ::detectCrop)
    }

    fun onCropAutoDetectAll() {
        val uri = currentUri ?: return
        val pageCount = openDocument?.pageCount ?: return
        cropSession.autoDetectAll(doc(uri, pageCount), ::detectCrop)
    }

    fun onCropApplyToAll() {
        val uri = currentUri ?: return
        val pageCount = openDocument?.pageCount ?: return
        cropSession.applyToAll(doc(uri, pageCount))
    }

    fun onCropResetAll() {
        val uri = currentUri ?: return
        val pageCount = openDocument?.pageCount ?: return
        cropSession.resetAll(doc(uri, pageCount))
    }

    fun onCropBatchStop() {
        cropSession.stopBatch()
    }

    private fun onAnnotateToggleIfAnnotating() {
        if (_inkTool.value.annotating) {
            onAnnotateToggle()
        }
    }

    private fun doc(uri: Uri, pageCount: Int): PdfCropDocument = PdfCropDocument(uri, pageCount)

    internal suspend fun detectCrop(page: Int): PageContentDetection {
        val analysis = openDocument?.detectPageContent(page)
            ?: return PageContentDetection(null, 0f, CropDetectionReason.LOW_CONFIDENCE)
        return analysis.detection.copy(
            rect = analysis.detection.rect?.let { rect ->
                rectWithAnnotations(rect, page, analysis.widthPt, analysis.heightPt)
            },
        )
    }

    private fun rectWithAnnotations(rect: PdfCropRect, page: Int, widthPt: Int, heightPt: Int): PdfCropRect {
        val grown = PdfCropGeometry.annotationBounds(
            page = page,
            strokes = _inkStrokes.value + _pendingStrokes.value,
            notes = _textNotes.value + _pendingNotes.value,
            pageWidthPt = widthPt,
            pageHeightPt = heightPt,
            paddingFraction = PageContentDetector.DEFAULT_PADDING_FRACTION,
        )
        return PdfCropRect.union(rect, grown ?: rect)
    }

    private fun deleteStroke(uri: Uri, id: String) {
        hideStrokes(listOf(id))
        inkWrites(uri).enqueue {
            if (ink.remove(uri, id)) {
                discardPending(id)
            } else {
                revealStrokes(listOf(id))
            }
        }
    }

    fun onClearView(pages: List<Int>) {
        val uri = currentUri ?: return
        if (pages.isEmpty()) return
        closeNoteDraft()
        _inkTool.value = _inkTool.value.clearSelection()
        val ids = strokeIdsOn(pages)
        hideStrokes(ids)
        val noteIds = noteIdsOn(pages)
        hideNotes(noteIds)
        inkWrites(uri).enqueue {
            if (ink.clearPages(uri, pages)) {
                ids.forEach { discardPending(it) }
            } else {
                revealStrokes(ids)
            }
        }
        inkWrites(uri).enqueue {
            if (notes.clearPages(uri, pages)) {
                noteIds.forEach { discardPendingNote(it) }
            } else {
                revealNotes(noteIds)
            }
        }
    }

    fun onStripAllInk() {
        val uri = currentUri ?: return
        closeNoteDraft()
        _inkTool.value = _inkTool.value.clearSelection()
        val ids = strokeIdsOn(null)
        hideStrokes(ids)
        val noteIds = noteIdsOn(null)
        hideNotes(noteIds)
        inkWrites(uri).enqueue {
            val cleared = ink.clearAll(uri)
            if (cleared) {
                ids.forEach { discardPending(it) }
            } else {
                revealStrokes(ids)
            }
        }
        inkWrites(uri).enqueue {
            val cleared = notes.clearAll(uri)
            if (cleared) {
                noteIds.forEach { discardPendingNote(it) }
            } else {
                revealNotes(noteIds)
            }
        }
    }

    private fun strokeIdsOn(pages: List<Int>?): Set<String> = (_inkStrokes.value + _pendingStrokes.value)
        .filterNot { it.id in _hiddenStrokes.value }
        .filter { pages == null || it.page in pages }
        .mapTo(mutableSetOf()) { it.id }

    private fun noteIdsOn(pages: List<Int>?): Set<String> = (_textNotes.value + _pendingNotes.value)
        .filterNot { it.id in _hiddenNotes.value }
        .filter { pages == null || it.page in pages }
        .mapTo(mutableSetOf()) { it.id }

    private fun hideNotes(ids: Collection<String>) {
        _hiddenNotes.update { hidden -> hidden + ids }
    }

    private fun revealNotes(ids: Collection<String>) {
        _hiddenNotes.update { hidden -> hidden - ids.toSet() }
    }

    public override fun onCleared() {
        val open = openDocument
        if (open == null || closed) return
        closed = true
        applicationScope.launch { source.close(open) }
    }

    private suspend fun adopt(opened: PdfRendererCore, token: Int, storedPage: Int?) {
        if (token != openToken) {
            withContext(NonCancellable) { source.close(opened) }
            return
        }
        openDocument = opened
        openDocumentUri = currentUri
        closed = false
        val pageCount = opened.pageCount
        this.pageCount = pageCount
        if (savedStateHandle.get<Int>(PDF_PAGE_KEY) == null && storedPage != null) {
            savedStateHandle[PDF_PAGE_KEY] = storedPage
        }
        clampMirror(pageCount)
        _uiState.value = PdfReaderUiState.Ready(pageCount)
    }

    private fun fail(reason: PdfOpenFailure, token: Int) {
        if (token == openToken) _uiState.value = PdfReaderUiState.Failed(reason)
    }

    private fun clampMirror(pageCount: Int) {
        val mirrored = savedStateHandle.get<Int>(PDF_PAGE_KEY) ?: return
        savedStateHandle[PDF_PAGE_KEY] = mirrored.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
    }

    private suspend fun closeOpenDocument() {
        val open = openDocument ?: return
        if (closed) return
        withContext(NonCancellable) {
            source.close(open)
            if (openDocument === open) {
                openDocument = null
                openDocumentUri = null
                closed = true
                cropSession.stopBatch()
            }
        }
    }
}
