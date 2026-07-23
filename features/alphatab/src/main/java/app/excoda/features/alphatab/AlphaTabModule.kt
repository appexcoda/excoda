package app.excoda.features.alphatab

import alphaTab.AlphaTabView
import alphaTab.LayoutMode
import alphaTab.NotationElement
import alphaTab.TabRhythmMode
import alphaTab.collections.DoubleList
import alphaTab.core.ecmaScript.Uint8Array
import alphaTab.importer.ScoreLoader
import alphaTab.model.Score
import alphaTab.synth.PlaybackRange
import alphaTab.synth.PlayerState
import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.core.net.toUri
import androidx.documentfile.provider.DocumentFile
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.excoda.core.annotations.AnnotationToolbar
import app.excoda.core.annotations.ToolType
import app.excoda.core.fab.FabMenuHost
import app.excoda.core.facegestures.FaceGestureController
import app.excoda.core.facegestures.FaceGestureHost
import app.excoda.core.facegestures.FaceGestureType
import app.excoda.core.facegestures.GestureConsentDialog
import app.excoda.core.facegestures.WithFaceGestures
import app.excoda.core.launcher.api.FileModule
import app.excoda.core.launcher.api.FileModuleDescriptor
import app.excoda.core.launcher.api.FileModuleRegistry
import app.excoda.core.logging.LxLog
import app.excoda.core.reader.AutoEnableGesturesEffect
import app.excoda.core.reader.GoToPageDialog
import app.excoda.core.reader.ReaderToolbarContainer
import app.excoda.core.reader.StripAllAnnotationsDialog
import app.excoda.core.reader.pageTurnGestureHandler
import app.excoda.core.settings.GlobalSettingsRepository
import app.excoda.core.settings.SettingsRegistry
import app.excoda.features.registra.RegistraApiFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.contracts.ExperimentalContracts
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds

data class TrackInfo(val index: Int, val name: String)

object AlphaTabModule : FileModule {
    override val descriptor = object : FileModuleDescriptor {
        override val supportedExtensions = setOf("gp3", "gp4", "gp5", "gpx", "gp", "musicxml", "xml", "mscz")
        override val displayName = "AlphaTab"
        override val supportsFaceGestures = true
    }

    lateinit var globalSettingsRepository: GlobalSettingsRepository
    lateinit var registraApiFactory: RegistraApiFactory

    var onSettingsOpened: (() -> Unit)? = null

    fun initialize(globalSettings: GlobalSettingsRepository, apiFactory: RegistraApiFactory) {
        globalSettingsRepository = globalSettings
        registraApiFactory = apiFactory
    }

    init {
        FileModuleRegistry.register(this)
        SettingsRegistry.register(AlphaTabSettingsContributor)
        AlphaTabMigrations.register()
    }

