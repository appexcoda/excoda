@file:OptIn(kotlin.contracts.ExperimentalContracts::class, ExperimentalUnsignedTypes::class)

package app.excoda.ui.reader.alphatab

import alphaTab.AlphaTabView
import alphaTab.model.Score
import android.content.Context
import android.content.res.Configuration
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.excoda.R
import app.excoda.data.files.DocumentType
import app.excoda.data.ink.AlphaTabInkStroke
import app.excoda.ui.SnackbarHostWithClose
import app.excoda.ui.gestures.FaceGestureType
import app.excoda.ui.gestures.FaceGestures
import app.excoda.ui.reader.GesturePageTurnEffect
import app.excoda.ui.reader.GoToPageDialog
import app.excoda.ui.reader.ReaderDocumentFailure
import app.excoda.ui.reader.ReaderFaceGestures
import app.excoda.ui.reader.ReaderFailureReason
import app.excoda.ui.reader.ReaderVoicePageTurns
import app.excoda.ui.reader.VoicePageTurnEffect
import app.excoda.ui.reader.VoiceToolbarTokens
import app.excoda.ui.reader.VoiceToolbarWiring
import app.excoda.ui.reader.chrome.ChipActiveColors
import app.excoda.ui.reader.chrome.InkToolState
import app.excoda.ui.reader.chrome.ReaderToolbar
import app.excoda.ui.reader.chrome.ReaderToolbarHost
import app.excoda.ui.reader.chrome.ReaderToolbarSlot
import app.excoda.ui.reader.gesturesAllowed
import app.excoda.ui.reader.hasUsableGesture
import app.excoda.ui.reader.onSwipeToTurnPage
import app.excoda.ui.reader.toggleChromeOnLongPress
import app.excoda.ui.showSnackbarWithClose
import app.excoda.ui.theme.selectedTabPillColors
import app.excoda.ui.voice.VoicePageTurns
import app.excoda.ui.voice.VoiceToggle
import kotlinx.coroutines.launch

@Composable
fun AlphaTabReaderScreen(
    uri: String,
    documentType: DocumentType,
    onDocumentFailure: (ReaderDocumentFailure) -> Unit,
    modifier: Modifier = Modifier,
    faceGestures: FaceGestures,
    voicePageTurns: VoicePageTurns,
    settingsUri: String? = null,
    viewModel: AlphaTabReaderViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val trackNames by viewModel.trackNames.collectAsStateWithLifecycle()
    val annotating by viewModel.annotating.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val alphaTabView = remember(context) { AlphaTabView(context.applicationContext, null) }
    val session = rememberAlphaTabSession(context, density, alphaTabView, viewModel)
    DisposableEffect(session) { onDispose { session.release() } }
    AlphaTabViewDestroyEffect(alphaTabView)
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { session.stopPlayback() }
    val documentUri = remember(uri) { uri.toUri() }
    val settingsKey = remember(documentUri, settingsUri) { settingsUri?.toUri() ?: documentUri }
    LaunchedEffect(documentUri, settingsKey) { viewModel.ensureOpen(documentUri, settingsKey) }

    val current = state
    val gestureScope = rememberCoroutineScope()
    val gestureSnackbarHostState = remember { SnackbarHostState() }
    val pageTurnsAllowed = gesturesAllowed(current is AlphaTabReaderUiState.Ready, annotating, editing = false)
    AlphaTabReaderGestures(
        voicePageTurns = voicePageTurns,
        faceGestures = faceGestures,
        uri = uri,
        pageTurnsAllowed = pageTurnsAllowed,
        onShowSnackbar = { message ->
            gestureScope.launch { gestureSnackbarHostState.showSnackbarWithClose(message) }
        },
        current = current,
        session = session,
        viewModel = viewModel,
        alphaTabView = alphaTabView,
        trackNames = trackNames,
        documentType = documentType,
        annotating = annotating,
        modifier = modifier,
        snackbarHostState = gestureSnackbarHostState,
        onDocumentFailure = onDocumentFailure,
    )
}

