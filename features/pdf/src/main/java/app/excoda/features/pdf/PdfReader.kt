package app.excoda.features.pdf

import android.content.res.Configuration
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import app.excoda.core.annotations.AnnotationToolbar
import app.excoda.core.facegestures.FaceGestureController
import app.excoda.core.facegestures.FaceGestureHost
import app.excoda.core.facegestures.FaceGestureType
import app.excoda.core.facegestures.WithFaceGestures
import app.excoda.core.reader.GoToPageDialog
import app.excoda.core.reader.ReaderToolbarContainer
import app.excoda.core.reader.StripAllAnnotationsDialog
import app.excoda.core.reader.pageTurnGestureHandler
import app.excoda.core.settings.GlobalSettingsViewModel
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import kotlinx.coroutines.launch

@Composable
fun PdfReader(
    viewModel: PdfReaderViewModel,
    faceGestureHost: FaceGestureHost,
    faceGestureController: FaceGestureController,
    gestureConsentGiven: Boolean,
    onSetGestureConsent: (Boolean) -> Unit,
    onPageChange: (Int) -> Unit,
    onShowSnackbar: (String, Boolean) -> Unit = { _, _ -> },
) {
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val globalSettings: GlobalSettingsViewModel = hiltViewModel()
    val forwardGestureName by globalSettings.repository.forwardGestureName.collectAsState(initial = "MouthStretchRight")
    val backwardGestureName by globalSettings.repository.backwardGestureName.collectAsState(initial = "MouthStretchLeft")
    val forwardGesture = remember(forwardGestureName) { FaceGestureType.valueOf(forwardGestureName) }
    val backwardGesture = remember(backwardGestureName) { FaceGestureType.valueOf(backwardGestureName) }

    val spreadCount = if (isLandscape) (viewModel.pageCount + 1) / 2 else viewModel.pageCount

    val pagerState = rememberPagerState(
        initialPage = 0,
        pageCount = { spreadCount }
    )

    val scope = rememberCoroutineScope()
    var showZoomDialog by remember { mutableStateOf(false) }
    var showGoToPageDialog by remember { mutableStateOf(false) }
    var showClearAllConfirm by remember { mutableStateOf(false) }
    var showGestureConsent by remember { mutableStateOf(false) }
    var isControlsVisible by remember { mutableStateOf(true) }

    LaunchedEffect(isLandscape) {
        viewModel.updateOrientation(configuration.orientation)
        if (viewModel.isInitialised) {
            val targetSpread = if (isLandscape) viewModel.currentPage / 2 else viewModel.currentPage
            if (targetSpread < spreadCount) {
                pagerState.scrollToPage(targetSpread)
            }
        }
    }

    LaunchedEffect(viewModel.isInitialised) {
        if (viewModel.isInitialised) {
            viewModel.updateOrientation(configuration.orientation)
            val targetSpread = if (isLandscape) viewModel.currentPage / 2 else viewModel.currentPage
            if (targetSpread < spreadCount) {
                pagerState.scrollToPage(targetSpread)
            }
        }
    }

    LaunchedEffect(pagerState.currentPage, viewModel.isInitialised) {
        if (viewModel.isInitialised) {
            val physicalPage = if (isLandscape) pagerState.currentPage * 2 else pagerState.currentPage
            viewModel.updateCurrentPage(physicalPage)
            onPageChange(physicalPage)
        }
    }

    val visiblePages by remember(pagerState.currentPage, isLandscape, viewModel.pageCount, spreadCount) {
        derivedStateOf {
            val current = pagerState.currentPage
            val pages = mutableSetOf<Int>()
            if (isLandscape) {
                val p1 = current * 2
                val p2 = current * 2 + 1
                pages.add(p1)
                if (p2 < viewModel.pageCount) pages.add(p2)
                if (current > 0) {
                    pages.add((current - 1) * 2)
                    if (((current - 1) * 2 + 1) < viewModel.pageCount) pages.add((current - 1) * 2 + 1)
                }
                if (current < spreadCount - 1) {
                    pages.add((current + 1) * 2)
                    if (((current + 1) * 2 + 1) < viewModel.pageCount) pages.add((current + 1) * 2 + 1)
                }
            } else {
                pages.add(current)
                if (current > 0) pages.add(current - 1)
                if (current < viewModel.pageCount - 1) pages.add(current + 1)
            }
            pages
        }
    }

    LaunchedEffect(visiblePages, viewModel.isInitialised) {
        if (viewModel.isInitialised) {
            val targetSpread = if (isLandscape) viewModel.currentPage / 2 else viewModel.currentPage
            if (pagerState.currentPage == targetSpread) {
                viewModel.requestPages(visiblePages.toList())
                viewModel.updateVisiblePages(visiblePages)
            }
        }
    }

    LaunchedEffect(viewModel.isAnnotationMode) {
        if (viewModel.isAnnotationMode) {
            faceGestureController.disable()
        }
    }

    WithFaceGestures(
        faceGestureHost = faceGestureHost,
        faceGestureController = faceGestureController,
        onShowSnackbar = onShowSnackbar,
        onGesture = pageTurnGestureHandler(
            forwardGesture = forwardGesture,
            backwardGesture = backwardGesture,
            onNextPage = {
                if (pagerState.currentPage < (spreadCount - 1)) {
                    scope.launch { pagerState.scrollToPage(pagerState.currentPage + 1) }
                }
            },
            onPreviousPage = {
                if (pagerState.currentPage > 0) {
                    scope.launch { pagerState.scrollToPage(pagerState.currentPage - 1) }
                }
            }
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(configuration.orientation) {
                    detectTapGestures(
                        onLongPress = {
                            isControlsVisible = !isControlsVisible
                        },
                        onDoubleTap = { viewModel.resetZoom() }
                    )
                }
        ) {
            if (!viewModel.isInitialised) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(48.dp),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            } else {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val screenWidth = maxWidth
                val screenHeight = maxHeight

                key(configuration.orientation) {
                    VerticalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize(),
                        beyondViewportPageCount = 1,
                        userScrollEnabled = viewModel.isNamedMode && !viewModel.isAnnotationMode
                    ) { spreadIndex ->
                        PdfSpread(
                            viewModel = viewModel,
                            pageIndex1 = if (isLandscape) spreadIndex * 2 else spreadIndex,
                            pageIndex2 = if (isLandscape && (spreadIndex * 2 + 1) < viewModel.pageCount) spreadIndex * 2 + 1 else null,
                            isLandscape = isLandscape,
                            screenWidth = screenWidth.value,
                            screenHeight = screenHeight.value
                        )
                    }
                }
            }

            ReaderToolbarContainer(
                visible = isControlsVisible,
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                if (viewModel.isAnnotationMode) {
                    AnnotationToolbar(
                        viewModel = viewModel,
                        onClear = { viewModel.clearCurrentPageAnnotations() },
                        clearConfirmText = if (isLandscape) "Are you sure you want to remove all annotations on these pages?" else "Are you sure you want to remove all annotations on this page?",
                        clearConfirmButtonLabel = "Clear all",
                        sizes = if (viewModel.currentTool == app.excoda.core.annotations.ToolType.HIGHLIGHTER) {
                            listOf(0.01f, 0.015f, 0.02f, 0.03f, 0.04f)
                        } else {
                            listOf(0.001f, 0.002f, 0.004f, 0.006f, 0.008f)
                        },
                        formatSizeLabel = { "${(it * 1000).toInt()}" },
                        sizeBarHeightScale = 400f
                    )
                } else {
                    val isGesturesEnabled by faceGestureController.isEnabled.collectAsState()
                    MainToolbar(
                        viewModel = viewModel,
                        spreadCount = spreadCount,
                        pagerState = pagerState,
                        scope = scope,
                        onShowZoomDialog = { showZoomDialog = true },
                        onShowGoToPageDialog = { showGoToPageDialog = true },
                        isGesturesEnabled = isGesturesEnabled,
                        onToggleGestures = {
                            if (!gestureConsentGiven) {
                                showGestureConsent = true
                            } else {
                                faceGestureController.toggle()
                            }
                        },
                        onStripAnnotations = { showClearAllConfirm = true },
                        onHide = { isControlsVisible = false }
                    )
                }
            }
            }
        }
    }

    if (showGestureConsent) {
        app.excoda.core.facegestures.GestureConsentDialog(
            onAccept = {
                onSetGestureConsent(true)
                faceGestureController.enable()
                showGestureConsent = false
            },
            onDecline = { showGestureConsent = false }
        )
    }

    if (showGoToPageDialog) {
        GoToPageDialog(
            pageCount = viewModel.pageCount,
            onPageSelected = { pageIndex ->
                val targetSpread = if (isLandscape) pageIndex / 2 else pageIndex
                if (targetSpread < spreadCount) {
                    scope.launch { pagerState.scrollToPage(targetSpread) }
                }
                showGoToPageDialog = false
            },
            onDismiss = { showGoToPageDialog = false }
        )
    }

    if (showZoomDialog) {
        ZoomOptionsDialog(
            currentMode = viewModel.currentZoomMode,
            onModeSelected = {
                viewModel.setZoomMode(it)
                showZoomDialog = false
            },
            onDismiss = { showZoomDialog = false }
        )
    }

    if (showClearAllConfirm) {
        StripAllAnnotationsDialog(
            message = "Are you sure you want to remove ALL annotations from this entire document? This cannot be undone.",
            confirmLabel = "Strip everything",
            onConfirm = { viewModel.clearAllAnnotations() },
            onDismiss = { showClearAllConfirm = false }
        )
    }
}