    @OptIn(FlowPreview::class, ExperimentalContracts::class, ExperimentalUnsignedTypes::class)
    @SuppressLint("ClickableViewAccessibility")
    @Composable
    override fun Content(
        fileUri: String,
        faceGestureHost: FaceGestureHost,
        faceGestureController: FaceGestureController,
        fabMenuHost: FabMenuHost,
        onShowSnackbar: (String, Boolean) -> Unit,
        onSwitchFile: (Uri) -> Unit,
        onRegisterSaveCallback: (suspend () -> Boolean) -> Unit,
        onShowSettings: () -> Unit,
    ) {
        val context = LocalContext.current
        val configuration = LocalConfiguration.current
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        val settingsViewModel: AlphaTabSettingsViewModel = hiltViewModel()
        val annotationViewModel: AlphaTabAnnotationViewModel = hiltViewModel()
        val scope = rememberCoroutineScope()

        var prevAnnotationFileUri by remember { mutableStateOf(fileUri) }
        if (prevAnnotationFileUri != fileUri) {
            prevAnnotationFileUri = fileUri
            annotationViewModel.resetTransientAnnotationStates()
        }

        val fileSettings by settingsViewModel.observeFileSettings(fileUri)
            .collectAsStateWithLifecycle(AlphaTabSettings.DEFAULT, lifecycle)

        val autoEnableGestures by globalSettingsRepository.autoEnableGestures
            .collectAsStateWithLifecycle(initialValue = false, lifecycle = lifecycle)
        val gestureConsentGiven by globalSettingsRepository.gestureConsentGiven
            .collectAsStateWithLifecycle(initialValue = false, lifecycle = lifecycle)
        val forwardGestureName by globalSettingsRepository.forwardGestureName
            .collectAsStateWithLifecycle(initialValue = "MouthStretchRight", lifecycle = lifecycle)
        val backwardGestureName by globalSettingsRepository.backwardGestureName
            .collectAsStateWithLifecycle(initialValue = "MouthStretchLeft", lifecycle = lifecycle)
        val forwardGesture = remember(forwardGestureName) { FaceGestureType.valueOf(forwardGestureName) }
        val backwardGesture = remember(backwardGestureName) { FaceGestureType.valueOf(backwardGestureName) }

        val holder = remember(context) { AlphaTabNativeHolder(context) }

        val annotationOverlayRef = remember { mutableStateOf<AlphaTabAnnotationOverlayView?>(null) }
        val pagingWrapperRef = remember { mutableStateOf<PagingScrollViewWrapper?>(null) }
        var showStripConfirm by remember { mutableStateOf(false) }

        LaunchedEffect(fileUri) {
            annotationViewModel.setDocumentUri(fileUri.toUri())
        }

        val annotationStrokes by remember(annotationViewModel) { annotationViewModel.getStrokesFlow() }
            .collectAsStateWithLifecycle(initialValue = emptyList(), lifecycle = lifecycle)
        DisposableEffect(holder) {
            onSettingsOpened = { holder.stopPlayback() }
            onDispose {
                LxLog.i("AlphaTabModule", "Disposing AlphaTab session")
                onSettingsOpened = null
                annotationOverlayRef.value?.let { overlay ->
                    (holder.alphaTabView as? ViewGroup)?.removeView(overlay)
                }
                holder.destroy()
                settingsViewModel.clearSession()
            }
        }

        val msczLoader = remember(holder, registraApiFactory, context) {
            MsczLoader(holder, registraApiFactory, context)
        }
        var isLoading by remember(fileUri) { mutableStateOf(fileUri.isNotEmpty()) }
        var isPlaying by remember { mutableStateOf(false) }
        var playbackSpeed by remember { mutableDoubleStateOf(1.0) }
        var isLoopActive by remember { mutableStateOf(false) }
        var showLoopDialog by remember { mutableStateOf(false) }
        var showGoToPageDialog by remember { mutableStateOf(false) }
        var measureCount by remember { mutableIntStateOf(0) }
        var currentPage by remember { mutableIntStateOf(0) }
        var totalPages by remember { mutableIntStateOf(0) }
        var isControlsVisible by remember { mutableStateOf(true) }
        var showGestureConsent by remember { mutableStateOf(false) }

        if (showLoopDialog) {
            LoopSettingsDialog(
                measureCount = measureCount,
                onDismiss = { showLoopDialog = false },
            ) { start, end ->
                holder.setLoop(start, end)
                isLoopActive = true
                showLoopDialog = false
            }
        }

        if (showGoToPageDialog) {
            val landscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
            val spreadCount = if (landscape) (totalPages + 1) / 2 else totalPages
            GoToPageDialog(
                pageCount = spreadCount,
                onPageSelected = { spreadIndex ->
                    if (landscape) {
                        holder.goToPage(spreadIndex * 2)
                    } else {
                        holder.goToPage(spreadIndex)
                    }
                    showGoToPageDialog = false
                },
            ) { showGoToPageDialog = false }
        }

        var lastNoStavesErrorTime by remember { mutableLongStateOf(0L) }

        LaunchedEffect(holder, fileUri, fileSettings.selectedTrackIndex) {
            holder.onTracksAvailable = { tracks ->
                settingsViewModel.setAvailableTracks(tracks)
                holder.getMeasureCount { count ->
                    measureCount = count
                }
            }
            holder.onPageChanged = { current, total ->
                LxLog.i("AlphaTab", "Page navigation: $current / $total")
                currentPage = current
                totalPages = total
            }
            holder.onError = {
                onShowSnackbar("Unsupported file format", false)
                isLoading = false
            }
            holder.onNoStavesError = {
                val now = System.currentTimeMillis()
                val currentTrackSettings = settingsViewModel.observeTrackSettings(fileUri, fileSettings.selectedTrackIndex).value
                
                if (now - lastNoStavesErrorTime > 2000 && currentTrackSettings.staveProfile != "default") {
                    lastNoStavesErrorTime = now
                    LxLog.e("AlphaTab", "No staves error - switching to Auto")
                    onShowSnackbar("Notation not available, switching to Auto", false)
                    settingsViewModel.saveTrackSettings(
                        fileUri,
                        fileSettings.selectedTrackIndex,
                        currentTrackSettings.copy(staveProfile = "default")
                    )
                } else if (currentTrackSettings.staveProfile == "default") {
                    LxLog.w("AlphaTab", "No staves error received but already in Auto mode, ignoring")
                }
            }
            holder.onLoadingChanged = {
                LxLog.i("AlphaTab", "onLoadingChanged: isLoading=$it")
                isLoading = it
            }
            holder.onPlayerStateChanged = {
                LxLog.i("AlphaTab", "Player state changed: $it")
                isPlaying = it
            }
        }


        LaunchedEffect(fileUri) {
            try {
                LxLog.i("AlphaTab", "=== FILE OPEN START: $fileUri ===")
                settingsViewModel.clearSession()
                val uri = fileUri.toUri()
                
                holder.setCurrentFileUri(fileUri)
                
                val extension = withContext(Dispatchers.IO) {
                    DocumentFile.fromSingleUri(context, uri)
                        ?.name
                        ?.substringAfterLast('.', missingDelimiterValue = "")
                        ?.takeIf { it.isNotBlank() }
                        ?.lowercase(Locale.ROOT)
                }
                
                settingsViewModel.setFileExtension(extension ?: "")
                
                if (extension == "mscz") {
                    val registraHost = globalSettingsRepository.registraHost.first()
                    val registraApiKey = globalSettingsRepository.registraApiKey.first()
                    
                    if (registraHost.isEmpty() || registraApiKey.isEmpty()) {
                        onShowSnackbar("Registra settings not configured", false)
                        onSwitchFile(Uri.EMPTY)
                        return@LaunchedEffect
                    }
                    
                    msczLoader.loadMsczFile(uri, registraHost, registraApiKey) { errorMessage ->
                        onShowSnackbar(errorMessage, false)
                        onSwitchFile(Uri.EMPTY)
                    }
                } else {
                    holder.loadFile(uri)
                }
            } catch (error: Exception) {
                LxLog.e("AlphaTab", "Failed to load $fileUri", error)
                isLoading = false
            }
        }

        AutoEnableGesturesEffect(
            faceGestureController = faceGestureController,
            autoEnableGestures = autoEnableGestures,
            gestureConsentGiven = gestureConsentGiven,
            fileUri = fileUri,
            isDocumentReady = !isLoading,
            tag = "AlphaTab"
        )

        LaunchedEffect(holder) {
            holder.onPostRenderFinished = {
                val overlay = annotationOverlayRef.value
                if (overlay != null) {
                            val displayScale = holder.alphaTabView.settings.display.scale.coerceAtLeast(0.01).toFloat()
                    val effectiveDensity = holder.alphaTabView.highDpiFactor.toFloat()
                    val lookup = holder.api.boundsLookup
                    LxLog.d("AlphaTab", "onPostRenderFinished -> push geometry: density=$effectiveDensity " +
                        "(highDpi=${holder.alphaTabView.highDpiFactor}, displayScale=$displayScale), lookup=${lookup != null}")
                    overlay.setGeometry(lookup, effectiveDensity, displayScale)
                }
            }
        }

        LaunchedEffect(annotationStrokes) {
            annotationOverlayRef.value?.setStrokes(annotationStrokes)
        }

        LaunchedEffect(fileUri, annotationViewModel.isAnnotationMode) {
            val mode = annotationViewModel.isAnnotationMode
            annotationOverlayRef.value?.isAnnotationMode = mode
            pagingWrapperRef.value?.isAnnotationMode = mode
            if (mode) {
                faceGestureController.disable()
            }
        }
        LaunchedEffect(annotationViewModel.isSelectMode) {
            annotationOverlayRef.value?.isSelectMode = annotationViewModel.isSelectMode
        }
        LaunchedEffect(annotationViewModel.showAnnotations) {
            annotationOverlayRef.value?.showAnnotations = annotationViewModel.showAnnotations
        }
        LaunchedEffect(annotationViewModel.strokeColor, annotationViewModel.strokeWidth, annotationViewModel.strokeAlpha) {
            annotationOverlayRef.value?.apply {
                strokeColorArgb = annotationViewModel.strokeColor
                strokeWidthScaledPx = annotationViewModel.strokeWidth
                strokeAlpha = annotationViewModel.strokeAlpha
                invalidate()
            }
        }
        LaunchedEffect(annotationViewModel.selectedStrokeId) {
            annotationOverlayRef.value?.selectedStrokeId = annotationViewModel.selectedStrokeId
        }

        if (showStripConfirm) {
            StripAllAnnotationsDialog(
                message = "Remove all annotations from this score?",
                confirmLabel = "Strip all",
                onConfirm = { annotationViewModel.clearAllAnnotations() },
                onDismiss = { showStripConfirm = false }
            )
        }

        if (showGestureConsent) {
            GestureConsentDialog(
                onAccept = {
                    scope.launch {
                        globalSettingsRepository.setGestureConsentGiven(given = true)
                        faceGestureController.enable()
                        showGestureConsent = false
                    }
                },
                onDecline = { showGestureConsent = false }
            )
        }

        LaunchedEffect(fileUri, fileSettings.selectedTrackIndex) {
            LxLog.d("AlphaTab", "===== Settings flow triggered: trackIndex=${fileSettings.selectedTrackIndex}, settings=$fileSettings =====")

            settingsViewModel.setCurrentTrack(fileSettings.selectedTrackIndex)

            settingsViewModel.observeTrackSettings(fileUri, fileSettings.selectedTrackIndex)
                .debounce(300.milliseconds)
                .distinctUntilChanged()
                .collectLatest { trackSettings ->
                    LxLog.i("AlphaTab", "===== Track settings received (after debounce): $trackSettings, calling applySettings =====")
                    holder.applySettings(trackSettings, fileSettings.selectedTrackIndex, fileUri)
                }
        }

        WithFaceGestures(
            faceGestureHost = faceGestureHost,
            faceGestureController = faceGestureController,
            onShowSnackbar = onShowSnackbar,
            onGesture = pageTurnGestureHandler(
                forwardGesture = forwardGesture,
                backwardGesture = backwardGesture,
                onNextPage = { if (!isPlaying) holder.nextPage() },
                onPreviousPage = { if (!isPlaying) holder.previousPage() }
            )
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                AndroidView<View>(
                    modifier = Modifier.fillMaxSize(),
                    factory = {
                        val wrapper = PagingScrollViewWrapper(
                            context = context,
                            onLongPress = {
                                isControlsVisible = !isControlsVisible
                            },
                            onSwipe = {
                                when (it) {
                                    PagingScrollViewWrapper.SwipeDirection.LEFT -> holder.nextPage()
                                    PagingScrollViewWrapper.SwipeDirection.RIGHT -> holder.previousPage()
                                }
                            }
                        )

                        holder.alphaTabView.apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        }
                        wrapper.addView(holder.alphaTabView)

                        val overlay = AlphaTabAnnotationOverlayView(context).apply {
                            host = annotationViewModel
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            isAnnotationMode = annotationViewModel.isAnnotationMode
                            isSelectMode = annotationViewModel.isSelectMode
                            showAnnotations = annotationViewModel.showAnnotations
                            strokeColorArgb = annotationViewModel.strokeColor
                            strokeWidthScaledPx = annotationViewModel.strokeWidth
                            strokeAlpha = annotationViewModel.strokeAlpha
                            selectedStrokeId = annotationViewModel.selectedStrokeId
                            setStrokes(annotationStrokes)
                        }
                        holder.alphaTabView.addView(overlay)
                        LxLog.i("AlphaTab", "Annotation overlay attached to AlphaTabView")
                        annotationOverlayRef.value = overlay
                        pagingWrapperRef.value = wrapper
                        wrapper
                    },
                    update = { _ ->
                        pagingWrapperRef.value?.isPlaybackActive = isPlaying
                        val overlay = annotationOverlayRef.value
                        if (overlay != null) {
                    val displayScale = holder.alphaTabView.settings.display.scale.coerceAtLeast(0.01).toFloat()
                            val effectiveDensity = holder.alphaTabView.highDpiFactor.toFloat()
                            val lookup = holder.api.boundsLookup
                            overlay.setGeometry(lookup, effectiveDensity, displayScale)
                        }
                    }
                )

                ReaderToolbarContainer(
                    visible = isControlsVisible,
                    modifier = Modifier.align(Alignment.BottomCenter)
                ) {
                    val isGesturesEnabled by faceGestureController.isEnabled.collectAsState()
                    if (annotationViewModel.isAnnotationMode) {
                        AnnotationToolbar(
                            viewModel = annotationViewModel,
                            onClear = {
                                annotationOverlayRef.value?.deleteVisibleAnnotations()
                            },
                            clearConfirmText = "Remove all annotations visible on the current view?",
                            clearConfirmButtonLabel = "Clear",
                            sizes = if (annotationViewModel.currentTool == ToolType.HIGHLIGHTER) {
                                listOf(12f, 18f, 26f, 36f, 48f)
                            } else {
                                listOf(2f, 4f, 6f, 10f, 16f)
                            },
                            formatSizeLabel = { "${it.toInt()}" },
                            sizeBarHeightScale = 1f
                        )
                    } else {
                        val toolbarLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
                        val displayCurrent = if (toolbarLandscape) (currentPage - 1) / 2 + 1 else currentPage
                        val displayTotal = if (toolbarLandscape) (totalPages + 1) / 2 else totalPages
                        AlphaTabMainToolbar(
                                currentPage = displayCurrent,
                                totalPages = displayTotal,
                                isPlaying = isPlaying,
                                playbackSpeed = playbackSpeed,
                                onPlaybackSpeedChange = { speed ->
                                    playbackSpeed = speed
                                    holder.setPlaybackSpeed(speed)
                                },
                                isLoopActive = isLoopActive,
                                onPreviousPage = { holder.previousPage() },
                                onNextPage = { holder.nextPage() },
                                onGoToPage = { showGoToPageDialog = true },
                                onPlayPause = { holder.playPause() },
                                onToggleLoop = {
                                    if (isLoopActive) {
                                        holder.clearLoop()
                                        isLoopActive = false
                                    } else {
                                        holder.getMeasureCount { count ->
                                            measureCount = count
                                            showLoopDialog = true
                                        }
                                    }
                                },
                                onShowSettings = onShowSettings,
                                isGesturesEnabled = isGesturesEnabled,
                                onToggleGestures = {
                                    if (!gestureConsentGiven) {
                                        showGestureConsent = true
                                    } else {
                                        faceGestureController.toggle()
                                    }
                                },
                                onAnnotate = { annotationViewModel.toggleAnnotationMode() },
                                showAnnotations = annotationViewModel.showAnnotations,
                                onToggleAnnotationVisibility = { annotationViewModel.toggleAnnotationVisibility() },
                                onStripAllAnnotations = { showStripConfirm = true },
                                onHide = { isControlsVisible = false }
                            )
                        }
                    }

                if (isLoading) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.surface),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }

                val selectionPos = annotationViewModel.selectionPos
                if (selectionPos != null) {
                    val density = LocalDensity.current
                    val scrollX = annotationOverlayRef.value?.getScoreScrollX() ?: 0
                    val scrollY = annotationOverlayRef.value?.getScoreScrollY() ?: 0

                    Surface(
                        modifier = Modifier
                            .offset {
                                IntOffset(
                                    x = (selectionPos.x - scrollX).roundToInt() - density.run { 24.dp.roundToPx() },
                                    y = (selectionPos.y - scrollY).roundToInt() - density.run { 60.dp.roundToPx() }
                                )
                            }
                            .size(48.dp),
                        shape = CircleShape,
                        color = Color.Red,
                        contentColor = Color.White,
                        tonalElevation = 8.dp
                    ) {
                        IconButton(onClick = { annotationViewModel.deleteSelectedStroke() }) {
                            Icon(
                                imageVector = Icons.Rounded.Delete,
                                contentDescription = "Delete annotation",
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    override fun settingsContributors() = listOf(AlphaTabSettingsContributor)
}

@Composable
private fun LoopSettingsDialog(
    measureCount: Int,
    onDismiss: () -> Unit,
    onSet: (start: Int, end: Int) -> Unit,
) {
    var startMeasure by remember { mutableStateOf("") }
    var endMeasure by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }

    Dialog(onDismissRequest = onDismiss) {
        Card {
            Column(
                modifier = Modifier.padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("Set loop range", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(16.dp))
                OutlinedTextField(
                    value = startMeasure,
                    onValueChange = { startMeasure = it },
                    label = { Text("Start measure") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.focusRequester(focusRequester)
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = endMeasure,
                    onValueChange = { endMeasure = it },
                    label = { Text("End measure") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel")
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val start = startMeasure.toIntOrNull()
                            val end = endMeasure.toIntOrNull()

                            if (start == null || start == 0) {
                                // Do nothing
                            } else if (end != null && end == 0) {
                            // Do nothing
                        } else {
                            val finalEnd = end ?: start
                            if (start > measureCount || finalEnd < start) {
                                onDismiss()
                            } else {
                                onSet(start, finalEnd)
                            }
                        }
                    }) {
                        Text("Set")
                    }
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        delay(100.milliseconds)
        focusRequester.requestFocus()
    }
}

@OptIn(ExperimentalContracts::class, ExperimentalUnsignedTypes::class)
internal class AlphaTabNativeHolder(private val context: Context) {
    val alphaTabView = AlphaTabView(context, null)
    val api get() = alphaTabView.api

    init {
        alphaTabView.settings.core.enableLazyLoading = true
        alphaTabView.syncCoreSettings()
        alphaTabView.barCursorFillColor = android.graphics.Color.argb(64, 197, 224, 243)
        alphaTabView.beatCursorFillColor = android.graphics.Color.argb(255, 80, 114, 138)
        alphaTabView.selectionFillColor = android.graphics.Color.argb(64, 197, 224, 243)
    }

    internal var currentFileUri: String? = null
    internal var lastAppliedSettings: Pair<AlphaTabTrackSettings, Int>? = null
    private var isLoaded = false
    private var settingsApplied = false
    private var isPostRenderFinished = false
    private var parsedScore: Score? = null
    private var originalStaffVisibility: List<Pair<Boolean, Boolean>> = emptyList()

    private var pendingSettings: Triple<AlphaTabTrackSettings, Int, String>? = null

    var onTracksAvailable: ((List<TrackInfo>) -> Unit)? = null
    var onPageChanged: ((Int, Int) -> Unit)? = null
    var onError: ((String) -> Unit)? = null
    var onNoStavesError: (() -> Unit)? = null
    internal var onLoadingChanged: ((Boolean) -> Unit)? = null
    var onPlayerStateChanged: ((Boolean) -> Unit)? = null
    var onPostRenderFinished: (() -> Unit)? = null

    private val hideOverlayRunnable = Runnable {
        LxLog.i("AlphaTab", "Silence period over, hiding overlay")
        onLoadingChanged?.invoke(false)
    }

    private fun checkReadyToHide(debounce: Boolean = true) {
        if (isPostRenderFinished && settingsApplied) {
            alphaTabView.removeCallbacks(hideOverlayRunnable)
            if (debounce) {
                alphaTabView.postDelayed(hideOverlayRunnable, 250)
            } else {
                hideOverlayRunnable.run()
            }
        }
    }

    init {
        alphaTabView.addOnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
            val height = bottom - top
            val oldHeight = oldBottom - oldTop
            if (height > 0 && height != oldHeight) {
                if (lastAppliedSettings != null) {
                    val (settings, trackIndex) = lastAppliedSettings!!
                    LxLog.d("AlphaTab", "Layout changed: height=$height, oldHeight=$oldHeight. Re-applying settings.")
                    applySettings(settings, trackIndex, currentFileUri ?: "", force = true)
                } else if (pendingSettings != null) {
                    val (settings, trackIndex, fileUri) = pendingSettings!!
                    LxLog.d("AlphaTab", "Layout changed: height=$height, oldHeight=$oldHeight. Applying pending settings.")
                    pendingSettings = null
                    applySettings(settings, trackIndex, fileUri)
                }
            }
        }

        api.renderFinished.on {
            val pageCount = alphaTabView.pageCount
            LxLog.i("AlphaTab", "renderFinished: currentPage=${alphaTabView.currentPage}, pageCount=$pageCount")
            val currentPg = alphaTabView.currentPage
            if (pageCount in 1..currentPg) {
                alphaTabView.goToPage(0)
            }
            onPageChanged?.invoke(alphaTabView.currentPage + 1, alphaTabView.pageCount)
        }
        api.postRenderFinished.on {
            LxLog.i("AlphaTab", "postRenderFinished: settingsApplied=$settingsApplied")
            isPostRenderFinished = true
            checkReadyToHide()
            onPostRenderFinished?.invoke()
        }
        api.renderer.partialRenderFinished.on {
            checkReadyToHide()
        }
        api.error.on { error ->
            val message = error.message ?: "Unknown error"
            if (message.contains("staves")) {
                onNoStavesError?.invoke()
            } else {
                onError?.invoke(message)
                onLoadingChanged?.invoke(false)
            }
        }
        api.playerStateChanged.on { state ->
            LxLog.i("AlphaTab", "playerStateChanged: state=${state.state}, stopped=${state.stopped}, isLooping=${api.isLooping}, playbackRange=${api.playbackRange?.startTick}-${api.playbackRange?.endTick}, tickPosition=${api.tickPosition}")
            if (isLoopRestarting && state.state != PlayerState.Playing) {
                LxLog.d("AlphaTab", "Suppressing Paused state during loop restart")
                return@on
            }
            isLoopRestarting = false
            onPlayerStateChanged?.invoke(state.state == PlayerState.Playing)
        }
        api.playerFinished.on {
            LxLog.i("AlphaTab", "playerFinished: isLooping=${api.isLooping}, playbackRange=${api.playbackRange?.startTick}-${api.playbackRange?.endTick}, tickPosition=${api.tickPosition}")
            if (loopStartTick >= 0) {
                LxLog.d("AlphaTab", "Loop restart: seeking to $loopStartTick and resuming")
                isLoopRestarting = true
                api.tickPosition = loopStartTick
                api.play()
            }
        }
        
        api.pageChanged.on { page ->
             onPageChanged?.invoke(page.toInt() + 1, alphaTabView.pageCount)
        }

        api.scoreLoaded.on { score ->
            val tracks = score.tracks.mapIndexed { i, t ->
                TrackInfo(i, t.name.ifEmpty { "Track ${i + 1}" })
            }
            onTracksAvailable?.invoke(tracks)

            pendingSettings?.let { (settings, trackIndex, fileUri) ->
                LxLog.d("AlphaTab", "Retrying applySettings after scoreLoaded")
                pendingSettings = null
                applySettings(settings, trackIndex, fileUri, force = true)
            }
        }
    }

    fun setCurrentFileUri(fileUri: String) {
        if (currentFileUri != fileUri) {
            LxLog.i("AlphaTab", "setCurrentFileUri: $fileUri (was: $currentFileUri), resetting state")
            currentFileUri = fileUri
            lastAppliedSettings = null
            isLoaded = false
            settingsApplied = false
            isPostRenderFinished = false
            parsedScore = null
            originalStaffVisibility = emptyList()
            pendingSettings = null
        }
    }

    suspend fun loadFile(uri: Uri) {
        val bytes = withContext(Dispatchers.IO) {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        }
        if (bytes == null) {
            LxLog.w("AlphaTab", "No data for $uri")
            onLoadingChanged?.invoke(false)
            return
        }
        handleLoadedScore(bytes)
    }

    suspend fun handleLoadedScore(bytes: ByteArray) {
        LxLog.d("AlphaTab", "handleLoadedScore: bytes=${bytes.size}, pendingSettings=${pendingSettings != null}")
        isLoaded = true
        val currentSettings = api.settings
        parsedScore = withContext(Dispatchers.Default) {
            try {
                ScoreLoader.loadScoreFromBytes(
                    Uint8Array(bytes.asUByteArray()),
                    currentSettings
                ).also { score ->
                    LxLog.d("AlphaTab", "Score parsed: ${score.tracks.length.toInt()} tracks")
                    originalStaffVisibility = snapshotStaffVisibility(score)
                }
            } catch (e: Exception) {
                LxLog.e("AlphaTab", "Failed to parse score", e)
                onError?.invoke(e.message ?: "Failed to parse score")
                onLoadingChanged?.invoke(false)
                null
            }
        } ?: return

        withContext(Dispatchers.Main) {
            pendingSettings?.let { (settings, tIndex, fileUri) ->
                LxLog.i("AlphaTab", "handleLoadedScore: applying pending settings")
                pendingSettings = null
                applySettings(settings, tIndex, fileUri)
            }
        }
    }

    fun applySettings(settings: AlphaTabTrackSettings, trackIndex: Int, fileUri: String, force: Boolean = false) {
        val score = parsedScore
        LxLog.i("AlphaTab", "applySettings: trackIndex=$trackIndex, force=$force, isLoaded=$isLoaded, viewHeight=${alphaTabView.height}, scoreLoaded=${score != null}, staveProfile=${settings.staveProfile}")
        
        if (fileUri != currentFileUri) {
             LxLog.w("AlphaTab", "fileUri mismatch: $fileUri != $currentFileUri")
             return
        }
        if (!isLoaded) {
            LxLog.d("AlphaTab", "Not loaded yet, saving pending settings")
            pendingSettings = Triple(settings, trackIndex, fileUri)
            return
        }
        
        if (score == null) {
            LxLog.d("AlphaTab", "Score is null in applySettings, will retry when score is loaded")
            pendingSettings = Triple(settings, trackIndex, fileUri)
            return
        }

        if (alphaTabView.measuredHeight == 0) {
            LxLog.d("AlphaTab", "Paginated layout requested but view height is 0, saving pending settings")
            pendingSettings = Triple(settings, trackIndex, fileUri)
            return
        }

        if (!force && lastAppliedSettings == settings to trackIndex) {
            LxLog.d("AlphaTab", "Settings unchanged, skipping")
            return
        }

        onLoadingChanged?.invoke(true)
        settingsApplied = false
        isPostRenderFinished = false
        val nativeSettings = alphaTabView.settings
        
        nativeSettings.display.layoutMode = LayoutMode.Paginated
        nativeSettings.display.columns = if (isLandscape()) 2.0 else 1.0
        
        val viewHeightPx = alphaTabView.measuredHeight.toDouble()
        if (viewHeightPx > 0) {
            val density = alphaTabView.context.resources.displayMetrics.density.toDouble()
            nativeSettings.display.pageHeight = viewHeightPx / density / settings.scale
        }
        
        nativeSettings.display.scale = settings.scale.toDouble()
        nativeSettings.display.stretchForce = settings.stretch.toDouble()
        nativeSettings.display.barsPerRow = if (settings.isAutomaticBarsPerRow) -1.0 else settings.barsPerRow.toDouble()
        nativeSettings.display.firstSystemPaddingTop = settings.firstSystemPaddingTop.toDouble()
        nativeSettings.display.systemPaddingTop = settings.systemPaddingTop.toDouble()
        nativeSettings.display.systemPaddingBottom = settings.systemPaddingBottom.toDouble()
        nativeSettings.display.padding = DoubleList().apply {
            for (p in settings.padding) { push(p.toDouble()) }
        }

        nativeSettings.display.resources.secondaryGlyphColor = alphaTab.model.Color(0.0, 0.0, 0.0, 150.0)


        val map = nativeSettings.notation.elements
        map.set(NotationElement.GuitarTuning, settings.showTuning)
        map.set(NotationElement.EffectTempo, settings.showTempo)
        map.set(NotationElement.ChordDiagrams, settings.showChordDiagrams)
        map.set(NotationElement.EffectChordNames, settings.showChordNames)
        map.set(NotationElement.EffectLetRing, settings.showBeatBarre)
        map.set(NotationElement.EffectBeatBarre, settings.showBeatBarre)
        map.set(NotationElement.EffectDynamics, settings.showDynamics)
        map.set(NotationElement.EffectText, settings.showText)
        map.set(NotationElement.EffectPickStroke, settings.showPickStroke)
        map.set(NotationElement.EffectLyrics, settings.showLyrics)
        map.set(NotationElement.TrackNames, settings.showTrackNames)

        nativeSettings.notation.rhythmMode = when {
            settings.staveProfile.lowercase() == "tabmixed" && settings.tabRhythmMode.lowercase() == "automatic" -> TabRhythmMode.ShowWithBars
            settings.tabRhythmMode.lowercase() == "hidden" -> TabRhythmMode.Hidden
            settings.tabRhythmMode.lowercase() == "showwithbeams" -> TabRhythmMode.ShowWithBeams
            settings.tabRhythmMode.lowercase() == "showwithbars" -> TabRhythmMode.ShowWithBars
            else -> TabRhythmMode.Automatic
        }

        api.settings = nativeSettings
        api.updateSettings()

        alphaTabView.isUserScrollingEnabled = false

        when (settings.staveProfile.lowercase()) {
            "scoretab" -> applyStaffVisibility(score, showStandardNotation = true, showTablature = true)
            "score" -> applyStaffVisibility(score, showStandardNotation = true, showTablature = false)
            "tab", "tabmixed" -> applyStaffVisibility(score, showStandardNotation = false, showTablature = true)
            else -> restoreOriginalStaffVisibility(score)
        }

        val tracks = score.tracks
        val trackIndexes = DoubleList()
        if (trackIndex == -1) {
            for (i in 0 until tracks.length.toInt()) {
                trackIndexes.push(i.toDouble())
            }
        } else if (trackIndex in 0 until tracks.length.toInt()) {
            trackIndexes.push(trackIndex.toDouble())
        } else if (tracks.length > 0.0) {
            trackIndexes.push(0.0)
        }
        LxLog.i("AlphaTab", "applySettings: calling api.renderScore with ${trackIndexes.length} tracks")
        api.renderScore(score, trackIndexes)

        lastAppliedSettings = settings to trackIndex
        settingsApplied = true
        LxLog.i("AlphaTab", "applySettings: done, settingsApplied=true, staveProfile=${settings.staveProfile}")
    }

    private fun snapshotStaffVisibility(score: Score): List<Pair<Boolean, Boolean>> {
        val snapshot = ArrayList<Pair<Boolean, Boolean>>()
        val tracks = score.tracks
        val trackCount = tracks.length.toInt()
        for (t in 0 until trackCount) {
            val staves = tracks[t].staves
            val staffCount = staves.length.toInt()
            for (s in 0 until staffCount) {
                val staff = staves[s]
                snapshot.add(staff.showStandardNotation to staff.showTablature)
            }
        }
        return snapshot
    }

    private fun applyStaffVisibility(score: Score, showStandardNotation: Boolean, showTablature: Boolean) {
        val tracks = score.tracks
        val trackCount = tracks.length.toInt()
        for (t in 0 until trackCount) {
            val staves = tracks[t].staves
            val staffCount = staves.length.toInt()
            for (s in 0 until staffCount) {
                val staff = staves[s]
                staff.showStandardNotation = showStandardNotation
                staff.showTablature = showTablature
            }
        }
    }

    private fun restoreOriginalStaffVisibility(score: Score) {
        val tracks = score.tracks
        val trackCount = tracks.length.toInt()
        var index = 0
        for (t in 0 until trackCount) {
            val staves = tracks[t].staves
            val staffCount = staves.length.toInt()
            for (s in 0 until staffCount) {
                val staff = staves[s]
                if (index < originalStaffVisibility.size) {
                    val (standard, tab) = originalStaffVisibility[index]
                    staff.showStandardNotation = standard
                    staff.showTablature = tab
                } else {
                    staff.showStandardNotation = true
                    staff.showTablature = staff.tuning.length > 0.0 && !staff.isPercussion
                }
                index++
            }
        }
    }

    fun nextPage() {
        val step = if (isLandscape()) 2 else 1
        val target = alphaTabView.currentPage + step
        if (target < alphaTabView.pageCount) {
            alphaTabView.goToPage(target)
        }
    }
    fun previousPage() {
        val step = if (isLandscape()) 2 else 1
        val target = alphaTabView.currentPage - step
        if (target >= 0) {
            alphaTabView.goToPage(target)
        }
    }
    fun goToPage(page: Int) = alphaTabView.goToPage(page)
    fun playPause() = api.playPause()

    fun isLandscape(): Boolean =
        alphaTabView.context.resources.configuration.orientation ==
            Configuration.ORIENTATION_LANDSCAPE
    fun setPlaybackSpeed(speed: Double) {
        api.playbackSpeed = speed
    }

    private var loopStartTick = -1.0
    private var isLoopRestarting = false

    fun setLoop(startMeasure: Int, endMeasure: Int) {
        val score = api.score ?: return
        val tickCache = api.tickCache ?: return
        val masterBars = score.masterBars
        if (masterBars.length == 0.0) return

        val s = (startMeasure - 1).coerceIn(0, masterBars.length.toInt() - 1)
        val e = (endMeasure - 1).coerceIn(s, masterBars.length.toInt() - 1)

        val startBar = masterBars[s]
        val endBar = masterBars[e]

        val startTick = tickCache.getMasterBar(startBar).start
        val barInfo = tickCache.getMasterBar(endBar)
        val endTick = barInfo.end - 1.0

        loopStartTick = startTick

        api.isLooping = false
        api.playbackRange = PlaybackRange().apply {
            this.startTick = startTick
            this.endTick = endTick
        }
        api.tickPosition = startTick

        alphaTabView.settings.player.enableUserInteraction = false

        LxLog.i("AlphaTab", "setLoop: startMeasure=$startMeasure, endMeasure=$endMeasure, " +
            "startTick=$startTick, endTick=$endTick")
    }
    fun clearLoop() {
        LxLog.i("AlphaTab", "clearLoop")
        api.pause()
        api.playbackRange = null
        loopStartTick = -1.0
        alphaTabView.settings.player.enableUserInteraction = true
    }
    fun getMeasureCount(callback: (Int) -> Unit) {
        callback(api.score?.masterBars?.length?.toInt() ?: 0)
    }
    fun stopPlayback() {
        api.pause()
    }

    fun destroy() {
        api.destroy()
        isLoaded = false
    }
}