@Composable
private fun AlphaTabReaderGestures(
    voicePageTurns: VoicePageTurns,
    faceGestures: FaceGestures,
    uri: String,
    pageTurnsAllowed: Boolean,
    onShowSnackbar: (String) -> Unit,
    current: AlphaTabReaderUiState,
    session: AlphaTabSession,
    viewModel: AlphaTabReaderViewModel,
    alphaTabView: AlphaTabView,
    trackNames: List<String?>,
    documentType: DocumentType,
    annotating: Boolean,
    modifier: Modifier = Modifier,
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
            when (current) {
                is AlphaTabReaderUiState.Failed -> {
                    val message = stringResource(failureBody(current.reason))
                    LaunchedEffect(current.reason) {
                        onDocumentFailure(
                            ReaderDocumentFailure(uri, readerFailureReason(current.reason), message),
                        )
                    }
                }

                AlphaTabReaderUiState.Loading, is AlphaTabReaderUiState.Ready -> AlphaTabReaderBody(
                    session = session,
                    viewModel = viewModel,
                    alphaTabView = alphaTabView,
                    state = current,
                    trackNames = trackNames,
                    documentType = documentType,
                    annotating = annotating,
                    modifier = modifier,
                    snackbarHostState = snackbarHostState,
                    gesturesEnabled = faceGestures.controller.isEnabled.collectAsStateWithLifecycle().value,
                    onToggleGestures = toggle.onToggle,
                    voicePageTurns = voicePageTurns,
                    voiceToggle = voiceToggle,
                    faceTracked = faceGestures.host.isFaceTracking.collectAsStateWithLifecycle().value,
                    gesturesConfigured = gestureSettings.hasUsableGesture(),
                    faceGestures = faceGestures,
                    forwardGesture = gestureSettings.forwardGesture,
                    backwardGesture = gestureSettings.backwardGesture,
                )
            }
            toggle.consentDialog()
            voiceToggle.consentDialog()
        }
    }
}

@Composable
private fun AlphaTabViewDestroyEffect(alphaTabView: AlphaTabView) {
    DisposableEffect(alphaTabView) {
        var attached = alphaTabView.isAttachedToWindow
        val listener = object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                attached = true
            }

            override fun onViewDetachedFromWindow(v: View) = Unit
        }
        alphaTabView.addOnAttachStateChangeListener(listener)
        onDispose {
            alphaTabView.removeOnAttachStateChangeListener(listener)
            if (!attached) {
                alphaTabView.api.destroy()
            }
        }
    }
}

@Composable
private fun rememberAlphaTabSession(
    context: Context,
    density: Float,
    alphaTabView: AlphaTabView,
    viewModel: AlphaTabReaderViewModel,
): AlphaTabSession {
    val cursorColors = rememberCursorColors()
    return remember(context, density, cursorColors) {
        AlphaTabSession(
            engineFactory = { events -> AndroidAlphaTabEngine(alphaTabView, events, cursorColors) },
            density = density,
            listener = viewModel.sessionListener(),
        )
    }
}

