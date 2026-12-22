package app.excoda.ui.reader.pdf

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.excoda.data.crop.PdfCropRect
import app.excoda.data.ink.InkStroke
import app.excoda.data.ink.PdfTextNote
import app.excoda.ui.LoadingSpinner
import app.excoda.ui.SnackbarHostWithClose
import app.excoda.ui.gestures.FaceGestureType
import app.excoda.ui.gestures.FaceGestures
import app.excoda.ui.gestures.GestureToggle
import app.excoda.ui.reader.GoToPageDialog
import app.excoda.ui.reader.ReaderDocumentFailure
import app.excoda.ui.reader.ReaderFaceGestures
import app.excoda.ui.reader.ReaderFailureReason
import app.excoda.ui.reader.ReaderVoicePageTurns
import app.excoda.ui.reader.chrome.InkSelectionKind
import app.excoda.ui.reader.chrome.InkTool
import app.excoda.ui.reader.chrome.InkToolState
import app.excoda.ui.reader.chrome.ReaderToolbar
import app.excoda.ui.reader.chrome.ReaderToolbarHost
import app.excoda.ui.reader.chrome.ReaderToolbarSlot
import app.excoda.ui.reader.chrome.inkToolbarSlots
import app.excoda.ui.reader.gesturesAllowed
import app.excoda.ui.reader.hasUsableGesture
import app.excoda.ui.reader.toggleChromeOnLongPress
import app.excoda.ui.showSnackbarWithClose
import app.excoda.ui.voice.VoicePageTurns
import app.excoda.ui.voice.VoiceToggle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlin.time.Duration.Companion.seconds

@Composable
fun PdfReaderScreen(
    uri: String,
    onDocumentFailure: (ReaderDocumentFailure) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PdfReaderViewModel = hiltViewModel(),
    faceGestures: FaceGestures,
    voicePageTurns: VoicePageTurns,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val current = state
    val inkTool by viewModel.inkTool.collectAsStateWithLifecycle()
    val cropEditingActive by viewModel.editing.collectAsStateWithLifecycle()
    val chromeVisibleState = remember { mutableStateOf(true) }
    val snackbarScope = rememberCoroutineScope()
    val gestureSnackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(uri) { viewModel.ensureOpen(uri.toUri()) }

    val pageTurnsAllowed = gesturesAllowed(current is PdfReaderUiState.Ready, inkTool.annotating, cropEditingActive)
    PdfCropMessages(viewModel, gestureSnackbarHostState)
    PdfReaderGestures(
        voicePageTurns = voicePageTurns,
        faceGestures = faceGestures,
        uri = uri,
        pageTurnsAllowed = pageTurnsAllowed,
        onShowSnackbar = { message ->
            snackbarScope.launch { gestureSnackbarHostState.showSnackbarWithClose(message) }
        },
        modifier = modifier,
        current = current,
        viewModel = viewModel,
        inkTool = inkTool,
        chromeVisibleState = chromeVisibleState,
        snackbarHostState = gestureSnackbarHostState,
        onDocumentFailure = onDocumentFailure,
    )
}

@Composable
private fun PdfReaderGestures(
    voicePageTurns: VoicePageTurns,
    faceGestures: FaceGestures,
    uri: String,
    pageTurnsAllowed: Boolean,
    onShowSnackbar: (String) -> Unit,
    modifier: Modifier = Modifier,
    current: PdfReaderUiState,
    viewModel: PdfReaderViewModel,
    inkTool: InkToolState,
    chromeVisibleState: MutableState<Boolean>,
    snackbarHostState: SnackbarHostState,
    onDocumentFailure: (ReaderDocumentFailure) -> Unit,
) {
    ReaderVoicePageTurns(
        voice = voicePageTurns,
        fileUri = uri,
        isDocumentReady = pageTurnsAllowed,
        onShowSnackbar = onShowSnackbar,
    ) { voiceToggle ->
        ReaderFaceGestures(
            faceGestures = faceGestures,
            fileUri = uri,
            isDocumentReady = pageTurnsAllowed,
            onShowSnackbar = onShowSnackbar,
        ) { gestureSettings, toggle ->
            Box(modifier.fillMaxSize()) {
                when (current) {
                    PdfReaderUiState.Loading -> PdfReaderLoading()

                    is PdfReaderUiState.Failed -> {
                        val message = stringResource(current.message)
                        LaunchedEffect(current.reason) {
                            onDocumentFailure(
                                ReaderDocumentFailure(uri, readerFailureReason(current.reason), message),
                            )
                        }
                    }

                    is PdfReaderUiState.Ready -> {
                        val engine = viewModel.document
                        val documentUri = viewModel.documentUri
                        if (engine != null && documentUri != null) {
                            key(engine) {
                                PdfReaderReady(
                                    viewModel = viewModel,
                                    engine = engine,
                                    documentUri = documentUri,
                                    pageCount = current.pageCount,
                                    inkTool = inkTool,
                                    chromeVisibleState = chromeVisibleState,
                                    faceGestures = faceGestures,
                                    toggle = toggle,
                                    voicePageTurns = voicePageTurns,
                                    voiceToggle = voiceToggle,
                                    snackbarHostState = snackbarHostState,
                                    gesturesConfigured = gestureSettings.hasUsableGesture(),
                                    forwardGesture = gestureSettings.forwardGesture,
                                    backwardGesture = gestureSettings.backwardGesture,
                                )
                            }
                        }
                    }
                }
                toggle.consentDialog()
                voiceToggle.consentDialog()
            }
        }
    }
}

