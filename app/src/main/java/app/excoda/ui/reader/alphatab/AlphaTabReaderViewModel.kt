@file:OptIn(kotlin.contracts.ExperimentalContracts::class, kotlin.ExperimentalUnsignedTypes::class)

package app.excoda.ui.reader.alphatab

import alphaTab.Settings
import alphaTab.model.Score
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.excoda.data.ink.AlphaTabInkStore
import app.excoda.data.ink.AlphaTabInkStroke
import app.excoda.data.settings.InkWriteRegistry
import app.excoda.data.settings.ReaderFileSettingStore
import app.excoda.data.settings.SequentialWriter
import app.excoda.ui.reader.chrome.InkSelectionKind
import app.excoda.ui.reader.chrome.InkTool
import app.excoda.ui.reader.chrome.InkToolState
import app.excoda.ui.recoveringFlow
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AlphaTabReaderViewModel @Inject constructor(
    private val bytesSource: ScoreBytesSource,
    private val parser: ScoreParser,
    private val savedStateHandle: SavedStateHandle,
    private val fileSettings: ReaderFileSettingStore,
    private val settingsWrites: SequentialWriter,
    private val ink: AlphaTabInkStore,
    inkRegistry: InkWriteRegistry,
) : ViewModel() {
    internal companion object {
        const val ALPHATAB_PAGE_KEY = "reader.alphatab.page"
        const val DEFAULT_SPEED = 1.0
    }

    private val settings = Settings()
    private var columns = AlphaTabLayout.PORTRAIT_COLUMNS
    private val inkWrites = inkRegistry::writerFor
    private val inkStamps = inkRegistry::nextStamp
    private val inkSeeds = inkRegistry::seed
    private var inkJob: Job? = null
    private var openJob: Job? = null

    private val _uiState = MutableStateFlow<AlphaTabReaderUiState>(AlphaTabReaderUiState.Loading)
    val uiState: StateFlow<AlphaTabReaderUiState> = _uiState.asStateFlow()

    private val _style = MutableStateFlow(AlphaTabStyleSettings())
    val style: StateFlow<AlphaTabStyleSettings> = _style.asStateFlow()

    private val _trackNames = MutableStateFlow<List<String?>>(emptyList())
    val trackNames: StateFlow<List<String?>> = _trackNames.asStateFlow()

    private val _playbackSpeed = MutableStateFlow(DEFAULT_SPEED)
    val playbackSpeed: StateFlow<Double> = _playbackSpeed.asStateFlow()

    private val _metronomeActive = MutableStateFlow(false)
    val metronomeActive: StateFlow<Boolean> = _metronomeActive.asStateFlow()

    private val _countInActive = MutableStateFlow(false)
    val countInActive: StateFlow<Boolean> = _countInActive.asStateFlow()

    private val _inkTool = MutableStateFlow(AlphaTabInkTools.initial())
    val inkTool: StateFlow<InkToolState> = _inkTool.asStateFlow()

    val annotating: StateFlow<Boolean> = _inkTool
        .map { it.annotating }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val _inkStrokes = MutableStateFlow<List<AlphaTabInkStroke>>(emptyList())
    val inkStrokes: StateFlow<List<AlphaTabInkStroke>> = _inkStrokes.asStateFlow()

    private val _inkLiveStrokes = MutableStateFlow<List<AlphaTabInkStroke>>(emptyList())
    val inkLiveStrokes: StateFlow<List<AlphaTabInkStroke>> = _inkLiveStrokes.asStateFlow()

    private val _inkHiddenStrokes = MutableStateFlow<Set<String>>(emptySet())
    val inkHiddenStrokes: StateFlow<Set<String>> = _inkHiddenStrokes.asStateFlow()

    private val _inkSelection = MutableStateFlow<androidx.compose.ui.geometry.Offset?>(null)
    val inkSelection: StateFlow<androidx.compose.ui.geometry.Offset?> = _inkSelection.asStateFlow()

    val score: Score? get() = openScore

    val staffVisibility: List<StaffVisibility> get() = openStaffVisibility

    val pageMirror: Int? get() = savedStateHandle.get<Int>(ALPHATAB_PAGE_KEY)

    private var openScore: Score? = null
    private var openStaffVisibility: List<StaffVisibility> = emptyList()
    private var currentUri: Uri? = null
    private var settingsUri: Uri? = null
    private var openToken = 0

    fun sessionListener(): AlphaTabSessionListener = object : AlphaTabSessionListener {
        override fun onPageChanged(page: Int) {
            if (openScore == null) return
            savedStateHandle[ALPHATAB_PAGE_KEY] = page
            updateReady { copy(committedPage = page) }
        }

        override fun onPageCountChanged(count: Int) = updateReady {
            copy(pageCount = count)
        }

        override fun onColumnsChanged(columns: Int) {
            this@AlphaTabReaderViewModel.columns = columns
            updateReady { copy(columns = columns) }
        }

        override fun onPlayingChanged(playing: Boolean) = updateReady { copy(isPlaying = playing) }

        override fun onLoopChanged(looping: Boolean) = updateReady { copy(isLoopActive = looping) }

        override fun onPlayerReady() = updateReady { copy(isPlayerReady = true) }

        override fun onMeasureCountChanged(measures: Int) = updateReady { copy(measureCount = measures) }

        override fun onFailed(reason: ScoreReadFailure, cause: Throwable) = fail(reason, openToken)
    }

    fun ensureOpen(uri: Uri, settingsUri: Uri = uri) {
        if (uri == currentUri && _uiState.value !is AlphaTabReaderUiState.Failed) return
        open(uri, settingsUri)
    }

    fun onSessionStarted() {
        updateReady { copy(isPlaying = false, isPlayerReady = false, isLoopActive = false, measureCount = 0) }
    }

    fun updateStyle(style: AlphaTabStyleSettings) {
        val previous = _style.value
        _style.value = style
        if (previous == style) return
        if (currentUri != null) {
            settingsUri?.let { key ->
                settingsWrites.enqueue {
                    fileSettings.writeDiff(key, AlphaTabFileSettings.keys, previous, style)
                }
            }
        }
    }

    fun setPlaybackSpeed(speed: Double) {
        _playbackSpeed.value = speed
    }

    fun setMetronome(active: Boolean) {
        _metronomeActive.value = active
    }

    fun setCountIn(active: Boolean) {
        _countInActive.value = active
    }

    fun onAnnotateToggle() {
        clearInkSelection()
        _inkTool.update { if (it.annotating) it.exitAnnotating() else it.enterAnnotating() }
    }

    fun onInkToolSelect(tool: InkTool) {
        clearInkSelection()
        _inkTool.update { it.selectTool(tool) }
    }

    fun onInkColorSelect(colorArgb: Int) {
        clearInkSelection()
        _inkTool.update { it.selectColor(colorArgb) }
    }

    fun onInkWidthSelect(width: Float) {
        clearInkSelection()
        _inkTool.update { it.selectWidth(width) }
    }

    fun onInkSelectModeToggle() {
        if (_inkTool.value.selecting) clearInkSelection()
        _inkTool.update { it.toggleSelecting() }
    }

    fun onInkVisibilityToggle() {
        _inkTool.update { it.toggleVisible() }
    }

    fun onInkSelectionChanged(id: String?, anchorX: Float, anchorY: Float) {
        _inkSelection.value = id?.let { androidx.compose.ui.geometry.Offset(anchorX, anchorY) }
        _inkTool.update {
            if (id == null) it.clearSelectedId() else it.select(InkSelectionKind.STROKE, id)
        }
    }

    fun onInkStrokeCommitted(
        anchorStaffIndex: Int,
        anchorStaffId: String,
        pointBars: List<Int>,
        pointBeats: List<Int>,
        points: List<Float>,
        widthUnits: Float,
        colorArgb: Int,
        alpha: Float,
    ) {
        if (points.isEmpty() || !_inkTool.value.drawsInk) return
        val uri = settingsUri ?: return
        val stroke = AlphaTabInkStroke(
            id = java.util.UUID.randomUUID().toString(),
            anchorStaffIndex = anchorStaffIndex,
            anchorStaffId = anchorStaffId,
            pointBars = pointBars,
            pointBeats = pointBeats,
            points = points,
            width = widthUnits,
            colorArgb = colorArgb,
            alpha = alpha,
            createdAt = inkStamps(uri),
        )
        _inkLiveStrokes.update { it + stroke }
        inkWrites(uri).enqueue {
            if (!ink.add(uri, stroke)) discardPending(stroke.id)
        }
    }

    fun onInkDeleteSelected() {
        val uri = settingsUri ?: return
        val id = _inkTool.value.selectedId ?: return
        _inkTool.value = _inkTool.value.clearSelectedId()
        _inkSelection.value = null
        hideStrokes(listOf(id))
        inkWrites(uri).enqueue {
            if (ink.remove(uri, id)) {
                discardPending(id)
            } else {
                revealStrokes(listOf(id))
            }
        }
    }

    fun onInkClearVisible(ids: List<String>) {
        if (ids.isEmpty()) return
        val uri = settingsUri ?: return
        _inkTool.value = _inkTool.value.clearSelection()
        _inkSelection.value = null
        hideStrokes(ids)
        inkWrites(uri).enqueue {
            if (ink.removeIds(uri, ids)) {
                ids.forEach(::discardPending)
            } else {
                revealStrokes(ids)
            }
        }
    }

    fun onInkStripAll() {
        val uri = settingsUri ?: return
        _inkTool.value = _inkTool.value.clearSelection()
        _inkSelection.value = null
        val ids = (_inkStrokes.value + _inkLiveStrokes.value)
            .filterNot { it.id in _inkHiddenStrokes.value }
            .mapTo(mutableSetOf()) { it.id }
        hideStrokes(ids)
        inkWrites(uri).enqueue {
            if (ink.clearAll(uri)) {
                ids.forEach(::discardPending)
            } else {
                revealStrokes(ids)
            }
        }
    }

    private fun hideStrokes(ids: Collection<String>) {
        _inkHiddenStrokes.update { hidden -> hidden + ids }
    }

    private fun revealStrokes(ids: Collection<String>) {
        _inkHiddenStrokes.update { hidden -> hidden - ids.toSet() }
    }

    private fun clearInkSelection() {
        _inkSelection.value = null
    }

    private fun discardPending(id: String) {
        _inkLiveStrokes.update { list -> list.filterNot { it.id == id } }
    }

    private fun open(uri: Uri, settingsUri: Uri) {
        if (currentUri != null && uri != currentUri) savedStateHandle.remove<Int>(ALPHATAB_PAGE_KEY)
        currentUri = uri
        this.settingsUri = settingsUri
        val token = ++openToken
        collectScoreInk(settingsUri, token)
        openJob?.cancel()
        openJob = viewModelScope.launch {
            _uiState.value = AlphaTabReaderUiState.Loading
            settingsWrites.awaitPriorWrites()
            val persisted = fileSettings.readRows(settingsUri)
            if (token == openToken) _style.value = AlphaTabFileSettings.restore(persisted)
            when (val read = bytesSource.read(uri)) {
                is ScoreBytesResult.Failed -> fail(read.reason, token)
                is ScoreBytesResult.Read -> parse(read.bytes, token)
            }
        }
    }

    private fun collectScoreInk(uri: Uri, token: Int) {
        inkJob?.cancel()
        _inkStrokes.value = emptyList()
        _inkLiveStrokes.value = emptyList()
        _inkHiddenStrokes.value = emptySet()
        _inkSelection.value = null
        inkJob = viewModelScope.launch {
            recoveringFlow(lastValue = emptyList(), source = { ink.strokes(uri) }, onFailure = {})
                .collect { rows ->
                    if (token == openToken) {
                        rows.maxOfOrNull(AlphaTabInkStroke::createdAt)?.let { inkSeeds(uri, it) }
                        _inkStrokes.value = rows
                        supersedePending(rows)
                        revealSettled(rows)
                    }
                }
        }
    }

    private fun supersedePending(rows: List<AlphaTabInkStroke>) {
        val carried = rows.mapTo(mutableSetOf()) { it.id }
        _inkLiveStrokes.update { list -> list.filterNot { it.id in carried } }
    }

    private fun revealSettled(rows: List<AlphaTabInkStroke>) {
        val carried = rows.mapTo(mutableSetOf()) { it.id }
        val pending = _inkLiveStrokes.value.mapTo(mutableSetOf()) { it.id }
        _inkHiddenStrokes.update { hidden -> hidden.filterNotTo(mutableSetOf()) { it !in carried && it !in pending } }
    }

    private suspend fun parse(bytes: ByteArray, token: Int) {
        when (val parsed = parser.parse(bytes, settings)) {
            is ScoreParseResult.Failed -> fail(parsed.reason, token)
            is ScoreParseResult.Parsed -> adopt(parsed.score, token)
        }
    }

    private fun adopt(score: Score, token: Int) {
        if (token != openToken) return
        openScore = score
        openStaffVisibility = AlphaTabStaffVisibility.snapshot(score)
        _trackNames.value = AlphaTabTrackSelection.namesOf(score)
        val restored = pageMirror ?: AlphaTabLayout.FIRST_PAGE
        _uiState.value = AlphaTabReaderUiState.Ready(
            committedPage = restored,
            pageCount = 1,
            columns = columns,
            isPlaying = false,
            isPlayerReady = false,
            isLoopActive = false,
            measureCount = 0,
        )
    }

    private fun fail(reason: ScoreReadFailure, token: Int) {
        if (token != openToken) return
        openScore = null
        openStaffVisibility = emptyList()
        _trackNames.value = emptyList()
        _uiState.value = AlphaTabReaderUiState.Failed(reason)
    }

    private fun updateReady(transform: AlphaTabReaderUiState.Ready.() -> AlphaTabReaderUiState.Ready) {
        _uiState.update { state ->
            if (state is AlphaTabReaderUiState.Ready) state.transform() else state
        }
    }
}