@Composable
private fun AlphaTabReaderBody(
    session: AlphaTabSession,
    viewModel: AlphaTabReaderViewModel,
    alphaTabView: AlphaTabView,
    state: AlphaTabReaderUiState,
    trackNames: List<String?>,
    documentType: DocumentType,
    annotating: Boolean,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState,
    gesturesEnabled: Boolean,
    onToggleGestures: () -> Unit,
    voicePageTurns: VoicePageTurns,
    voiceToggle: VoiceToggle,
    faceTracked: Boolean,
    gesturesConfigured: Boolean,
    faceGestures: FaceGestures,
    forwardGesture: FaceGestureType,
    backwardGesture: FaceGestureType,
) {
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val body = rememberAlphaTabBodyState(viewModel, session)
    val chrome = rememberAlphaTabChromeState(viewModel, alphaTabView)
    val renderInProgress by session.renderInProgress.collectAsStateWithLifecycle()
    val revealed by session.revealed.collectAsStateWithLifecycle()
    val ready = state as? AlphaTabReaderUiState.Ready
    AlphaTabReaderEffects(
        session, viewModel, faceGestures, voicePageTurns, forwardGesture, backwardGesture, state, annotating,
        body.style, landscape,
    )
    val slots = alphaTabReaderSlots(
        session = session,
        viewModel = viewModel,
        ready = ready,
        annotating = annotating,
        chrome = chrome,
        gesturesEnabled = gesturesEnabled,
        gesturesConfigured = gesturesConfigured,
        faceTracked = faceTracked,
        onToggleGestures = onToggleGestures,
        voice = voicePageTurns,
        onToggleVoice = voiceToggle.onToggle,
    )

    AlphaTabScoreArea(
        alphaTabView = alphaTabView,
        session = session,
        rendered = body.rendered,
        loading = AlphaTabLoadingOverlay.shouldShow(state, body.rendered),
        showChrome = AlphaTabLoadingOverlay.shouldShowChrome(state, revealed),
        playbackActive = state is AlphaTabReaderUiState.Ready && state.isPlaying,
        density = LocalDensity.current,
        chromeVisible = chrome.visible,
        chromeHeight = chrome.height,
        slots = slots,
        annotating = annotating,
        snackbarHostState = snackbarHostState,
        modifier = modifier,
        chrome = chrome,
        spread = (ready?.columns ?: 1) > 1,
        ink = body.ink,
        inkVisible = body.rendered && !renderInProgress,
        onDeleteSelected = viewModel::onInkDeleteSelected,
        onStripConfirm = {
            chrome.confirms.stripVisible = false
            viewModel.onInkStripAll()
        },
        onStripDismiss = { chrome.confirms.stripVisible = false },
        onClearConfirm = {
            chrome.confirms.clearVisible = false
            chrome.overlay.value?.clearVisibleAnnotations()
        },
        onClearDismiss = { chrome.confirms.clearVisible = false },
    )
    AlphaTabReaderBodyDialogs(ready, session, viewModel, body, trackNames, documentType, chrome)
}

@Composable
private fun alphaTabReaderSlots(
    session: AlphaTabSession,
    viewModel: AlphaTabReaderViewModel,
    ready: AlphaTabReaderUiState.Ready?,
    annotating: Boolean,
    chrome: AlphaTabChromeState,
    gesturesEnabled: Boolean,
    gesturesConfigured: Boolean,
    faceTracked: Boolean,
    onToggleGestures: () -> Unit,
    voice: VoicePageTurns,
    onToggleVoice: () -> Unit,
): List<ReaderToolbarSlot> {
    val visibility = chrome.visibility
    val speed by viewModel.playbackSpeed.collectAsStateWithLifecycle()
    val metronomeActive by viewModel.metronomeActive.collectAsStateWithLifecycle()
    val countInActive by viewModel.countInActive.collectAsStateWithLifecycle()
    val inkTool by viewModel.inkTool.collectAsStateWithLifecycle()
    var speedMenuVisible by remember { mutableStateOf(false) }
    val voiceOn by voice.controller.isEnabled.collectAsStateWithLifecycle()
    val voiceListening by voice.host.isListening.collectAsStateWithLifecycle()
    val voiceSupported by voice.controller.isSupported.collectAsStateWithLifecycle()
    if (ready == null) return emptyList()
    return when {
        annotating -> alphaTabAnnotationSlots(
            tool = inkTool,
            onTool = viewModel::onInkToolSelect,
            onColor = viewModel::onInkColorSelect,
            onWidth = viewModel::onInkWidthSelect,
            onSelect = viewModel::onInkSelectModeToggle,
            onClear = { chrome.confirms.clearVisible = true },
            onClose = viewModel::onAnnotateToggle,
        )

        else -> alphaTabToolbarSlots(
            session = session,
            viewModel = viewModel,
            state = ready,
            speed = speed,
            annotationsVisible = inkTool.visible,
            metronomeActive = metronomeActive,
            countInActive = countInActive,
            speedMenuVisible = speedMenuVisible,
            onSpeedMenuVisibleChange = { speedMenuVisible = it },
            onGoToPage = { visibility.goToPage = true },
            onStyleSettings = {
                session.stopPlayback()
                visibility.style = true
            },
            onToggleLoop = { if (ready.isLoopActive) session.clearLoop() else visibility.loop = true },
            onToggleAnnotations = viewModel::onInkVisibilityToggle,
            onStripAnnotations = { chrome.confirms.stripVisible = true },
            onHideToolbar = { chrome.visible.value = false },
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
        )
    }
}