@Composable
private fun rememberSeedGate(
    restore: PdfPageRestore,
    firstPainted: Boolean,
    engine: PdfRendererCore,
    seedLeft: Int,
    viewModel: PdfReaderViewModel,
): Boolean {
    val gate = remember { PdfSessionGate(startOpen = restore.showing && firstPainted) }
    gate.onFrame(restore.showing, firstPainted)
    val showing = gate.open
    SeedFailureReport(showing, engine, seedLeft, onSeedFailed = viewModel::onSeedRenderFailed)
    return showing
}

@Composable
private fun PdfReaderReady(
    viewModel: PdfReaderViewModel,
    engine: PdfRendererCore,
    documentUri: Uri,
    pageCount: Int,
    inkTool: InkToolState,
    chromeVisibleState: MutableState<Boolean>,
    faceGestures: FaceGestures,
    toggle: GestureToggle,
    voicePageTurns: VoicePageTurns,
    voiceToggle: VoiceToggle,
    snackbarHostState: SnackbarHostState,
    gesturesConfigured: Boolean,
    forwardGesture: FaceGestureType,
    backwardGesture: FaceGestureType,
    modifier: Modifier = Modifier,
) {
    val pageTurn by viewModel.pageTurn.collectAsStateWithLifecycle()
    val manualScale by viewModel.manualScale.collectAsStateWithLifecycle()
    val containerSize = LocalWindowInfo.current.containerSize
    val landscape = containerSize.width > containerSize.height
    val restore = remember {
        PdfPageRestore(
            { page -> viewModel.onPageChanged(documentUri, page) },
            viewModel.pageMirror,
        )
    }
    val chromeHeight = remember { mutableIntStateOf(0) }
    var goToPageVisible by remember { mutableStateOf(false) }
    var sheetVisible by remember { mutableStateOf(false) }
    var liveLeftPage by remember { mutableIntStateOf(viewModel.pageMirror ?: 0) }

    LaunchedEffect(landscape) { viewModel.onOrientationChanged() }

    key(pageTurn, landscape) {
        PdfReaderSession(
            engine = engine,
            viewModel = viewModel,
            pageCount = pageCount,
            pageTurn = pageTurn,
            manualScale = manualScale,
            landscape = landscape,
            restore = restore,
            inkTool = inkTool,
            chromeVisibleState = chromeVisibleState,
            chromeHeight = chromeHeight,
            faceGestures = faceGestures,
            toggle = toggle,
            voicePageTurns = voicePageTurns,
            voiceToggle = voiceToggle,
            goToPageVisible = goToPageVisible,
            snackbarHostState = snackbarHostState,
            gesturesConfigured = gesturesConfigured,
            forwardGesture = forwardGesture,
            backwardGesture = backwardGesture,
            modifier = modifier,
            onDismissGoToPage = { goToPageVisible = false },
            onGoToPage = { goToPageVisible = true },
            onSettings = { sheetVisible = true },
            onLivePage = { liveLeftPage = it },
        )
    }

    if (sheetVisible) {
        PdfStyleSheet(
            pageTurn = pageTurn,
            onPageTurnSelect = { turn -> viewModel.onPageTurnSelect(turn, liveLeftPage) },
            onDismiss = { sheetVisible = false },
        )
    }
}