@Composable
private fun AlphaTabReaderBodyDialogs(
    ready: AlphaTabReaderUiState.Ready?,
    session: AlphaTabSession,
    viewModel: AlphaTabReaderViewModel,
    body: AlphaTabBodyState,
    trackNames: List<String?>,
    documentType: DocumentType,
    chrome: AlphaTabChromeState,
) {
    val style = body.style
    val visibility = chrome.visibility
    if (ready == null) return
    AlphaTabReaderDialogs(
        session = session,
        viewModel = viewModel,
        state = ready,
        style = style,
        trackNames = trackNames,
        documentType = documentType,
        goToPageVisible = visibility.goToPage,
        styleVisible = visibility.style,
        loopVisible = visibility.loop,
        onGoToPageDismiss = { visibility.goToPage = false },
        onStyleDismiss = { visibility.style = false },
        onLoopDismiss = { visibility.loop = false },
    )
}

@Composable
private fun AlphaTabPageTurnEffect(
    session: AlphaTabSession,
    faceGestures: FaceGestures,
    forwardGesture: FaceGestureType,
    backwardGesture: FaceGestureType,
    playbackActive: Boolean,
    annotating: Boolean,
) {
    GesturePageTurnEffect(
        host = faceGestures.host,
        forwardGesture = forwardGesture,
        backwardGesture = backwardGesture,
        playbackActive = playbackActive,
        suppressed = annotating,
        onNextPage = { session.nextPage() },
        onPreviousPage = { session.previousPage() },
    )
}

@Composable
private fun AlphaTabReaderEffects(
    session: AlphaTabSession,
    viewModel: AlphaTabReaderViewModel,
    faceGestures: FaceGestures,
    voicePageTurns: VoicePageTurns,
    forwardGesture: FaceGestureType,
    backwardGesture: FaceGestureType,
    state: AlphaTabReaderUiState,
    annotating: Boolean,
    style: AlphaTabStyleSettings,
    landscape: Boolean,
) {
    val playbackActive = state is AlphaTabReaderUiState.Ready && state.isPlaying
    AlphaTabPageTurnEffect(session, faceGestures, forwardGesture, backwardGesture, playbackActive, annotating)
    AlphaTabVoicePageTurnEffect(session, voicePageTurns, playbackActive, annotating)
    AlphaTabAttachEffect(session, viewModel, viewModel.score, style, landscape)
}

@Composable
private fun AlphaTabVoicePageTurnEffect(
    session: AlphaTabSession,
    voice: VoicePageTurns,
    playbackActive: Boolean,
    annotating: Boolean,
) {
    VoicePageTurnEffect(
        host = voice.host,
        playbackActive = playbackActive,
        suppressed = annotating,
        onNextPage = { session.nextPage() },
        onPreviousPage = { session.previousPage() },
    )
}

private class AlphaTabBodyState(val style: AlphaTabStyleSettings, val rendered: Boolean, val ink: AlphaTabInkState)

@Composable
private fun rememberAlphaTabBodyState(
    viewModel: AlphaTabReaderViewModel,
    session: AlphaTabSession,
): AlphaTabBodyState {
    val style by viewModel.style.collectAsStateWithLifecycle()
    val rendered by session.rendered.collectAsStateWithLifecycle()
    val ink = rememberAlphaTabInkState(viewModel, session)
    return remember(style, rendered, ink) { AlphaTabBodyState(style, rendered, ink) }
}