@Composable
private fun PdfReaderSession(
    engine: PdfRendererCore,
    viewModel: PdfReaderViewModel,
    pageCount: Int,
    pageTurn: PdfPageTurn,
    manualScale: Float?,
    landscape: Boolean,
    restore: PdfPageRestore,
    inkTool: InkToolState,
    chromeVisibleState: MutableState<Boolean>,
    chromeHeight: MutableIntState,
    faceGestures: FaceGestures,
    toggle: GestureToggle,
    voicePageTurns: VoicePageTurns,
    voiceToggle: VoiceToggle,
    goToPageVisible: Boolean,
    snackbarHostState: SnackbarHostState,
    gesturesConfigured: Boolean,
    forwardGesture: FaceGestureType,
    backwardGesture: FaceGestureType,
    modifier: Modifier = Modifier,
    onDismissGoToPage: () -> Unit,
    onGoToPage: () -> Unit,
    onSettings: () -> Unit,
    onLivePage: (Int) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val crops by viewModel.crops.collectAsStateWithLifecycle()
    val cropEditing by viewModel.cropEditor.collectAsStateWithLifecycle()
    val session = rememberSessionState(engine, pageTurn, landscape, pageCount, viewModel.pageMirror)
    val seedView = session.seedView
    val seedLeft = remember(pageTurn, landscape, seedView, pageCount) {
        pdfPageView(pageTurn, landscape, seedView, pageCount).left
    }
    val firstPainted = engine.pageBitmaps.containsKey(seedLeft) &&
        session.spreadStates.stateFor(seedView).initialised
    val showing = rememberSeedGate(restore, firstPainted, engine, seedLeft, viewModel)

    PdfSessionRuntime(
        restore = restore,
        session = session,
        pageTurn = pageTurn,
        landscape = landscape,
        pageCount = pageCount,
        firstPainted = firstPainted,
        onLivePage = onLivePage,
        scope = scope,
        faceGestures = faceGestures,
        forwardGesture = forwardGesture,
        backwardGesture = backwardGesture,
        voicePageTurns = voicePageTurns,
        inkTool = inkTool,
        cropEditing = cropEditing,
    )

    PdfReaderSessionBody(
        viewModel = viewModel,
        manualScale = manualScale,
        inkTool = inkTool,
        chromeVisibleState = chromeVisibleState,
        chromeHeight = chromeHeight,
        crops = crops,
        faceGestures = faceGestures,
        gesturesConfigured = gesturesConfigured,
        onToggleGestures = toggle.onToggle,
        voicePageTurns = voicePageTurns,
        onToggleVoice = voiceToggle.onToggle,
        session = session,
        showing = showing,
        snackbarHostState = snackbarHostState,
        modifier = modifier,
        onGoToPage = onGoToPage,
        onSettings = onSettings,
    )

    PdfSessionDialogs(
        viewModel = viewModel,
        session = session,
        scope = scope,
        cropEditing = cropEditing,
        pageCount = pageCount,
        twoPages = landscape,
        viewPages = session.currentView.pages,
        visible = goToPageVisible,
        onDismiss = onDismissGoToPage,
    )
}

@Composable
private fun PdfSessionRuntime(
    restore: PdfPageRestore,
    session: PdfSessionState,
    pageTurn: PdfPageTurn,
    landscape: Boolean,
    pageCount: Int,
    firstPainted: Boolean,
    onLivePage: (Int) -> Unit,
    scope: CoroutineScope,
    faceGestures: FaceGestures,
    forwardGesture: FaceGestureType,
    backwardGesture: FaceGestureType,
    voicePageTurns: VoicePageTurns,
    inkTool: InkToolState,
    cropEditing: PdfCropEditorState?,
) {
    PdfSessionEffects(
        restore = restore,
        pagerState = session.pagerState,
        pageTurn = pageTurn,
        landscape = landscape,
        pageCount = pageCount,
        firstPainted = firstPainted,
        onLivePage = onLivePage,
    )
    val pageTurnsSuppressed = !gesturesAllowed(documentReady = true, inkTool.annotating, cropEditing != null)
    PdfPageTurnBindings(faceGestures, session.navigator, scope, forwardGesture, backwardGesture, pageTurnsSuppressed)
    PdfVoicePageTurnBindings(voicePageTurns, session.navigator, scope, pageTurnsSuppressed)
}

@Composable
private fun SeedFailureReport(showing: Boolean, engine: PdfRendererCore, seedLeft: Int, onSeedFailed: () -> Unit) {
    if (showing) return
    if (engine.isFailed(seedLeft)) {
        LaunchedEffect(Unit) { onSeedFailed() }
    }
}

internal class PdfSessionState(
    val engine: PdfRendererCore,
    val pageTurn: PdfPageTurn,
    val landscape: Boolean,
    val pageCount: Int,
    val seedView: Int,
    val pagerState: PagerState,
    val navigator: PdfReaderNavigator,
    val spreadStates: PdfSpreadStates,
    val density: Float,
) {
    var containerPx by mutableStateOf(IntSize.Zero)
    val confirms = PdfInkConfirms()
    val cropConfirms = PdfCropConfirms()

    val currentView: PdfPageView
        get() = pdfPageView(pageTurn, landscape, pagerState.currentPage, pageCount)

    fun layout(crops: Map<Int, PdfCropRect>): PdfPairLayout? {
        if (containerPx == IntSize.Zero) return null
        val state = spreadStates.stateFor(pagerState.currentPage)
        return engine.pairLayout(currentView, containerPx, density, state.scale, state.offset, crops)
    }
}

@Composable
private fun rememberSessionState(
    engine: PdfRendererCore,
    pageTurn: PdfPageTurn,
    landscape: Boolean,
    pageCount: Int,
    mirror: Int?,
): PdfSessionState {
    val seedView = rememberSeedView(pageTurn, landscape, pageCount, mirror)
    val viewCount = pdfPageViewCount(pageTurn, landscape, pageCount)
    val initialView = seedView.coerceIn(0, (viewCount - 1).coerceAtLeast(0))
    val pagerState = remember(pageTurn, landscape, pageCount) {
        PagerState(currentPage = initialView, pageCount = { viewCount })
    }
    val navigator = remember(pagerState, pageTurn, landscape, pageCount) {
        PdfReaderNavigator(pagerState, pageTurn, landscape, pageCount)
    }
    val spreadStates = remember { PdfSpreadStates() }
    val density = LocalDensity.current.density
    return remember(
        engine,
        pageTurn,
        landscape,
        pageCount,
        seedView,
        pagerState,
        navigator,
        spreadStates,
        density,
    ) {
        PdfSessionState(engine, pageTurn, landscape, pageCount, seedView, pagerState, navigator, spreadStates, density)
    }
}

@Composable
private fun rememberSeedView(pageTurn: PdfPageTurn, landscape: Boolean, pageCount: Int, mirror: Int?): Int =
    remember(mirror, pageTurn, landscape, pageCount) {
        pdfViewIndexOfPage(pageTurn, landscape, mirror ?: 0, pageCount)
    }

@Composable
private fun PdfSessionEffects(
    restore: PdfPageRestore,
    pagerState: PagerState,
    pageTurn: PdfPageTurn,
    landscape: Boolean,
    pageCount: Int,
    firstPainted: Boolean,
    onLivePage: (Int) -> Unit,
) {
    LaunchedEffect(firstPainted) {
        if (firstPainted && !restore.applied) restore.markApplied()
    }
    LaunchedEffect(restore.applied) {
        if (restore.applied && !restore.repositioned) {
            restore.target?.let { target ->
                pagerState.scrollToPage(pdfViewIndexOfPage(pageTurn, landscape, target, pageCount))
            }
            restore.markRepositioned()
        }
    }
    LaunchedEffect(restore.repositioned) {
        if (restore.repositioned && !restore.settled) {
            try {
                withTimeout(PdfReaderScreenTokens.SETTLE_BOUND) {
                    snapshotFlow { pagerState.isScrollInProgress }.first { !it }
                }
            } catch (_: TimeoutCancellationException) {
            }
            restore.markSettled()
        }
    }
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage }.collect { index ->
            val left = pdfPageView(pageTurn, landscape, index, pageCount).left
            restore.onPageChanged(left)
            onLivePage(left)
        }
    }
    DisposableEffect(pagerState, restore) {
        onDispose {
            val drained = pdfPageView(pageTurn, landscape, pagerState.currentPage, pageCount).left
            restore.onPageChanged(drained)
            onLivePage(drained)
        }
    }
}

@Composable
private fun PdfReaderSessionBody(
    viewModel: PdfReaderViewModel,
    manualScale: Float?,
    inkTool: InkToolState,
    chromeVisibleState: MutableState<Boolean>,
    chromeHeight: MutableIntState,
    crops: Map<Int, PdfCropRect>,
    faceGestures: FaceGestures,
    gesturesConfigured: Boolean,
    onToggleGestures: () -> Unit,
    voicePageTurns: VoicePageTurns,
    onToggleVoice: () -> Unit,
    session: PdfSessionState,
    showing: Boolean,
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier,
    onGoToPage: () -> Unit,
    onSettings: () -> Unit,
) {
    val ink = rememberSessionInk(viewModel, inkTool, { session.layout(crops) }, session)
    val systemBars = WindowInsets.systemBars
    Box(
        modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.systemBars)
            .onSizeChanged { session.containerPx = it },
    ) {
        PdfPagerArea(
            session = session,
            manualScale = manualScale,
            ink = ink,
            crops = crops,
            showing = showing,
            chromeVisibleState = chromeVisibleState,
            viewModel = viewModel,
        )
        PdfSessionForeground(
            viewModel = viewModel,
            inkTool = inkTool,
            session = session,
            crops = crops,
            ink = ink,
            chromeVisibleState = chromeVisibleState,
            chromeHeight = chromeHeight,
            snackbarHostState = snackbarHostState,
            faceGestures = faceGestures,
            gesturesConfigured = gesturesConfigured,
            onToggleGestures = onToggleGestures,
            voicePageTurns = voicePageTurns,
            onToggleVoice = onToggleVoice,
            showing = showing,
            systemBars = systemBars,
            onGoToPage = onGoToPage,
            onSettings = onSettings,
        )
    }
}

@Composable
private fun rememberSessionInk(
    viewModel: PdfReaderViewModel,
    inkTool: InkToolState,
    layoutProvider: () -> PdfPairLayout?,
    session: PdfSessionState,
): PdfInkContent = rememberPdfInkContent(
    viewModel = viewModel,
    inkTool = inkTool,
    layout = layoutProvider,
    spreadState = { session.spreadStates.stateFor(session.pagerState.currentPage) },
)