private class AlphaTabChromeState(
    val visible: MutableState<Boolean>,
    val height: MutableIntState,
    val visibility: AlphaTabReaderVisibility,
    val confirms: AlphaTabInkConfirms,
    val overlay: MutableState<AlphaTabInkOverlayView?>,
)

@Composable
private fun rememberAlphaTabChromeState(
    viewModel: AlphaTabReaderViewModel,
    alphaTabView: AlphaTabView,
): AlphaTabChromeState {
    val visible = remember { mutableStateOf(true) }
    val height = remember { mutableIntStateOf(0) }
    val visibility = remember { AlphaTabReaderVisibility() }
    val confirms = remember { AlphaTabInkConfirms() }
    val overlay = rememberAlphaTabInkOverlay(alphaTabView, rememberAlphaTabInkHost(viewModel))
    return remember(viewModel, alphaTabView) {
        AlphaTabChromeState(visible, height, visibility, confirms, overlay)
    }
}

private class AlphaTabInkState(
    val tool: InkToolState,
    val strokes: List<AlphaTabInkStroke>,
    val pending: List<AlphaTabInkStroke>,
    val hidden: Set<String>,
    val selection: Offset?,
    val frame: AlphaTabInkFrame?,
)

@Composable
private fun rememberAlphaTabInkState(viewModel: AlphaTabReaderViewModel, session: AlphaTabSession): AlphaTabInkState {
    val tool by viewModel.inkTool.collectAsStateWithLifecycle()
    val strokes by viewModel.inkStrokes.collectAsStateWithLifecycle()
    val pending by viewModel.inkLiveStrokes.collectAsStateWithLifecycle()
    val hidden by viewModel.inkHiddenStrokes.collectAsStateWithLifecycle()
    val selection by viewModel.inkSelection.collectAsStateWithLifecycle()
    val frame by session.inkFrame.collectAsStateWithLifecycle()
    return remember(tool, strokes, pending, hidden, selection, frame) {
        AlphaTabInkState(tool, strokes, pending, hidden, selection, frame)
    }
}

private class AlphaTabReaderVisibility {
    var goToPage by mutableStateOf(false)
    var style by mutableStateOf(false)
    var loop by mutableStateOf(false)
}

@Composable
private fun AlphaTabAttachEffect(
    session: AlphaTabSession,
    viewModel: AlphaTabReaderViewModel,
    score: Score?,
    style: AlphaTabStyleSettings,
    landscape: Boolean,
) {
    val currentScore by rememberUpdatedState(score)
    val scope = rememberCoroutineScope()
    var attachedScore by remember(session) { mutableStateOf<Score?>(null) }
    val sync = remember(session, landscape) {
        AlphaTabDeferredStyleSync(
            awaitFrame = { withFrameNanos { } },
            apply = { next ->
                val current = currentScore
                if (current == null) return@AlphaTabDeferredStyleSync
                if (attachedScore !== current) {
                    attachedScore = current
                    session.attach(
                        current,
                        next,
                        viewModel.pageMirror,
                        viewModel.playbackSpeed.value,
                        metronomeActive = viewModel.metronomeActive.value,
                        countInActive = viewModel.countInActive.value,
                        landscape = landscape,
                        staffVisibility = viewModel.staffVisibility,
                    )
                } else {
                    session.sync(next, landscape)
                }
            },
        )
    }
    LaunchedEffect(session) { viewModel.onSessionStarted() }
    LaunchedEffect(session, score) {
        val current = score ?: return@LaunchedEffect
        if (attachedScore !== current) {
            attachedScore = current
            session.attach(
                current,
                style,
                viewModel.pageMirror,
                viewModel.playbackSpeed.value,
                metronomeActive = viewModel.metronomeActive.value,
                countInActive = viewModel.countInActive.value,
                landscape = landscape,
                staffVisibility = viewModel.staffVisibility,
            )
        }
    }
    LaunchedEffect(style) {
        if (score != null && attachedScore === score) {
            sync.submit(scope, style)
        }
    }
}