@Composable
private fun BoxScope.PdfSessionForeground(
    viewModel: PdfReaderViewModel,
    inkTool: InkToolState,
    session: PdfSessionState,
    crops: Map<Int, PdfCropRect>,
    ink: PdfInkContent,
    chromeVisibleState: MutableState<Boolean>,
    chromeHeight: MutableIntState,
    snackbarHostState: SnackbarHostState,
    faceGestures: FaceGestures,
    gesturesConfigured: Boolean,
    onToggleGestures: () -> Unit,
    voicePageTurns: VoicePageTurns,
    onToggleVoice: () -> Unit,
    showing: Boolean,
    systemBars: WindowInsets,
    onGoToPage: () -> Unit,
    onSettings: () -> Unit,
) {
    val cropEditing by viewModel.cropEditor.collectAsStateWithLifecycle()
    val editor = if (showing) cropEditing else null
    if (showing) {
        PdfSessionOverlay(
            ink = ink,
            laidOutPages = session.currentView.pages.toSet(),
            container = session.containerPx,
            inkTool = inkTool,
            viewModel = viewModel,
        )
        if (editor != null) {
            BackHandler(onBack = viewModel::onCropEditorCancel)
            PdfCropEditor(
                engine = session.engine,
                state = editor,
                rect = viewModel.cropShownRect(editor.page),
                ink = ink,
                onDraft = viewModel::onCropDraftChange,
                systemBars = systemBars,
            )
        }
        val slots = inkChromeSlots(
            inkTool = inkTool,
            viewModel = viewModel,
            session = session,
            chromeVisibleState = chromeVisibleState,
            faceGestures = faceGestures,
            gesturesConfigured = gesturesConfigured,
            onToggleGestures = onToggleGestures,
            voicePageTurns = voicePageTurns,
            onToggleVoice = onToggleVoice,
            onGoToPage = onGoToPage,
            onSettings = onSettings,
            cropEditing = editor,
            crops = crops,
        )
        ReaderChrome(slots, editor != null, inkTool.annotating, chromeVisibleState, chromeHeight)
    }
    SnackbarHostWithClose(
        snackbarHostState,
        modifier = Modifier
            .snackbarModifier(LocalDensity.current, chromeHeight.intValue)
            .align(Alignment.BottomCenter),
    )
}

@Composable
private fun BoxScope.PdfPairInkOverlay(
    view: PdfPageView,
    spreadState: PdfSpreadState,
    containerPx: IntSize,
    isCurrent: Boolean,
    density: Float,
    session: PdfSessionState,
    currentInk: PdfInkContent,
    currentCrops: Map<Int, PdfCropRect>,
    editingNoteId: String?,
) {
    val layoutProvider = {
        session.engine.pairLayout(view, containerPx, density, spreadState.scale, spreadState.offset, currentCrops)
    }
    PdfSpreadInkOverlay(
        ink = currentInk,
        laidOutPages = view.pages.toSet(),
        layout = layoutProvider,
        crops = currentCrops,
        editingNoteId = editingNoteId,
        showLiveMark = isCurrent,
        tagged = isCurrent,
    )
}