@Composable
private fun AlphaTabScoreArea(
    session: AlphaTabSession,
    rendered: Boolean,
    loading: Boolean,
    showChrome: Boolean,
    playbackActive: Boolean,
    alphaTabView: AlphaTabView,
    chromeVisible: MutableState<Boolean>,
    chromeHeight: MutableIntState,
    slots: List<ReaderToolbarSlot>,
    annotating: Boolean,
    snackbarHostState: SnackbarHostState,
    density: Density,
    chrome: AlphaTabChromeState,
    spread: Boolean,
    ink: AlphaTabInkState,
    inkVisible: Boolean,
    onClearConfirm: () -> Unit,
    onClearDismiss: () -> Unit,
    onDeleteSelected: () -> Unit,
    onStripConfirm: () -> Unit,
    onStripDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var areaSize by remember { mutableStateOf(IntSize.Zero) }
    Box(
        modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .testTag(AlphaTabReaderTokens.SURFACE),
    ) {
        Box(
            modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.systemBars)
                .onSizeChanged { areaSize = it }
                .testTag(AlphaTabReaderTokens.AREA)
                .scoreAreaGestures(annotating, playbackActive, session, chromeVisible),
        ) {
            AndroidView<View>(
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(if (rendered) AlphaTabReaderTokens.VISIBLE_ALPHA else AlphaTabReaderTokens.HIDDEN_ALPHA)
                    .testTag(AlphaTabReaderTokens.VIEW),
                factory = { alphaTabView },
            )
            if (loading) {
                AlphaTabPositioningCover()
            }
            AlphaTabInkOverlayContent(
                overlay = chrome.overlay,
                frame = ink.frame,
                strokes = ink.strokes,
                pending = ink.pending,
                hidden = ink.hidden,
                tool = ink.tool,
                selection = ink.selection,
                viewSize = areaSize,
                inkVisible = inkVisible,
                stripVisible = chrome.confirms.stripVisible,
                clearVisible = chrome.confirms.clearVisible,
                spread = spread,
                onClearConfirm = onClearConfirm,
                onClearDismiss = onClearDismiss,
                onDelete = onDeleteSelected,
                onStripConfirm = onStripConfirm,
                onStripDismiss = onStripDismiss,
            )
        }
        if (showChrome) {
            AlphaTabChrome(slots, annotating, chromeVisible.value, chromeHeight)
        }
        SnackbarHostWithClose(
            snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = with(density) { chromeHeight.intValue.toDp() }),
        )
    }
}

@Composable
private fun Modifier.scoreAreaGestures(
    annotating: Boolean,
    playbackActive: Boolean,
    session: AlphaTabSession,
    chromeVisible: MutableState<Boolean>,
): Modifier {
    if (annotating) return this
    val viewConfiguration = LocalViewConfiguration.current
    return onSwipeToTurnPage(
        viewConfiguration = viewConfiguration,
        playing = playbackActive,
        onNextPage = { session.nextPage() },
        onPreviousPage = { session.previousPage() },
    ).toggleChromeOnLongPress(
        chromeVisible,
        viewConfiguration,
        onLongPressBegan = { session.beginChromePress() },
        onLongPressEnded = { session.endChromePress() },
    )
}

@Composable
private fun BoxScope.AlphaTabChrome(
    slots: List<ReaderToolbarSlot>,
    annotating: Boolean,
    visible: Boolean,
    chromeHeight: MutableIntState,
) {
    val toolbarId = if (annotating) AlphaTabReaderTokens.INK_TOOLBAR_ID else AlphaTabReaderTokens.NAV_TOOLBAR_ID
    ReaderToolbarHost(
        visible = visible,
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .testTag(AlphaTabReaderTokens.CHROME)
            .onSizeChanged { chromeHeight.intValue = it.height },
        content = {
            ReaderToolbar(slots, id = toolbarId)
        },
    )
}

@Composable
private fun AlphaTabPositioningCover() {
    val background = MaterialTheme.colorScheme.surface.toArgb()
    val spinner = MaterialTheme.colorScheme.primary.toArgb()
    AndroidView(
        modifier = Modifier
            .fillMaxSize()
            .testTag(AlphaTabReaderTokens.LOADING),
        factory = { context -> OwnThreadSpinnerView(context, background, spinner) },
    )
}