@Composable
internal fun rememberEditingNoteId(viewModel: PdfReaderViewModel): String? {
    val id by remember(viewModel) {
        viewModel.noteDraft.map { it?.editingId }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(null)
    return id
}

@Composable
internal fun BoxScope.PdfSpreadInkOverlay(
    ink: PdfInkContent,
    laidOutPages: Set<Int>,
    layout: () -> PdfPairLayout?,
    crops: Map<Int, PdfCropRect>,
    editingNoteId: String?,
    showLiveMark: Boolean,
    tagged: Boolean,
) {
    val mapper = rememberPdfInkMapper(layout)
    val viewport = rememberInkViewport(layout)
    PdfInkOverlay(
        strokes = ink.strokes,
        mark = if (showLiveMark) ink.mark else null,
        pending = ink.pending,
        hidden = ink.hidden,
        laidOutPages = laidOutPages,
        visible = ink.visible,
        selectedId = ink.selectedId,
        mapper = mapper,
        viewport = viewport,
        noteRows = ink.noteRows,
        notePending = ink.notePending,
        noteSelectedId = ink.noteSelectedId,
        textMeasurer = ink.textMeasurer,
        noteHidden = ink.noteHidden,
        editingNoteId = editingNoteId,
        tagged = tagged,
        clip = Modifier.clipToPageCrops(
            layout = layout,
            pages = { laidOutPages },
            crops = { crops },
        ),
    )
}

@Composable
internal fun BoxScope.PdfSessionOverlay(
    ink: PdfInkContent,
    laidOutPages: Set<Int>,
    container: IntSize,
    inkTool: InkToolState,
    viewModel: PdfReaderViewModel,
) {
    val draft by viewModel.noteDraft.collectAsStateWithLifecycle()
    val current = draft
    PdfInkSelectionOverlay(
        laidOutPages = laidOutPages,
        container = container,
        selectedId = ink.selectedId,
        selectionAnchor = ink.selectionAnchor,
        mapper = ink.mapper,
        viewport = ink.viewport,
        onDelete = ink.onDelete,
    )
    if (current != null && current.page in laidOutPages) {
        PdfTextNoteEditor(
            draft = current,
            tool = inkTool,
            textMeasurer = ink.textMeasurer,
            anchor = { ink.mapper.offsetOf(InkPoint(current.page, current.x, current.y)) },
            viewport = ink.viewport,
            container = container,
            onText = viewModel::onNoteDraftText,
            onCommit = viewModel::commitNoteDraftText,
            onBounds = ink.onEditorBounds,
            onAnchorMove = { candidate -> ink.mapper.pointAt(candidate)?.let(viewModel::onNoteDraftAnchored) },
        )
    }
}

@Composable
internal fun rememberPdfInkContent(
    viewModel: PdfReaderViewModel,
    inkTool: InkToolState,
    layout: () -> PdfPairLayout?,
    spreadState: () -> PdfSpreadState,
): PdfInkContent {
    val strokes by viewModel.inkStrokes.collectAsStateWithLifecycle()
    val mark by viewModel.liveMark.collectAsStateWithLifecycle()
    val pending by viewModel.pendingStrokes.collectAsStateWithLifecycle()
    val hidden by viewModel.hiddenStrokes.collectAsStateWithLifecycle()
    val noteHidden by viewModel.hiddenNotes.collectAsStateWithLifecycle()
    val noteRows by viewModel.textNotes.collectAsStateWithLifecycle()
    val notePending by viewModel.pendingNotes.collectAsStateWithLifecycle()
    val textMeasurer = rememberTextMeasurer(cacheSize = PdfInkLayerTokens.NOTE_CACHE_SIZE)
    val screen = remember { PdfInkScreenState() }
    val mapper = rememberPdfInkMapper(layout)
    val viewport = rememberInkViewport(layout)
    val navigation = rememberPdfInkNavigation(
        state = spreadState,
        layout = layout,
        zoomBounds = PdfReaderScreenTokens.ZOOM_BOUNDS,
        onZoom = viewModel::updateManualScale,
    )
    val density = LocalDensity.current
    val latestTool = rememberUpdatedState(inkTool)
    val scope = rememberCoroutineScope()
    val noteCandidates = rememberNoteCandidates(mapper, viewport, noteRows, notePending, noteHidden, textMeasurer)
    return pdfInkContent(
        viewModel = viewModel,
        inkTool = inkTool,
        latestTool = latestTool,
        strokes = strokes,
        mark = mark,
        pending = pending,
        hidden = hidden,
        noteHidden = noteHidden,
        noteRows = noteRows,
        notePending = notePending,
        mapper = mapper,
        navigation = navigation,
        viewport = viewport,
        scope = scope,
        density = density,
        screen = screen,
        textMeasurer = textMeasurer,
        noteCandidates = noteCandidates,
    )
}

private fun pdfInkContent(
    viewModel: PdfReaderViewModel,
    inkTool: InkToolState,
    latestTool: State<InkToolState>,
    strokes: List<InkStroke>,
    mark: InkStroke?,
    pending: List<InkStroke>,
    hidden: Set<String>,
    noteHidden: Set<String>,
    noteRows: List<PdfTextNote>,
    notePending: List<PdfTextNote>,
    mapper: PdfInkMapper,
    navigation: PdfInkNavigation,
    viewport: () -> InkViewport,
    scope: CoroutineScope,
    density: Density,
    screen: PdfInkScreenState,
    textMeasurer: TextMeasurer,
    noteCandidates: (Int) -> List<NoteCandidate>,
): PdfInkContent = PdfInkContent(
    annotating = inkTool.annotating,
    visible = inkTool.visible,
    strokes = strokes,
    mark = mark,
    pending = pending,
    hidden = hidden,
    selectedId = inkTool.selectedId,
    selectionAnchor = screen.selectionAnchor,
    mapper = mapper,
    navigation = navigation,
    viewport = viewport,
    scope = scope,
    selectionSlop = { zoom -> slopPdf(with(density) { PdfInkHostTokens.SELECTION_SLOP.toPx() }, zoom) },
    onProgress = viewModel::onInkProgress,
    onStroke = { stroke -> viewModel.onInkCommitted(stroke.page, stroke.points) },
    onTap = { offset, slopPdf ->
        val point = mapper.pointAt(offset)
        if (point != null && !tapHitsEditor(screen.editorBounds, screen.pageAreaRoot, offset)) {
            val tool = latestTool.value
            val candidates = noteCandidates(point.page)
            when {
                tool.selecting -> {
                    screen.selectionAnchor = point
                    viewModel.onInkTap(point.page, point.x, point.y, slopPdf, candidates, viewport().inkScale)
                }

                tool.tool == InkTool.TEXT -> {
                    viewModel.onInkTap(point.page, point.x, point.y, slopPdf, candidates, viewport().inkScale)
                }

                else -> viewModel.onInkCommitted(point.page, listOf(point.x, point.y))
            }
        }
    },
    onTapOffPage = { offset ->
        if (!tapHitsEditor(screen.editorBounds, screen.pageAreaRoot, offset)) viewModel.commitNoteDraft()
    },
    onDelete = viewModel::onSelectionDelete,
    noteRows = noteRows,
    notePending = notePending,
    noteHidden = noteHidden,
    noteSelectedId = if (inkTool.selectedKind == InkSelectionKind.NOTE) inkTool.selectedId else null,
    textMeasurer = textMeasurer,
    editorBounds = screen.editorBounds,
    pageAreaRoot = screen.pageAreaRoot,
    onEditorBounds = { screen.editorBounds = it },
    onPageAreaPositioned = { screen.pageAreaRoot = it },
    noteCandidates = noteCandidates,
)

@Composable
private fun BoxScope.PdfPagerArea(
    session: PdfSessionState,
    manualScale: Float?,
    ink: PdfInkContent,
    crops: Map<Int, PdfCropRect>,
    showing: Boolean,
    chromeVisibleState: MutableState<Boolean>,
    viewModel: PdfReaderViewModel,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current.density
    val editingNoteId = rememberEditingNoteId(viewModel)
    val cropEditing by viewModel.cropEditor.collectAsStateWithLifecycle()
    val currentInk by rememberUpdatedState(ink)
    val currentCrops by rememberUpdatedState(crops)
    val currentCropEditing by rememberUpdatedState(cropEditing != null)
    Box(
        modifier
            .fillMaxSize()
            .testTag(PdfReaderScreenTokens.PAGE_AREA)
            .onGloballyPositioned { ink.onPageAreaPositioned(it.positionInRoot()) }
            .pdfPageAreaGestures(
                showing = showing,
                currentInk = currentInk,
                cropEditing = currentCropEditing,
                chromeVisibleState = chromeVisibleState,
            ),
    ) {
        PdfPairPager(
            engine = session.engine,
            pagerState = session.pagerState,
            turn = session.pageTurn,
            landscape = session.landscape,
            pageCount = session.pageCount,
            manualScale = manualScale,
            annotating = currentInk.annotating,
            cropEditing = currentCropEditing,
            showing = showing,
            zoomBounds = PdfReaderScreenTokens.ZOOM_BOUNDS,
            states = session.spreadStates,
            onManualZoom = viewModel::updateManualScale,
            onResetZoom = viewModel::resetZoom,
            crops = currentCrops,
            inkOverlay = { viewIndex, view, spreadState, containerPx ->
                PdfPairInkOverlay(
                    view = view,
                    spreadState = spreadState,
                    containerPx = containerPx,
                    isCurrent = viewIndex == session.pagerState.currentPage,
                    density = density,
                    session = session,
                    currentInk = currentInk,
                    currentCrops = currentCrops,
                    editingNoteId = editingNoteId,
                )
            },
        )
        if (!showing) PdfReaderLoading(Modifier.testTag(PdfReaderScreenTokens.POSITIONING))
    }
}

@Composable
private fun Modifier.pdfPageAreaGestures(
    showing: Boolean,
    currentInk: PdfInkContent,
    cropEditing: Boolean,
    chromeVisibleState: MutableState<Boolean>,
): Modifier {
    val viewConfiguration = LocalViewConfiguration.current
    return if (!showing || cropEditing) {
        this
    } else if (currentInk.annotating) {
        pdfInkPageGestures(
            annotating = true,
            mapper = currentInk.mapper,
            navigation = currentInk.navigation,
            scope = currentInk.scope,
            onStroke = currentInk.onStroke,
            onProgress = currentInk.onProgress,
            onTap = { offset -> currentInk.onTap(offset, currentInk.tapSlopPdf()) },
            onOffPageTap = currentInk.onTapOffPage,
        )
    } else {
        toggleChromeOnLongPress(chromeVisibleState, viewConfiguration)
    }
}

@Composable
private fun inkChromeSlots(
    inkTool: InkToolState,
    viewModel: PdfReaderViewModel,
    session: PdfSessionState,
    chromeVisibleState: MutableState<Boolean>,
    faceGestures: FaceGestures,
    gesturesConfigured: Boolean,
    onToggleGestures: () -> Unit,
    voicePageTurns: VoicePageTurns,
    onToggleVoice: () -> Unit,
    onGoToPage: () -> Unit,
    onSettings: () -> Unit,
    cropEditing: PdfCropEditorState?,
    crops: Map<Int, PdfCropRect>,
): List<ReaderToolbarSlot> {
    val scope = rememberCoroutineScope()
    val cropActive = cropToolActive(session.currentView.pages, crops)
    return when {
        cropEditing != null -> pdfCropToolbarSlots(
            state = cropToolbarState(cropEditing, crops, viewModel.cropShownRect(cropEditing.page)),
            actions = cropToolbarActions(viewModel, session, cropEditing, onGoToPage),
        )

        inkTool.annotating -> inkToolbarSlots(
            state = inkTool,
            sizes = PdfInkTools.ladder(inkTool.tool),
            tools = listOf(InkTool.PEN, InkTool.HIGHLIGHTER, InkTool.TEXT),
            onTool = viewModel::onToolSelect,
            onColor = viewModel::onColorSelect,
            onWidth = viewModel::onWidthSelect,
            onSelect = viewModel::onSelectModeToggle,
            onClear = { session.confirms.clearVisible = true },
            onClose = viewModel::onAnnotateToggle,
        )

        else -> pdfReaderToolbarSlots(
            navigator = session.navigator,
            scope = scope,
            onGoToPage = onGoToPage,
            onSettings = onSettings,
            onAnnotate = viewModel::onAnnotateToggle,
            onToggleAnnotations = viewModel::onInkVisibilityToggle,
            onStripAnnotations = { session.confirms.stripVisible = true },
            onCrop = viewModel::onCropEditorOpen,
            cropActive = cropActive,
            onHideToolbar = { chromeVisibleState.value = false },
            faceGestures = faceGestures,
            gesturesConfigured = gesturesConfigured,
            onToggleGestures = onToggleGestures,
            voice = voicePageTurns,
            onToggleVoice = onToggleVoice,
            annotationsVisible = inkTool.visible,
        )
    }
}

@Composable
internal fun PdfReaderLoading(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        LoadingSpinner()
    }
}