@Composable
private fun AlphaTabReaderDialogs(
    session: AlphaTabSession,
    viewModel: AlphaTabReaderViewModel,
    state: AlphaTabReaderUiState.Ready,
    style: AlphaTabStyleSettings,
    trackNames: List<String?>,
    documentType: DocumentType,
    goToPageVisible: Boolean,
    styleVisible: Boolean,
    loopVisible: Boolean,
    onGoToPageDismiss: () -> Unit,
    onStyleDismiss: () -> Unit,
    onLoopDismiss: () -> Unit,
) {
    if (goToPageVisible) {
        GoToPageDialog(
            currentPage = AlphaTabLayout.firstVisiblePageOf(state.committedPage, state.columns),
            pageCount = state.pageCount,
            onPageSelected = { target ->
                onGoToPageDismiss()
                session.goToPage(AlphaTabLayout.firstPageOfSpread(target, state.columns))
            },
            onDismiss = onGoToPageDismiss,
        )
    }
    if (styleVisible) {
        AlphaTabStyleSheet(
            style = style,
            trackNames = trackNames,
            documentType = documentType,
            onStyleChange = viewModel::updateStyle,
            onDismiss = onStyleDismiss,
        )
    }
    if (loopVisible) {
        AlphaTabLoopDialog(
            measureCount = state.measureCount,
            onLoop = { start, end ->
                onLoopDismiss()
                session.setLoop(start, end)
            },
            onDismiss = onLoopDismiss,
        )
    }
}

@Composable
private fun alphaTabToolbarLabels() = AlphaTabToolbarLabels(
    firstPage = stringResource(R.string.reader_page_first_cd),
    previousPage = stringResource(R.string.reader_page_previous_cd),
    pageIndicator = stringResource(R.string.reader_page_indicator_cd),
    nextPage = stringResource(R.string.reader_page_next_cd),
    lastPage = stringResource(R.string.reader_page_last_cd),
    play = stringResource(R.string.alphatab_play_cd),
    pause = stringResource(R.string.alphatab_pause_cd),
    playbackSpeed = stringResource(R.string.alphatab_speed_cd),
    loop = stringResource(R.string.alphatab_loop_cd),
    countIn = stringResource(R.string.alphatab_count_in_cd),
    metronome = stringResource(R.string.alphatab_metronome_cd),
    styleSettings = stringResource(R.string.alphatab_style_cd),
    annotate = stringResource(R.string.reader_annotate_cd),
    toggleAnnotations = stringResource(R.string.reader_toggle_annotations_cd),
    gestures = stringResource(R.string.reader_gestures_cd),
    voice = stringResource(R.string.reader_voice_cd),
    voiceOn = stringResource(R.string.reader_voice_state_on),
    voiceOff = stringResource(R.string.reader_voice_state_off),
    voiceUnavailable = stringResource(R.string.reader_voice_state_unavailable),
    stripAnnotations = stringResource(R.string.reader_strip_annotations_cd),
    hideToolbar = stringResource(R.string.reader_hide_toolbar_cd),
)