@Composable
private fun BoxScope.ReaderChrome(
    slots: List<ReaderToolbarSlot>,
    cropEditing: Boolean,
    annotating: Boolean,
    chromeVisibleState: MutableState<Boolean>,
    chromeHeight: MutableIntState,
) {
    val toolbarId = when {
        cropEditing -> PdfCropToolbarSlots.TOOLBAR_ID
        annotating -> PdfReaderScreenTokens.INK_TOOLBAR_ID
        else -> PdfReaderScreenTokens.NAV_TOOLBAR_ID
    }
    ReaderToolbarHost(
        visible = chromeVisibleState.value,
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .testTag(PdfReaderScreenTokens.PDF_CHROME)
            .onSizeChanged { chromeHeight.intValue = it.height },
        content = {
            ReaderToolbar(slots, id = toolbarId)
        },
    )
}

private fun Modifier.snackbarModifier(density: Density, chromeHeight: Int): Modifier =
    padding(bottom = with(density) { chromeHeight.toDp() })

@Composable
private fun PdfSessionDialogs(
    viewModel: PdfReaderViewModel,
    session: PdfSessionState,
    scope: CoroutineScope,
    cropEditing: PdfCropEditorState?,
    pageCount: Int,
    twoPages: Boolean,
    viewPages: List<Int>,
    visible: Boolean,
    onDismiss: () -> Unit,
) {
    PdfReaderDialogs(
        goToPageVisible = visible,
        navigator = session.navigator,
        pageCount = pageCount,
        scope = scope,
        session = session,
        cropEditing = cropEditing,
        onCropPageSelect = viewModel::onCropPageSelect,
        onCropApplyAll = viewModel::onCropApplyToAll,
        onCropAutoAll = viewModel::onCropAutoDetectAll,
        onCropResetAll = viewModel::onCropResetAll,
        onClearView = viewModel::onClearView,
        onStripAllInk = viewModel::onStripAllInk,
        twoPages = twoPages,
        viewPages = viewPages,
        onDismiss = onDismiss,
    )
}

@Composable
private fun PdfReaderDialogs(
    goToPageVisible: Boolean,
    navigator: PdfReaderNavigator,
    pageCount: Int,
    scope: CoroutineScope,
    session: PdfSessionState,
    cropEditing: PdfCropEditorState?,
    onCropPageSelect: (Int) -> Unit,
    onCropApplyAll: () -> Unit,
    onCropAutoAll: () -> Unit,
    onCropResetAll: () -> Unit,
    onClearView: (List<Int>) -> Unit,
    onStripAllInk: () -> Unit,
    twoPages: Boolean,
    viewPages: List<Int>,
    onDismiss: () -> Unit,
) {
    val editor = cropEditing
    if (editor != null) {
        GoToPageHost(
            visible = goToPageVisible,
            currentPage = editor.page + 1,
            pageCount = editor.pageCount,
            onPageSelected = onCropPageSelect,
            onDismiss = onDismiss,
        )
    } else {
        GoToPageHost(
            visible = goToPageVisible,
            currentPage = navigator.currentPage + 1,
            pageCount = pageCount,
            onPageSelected = { page -> scope.launch { navigator.goToPage(page) } },
            onDismiss = onDismiss,
        )
    }
    PdfInkConfirmHost(
        confirms = session.confirms,
        twoPages = twoPages,
        viewPages = viewPages,
        onClearView = onClearView,
        onStripAllInk = onStripAllInk,
    )
    PdfCropConfirmHost(
        confirms = session.cropConfirms,
        onApplyAll = onCropApplyAll,
        onAutoAll = onCropAutoAll,
        onResetAll = onCropResetAll,
    )
}

@Composable
private fun GoToPageHost(
    visible: Boolean,
    currentPage: Int,
    pageCount: Int,
    onPageSelected: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    if (!visible) return
    GoToPageDialog(
        currentPage = currentPage,
        pageCount = pageCount,
        onPageSelected = { page ->
            onDismiss()
            onPageSelected(page)
        },
        onDismiss = onDismiss,
    )
}

private fun readerFailureReason(reason: PdfOpenFailure): ReaderFailureReason = when (reason) {
    PdfOpenFailure.NOT_FOUND -> ReaderFailureReason.NOT_FOUND
    PdfOpenFailure.PERMISSION_DENIED -> ReaderFailureReason.PERMISSION_DENIED
    PdfOpenFailure.UNSUPPORTED -> ReaderFailureReason.UNSUPPORTED
}

private object PdfReaderScreenTokens {
    const val PAGE_AREA = "pageArea"
    const val POSITIONING = "positioning"
    const val PDF_CHROME = "readerChrome"
    const val MIN_ZOOM = 0.5f
    const val MAX_ZOOM = 5f
    const val NAV_TOOLBAR_ID = "pdf.nav"
    const val INK_TOOLBAR_ID = "pdf.ink"
    val SETTLE_BOUND = 5.seconds

    val ZOOM_BOUNDS: ClosedFloatingPointRange<Float> = MIN_ZOOM..MAX_ZOOM
}