@Composable
private fun alphaTabToolbarSlots(
    session: AlphaTabSession,
    viewModel: AlphaTabReaderViewModel,
    state: AlphaTabReaderUiState.Ready,
    speed: Double,
    annotationsVisible: Boolean,
    metronomeActive: Boolean,
    countInActive: Boolean,
    speedMenuVisible: Boolean,
    onSpeedMenuVisibleChange: (Boolean) -> Unit,
    onGoToPage: () -> Unit,
    onStyleSettings: () -> Unit,
    onToggleLoop: () -> Unit,
    onToggleAnnotations: () -> Unit,
    onStripAnnotations: () -> Unit,
    onHideToolbar: () -> Unit,
    faceTracked: Boolean,
    gesturesEnabled: Boolean,
    gesturesConfigured: Boolean,
    onToggleGestures: () -> Unit,
    voice: VoiceToolbarWiring,
): List<ReaderToolbarSlot> = AlphaTabToolbarSlots.build(
    labels = alphaTabToolbarLabels(),
    activeChipColors = ChipActiveColors(selectedTabPillColors()),
    annotationsVisible = annotationsVisible,
    actions = AlphaTabToolbarActions(
        onFirstPage = { session.firstPage() },
        onPreviousPage = { session.previousPage() },
        onNextPage = { session.nextPage() },
        onLastPage = { session.lastPage() },
        onPlayPause = { session.playPause() },
        onToggleLoop = onToggleLoop,
        onToggleCountIn = {
            val next = !viewModel.countInActive.value
            viewModel.setCountIn(next)
            session.setCountIn(next)
        },
        onToggleMetronome = {
            val next = !viewModel.metronomeActive.value
            viewModel.setMetronome(next)
            session.setMetronome(next)
        },
        onStyleSettings = onStyleSettings,
        onAnnotate = viewModel::onAnnotateToggle,
        onToggleAnnotations = onToggleAnnotations,
        onStripAnnotations = onStripAnnotations,
        onHideToolbar = onHideToolbar,
    ),
    faceTracked = faceTracked,
    gesturesEnabled = gesturesEnabled,
    gesturesConfigured = gesturesConfigured,
    onToggleGestures = onToggleGestures,
    voice = voice,
    viewport = AlphaTabToolbarViewport(
        committedPage = state.committedPage,
        columns = state.columns,
        pageCount = state.pageCount,
        isPlaying = state.isPlaying,
        isPlayerReady = state.isPlayerReady,
        isLoopActive = state.isLoopActive,
        isCountInActive = countInActive,
        isMetronomeActive = metronomeActive,
        playbackSpeed = speed,
    ),
    onGoToPage = onGoToPage,
    speedMenu = {
        AlphaTabSpeedChip(
            speed = speed,
            expanded = speedMenuVisible,
            onExpandedChange = onSpeedMenuVisibleChange,
            onSelected = {
                onSpeedMenuVisibleChange(false)
                viewModel.setPlaybackSpeed(it)
                session.setPlaybackSpeed(it)
            },
        )
    },
)

private fun failureBody(reason: ScoreReadFailure): Int = when (reason) {
    ScoreReadFailure.PERMISSION_DENIED -> R.string.alphatab_permission_denied
    ScoreReadFailure.UNSUPPORTED_FORMAT -> R.string.alphatab_cannot_open_body
    ScoreReadFailure.NOT_FOUND, ScoreReadFailure.UNKNOWN -> R.string.alphatab_not_found
}

private fun readerFailureReason(reason: ScoreReadFailure): ReaderFailureReason = when (reason) {
    ScoreReadFailure.NOT_FOUND -> ReaderFailureReason.NOT_FOUND
    ScoreReadFailure.PERMISSION_DENIED -> ReaderFailureReason.PERMISSION_DENIED
    ScoreReadFailure.UNSUPPORTED_FORMAT, ScoreReadFailure.UNKNOWN -> ReaderFailureReason.UNSUPPORTED
}

@Composable
private fun rememberCursorColors(): AlphaTabCursorColors {
    val colorScheme = MaterialTheme.colorScheme
    return remember(colorScheme) {
        AlphaTabCursorColors(
            barCursorFill = colorScheme.primary.copy(alpha = AlphaTabReaderTokens.CURSOR_WASH_ALPHA).toArgb(),
            beatCursorFill = colorScheme.primary.toArgb(),
        )
    }
}

private object AlphaTabReaderTokens {
    const val SURFACE = "alphatabSurface"
    const val AREA = "alphatabArea"
    const val VIEW = "alphatabView"
    const val LOADING = "alphatabLoading"
    const val CHROME = "alphatabChrome"
    const val HIDDEN_ALPHA = 0f
    const val VISIBLE_ALPHA = 1f
    const val CURSOR_WASH_ALPHA = 0.12f
    const val NAV_TOOLBAR_ID = "alphatab.nav"
    const val INK_TOOLBAR_ID = "alphatab.ink"
}
