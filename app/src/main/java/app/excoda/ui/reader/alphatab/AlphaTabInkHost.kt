@file:OptIn(kotlin.contracts.ExperimentalContracts::class, ExperimentalUnsignedTypes::class)

package app.excoda.ui.reader.alphatab

import alphaTab.AlphaTabView
import android.view.ViewGroup
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.IntState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.excoda.R
import app.excoda.data.ink.AlphaTabInkStroke
import app.excoda.ui.reader.chrome.InkConfirmDialog
import app.excoda.ui.reader.chrome.InkDeleteButton
import app.excoda.ui.reader.chrome.InkToolState

private object AlphaTabInkTokens {
    val DELETE_BUTTON_RAISE = 32.dp
}

internal class AlphaTabInkConfirms {
    var stripVisible by mutableStateOf(false)
    var clearVisible by mutableStateOf(false)
}

@Composable
internal fun rememberAlphaTabInkOverlay(
    alphaTabView: AlphaTabView,
    host: AlphaTabInkOverlayView.Host,
): MutableState<AlphaTabInkOverlayView?> {
    val reference = remember { mutableStateOf<AlphaTabInkOverlayView?>(null) }
    DisposableEffect(alphaTabView) {
        val overlay = AlphaTabInkOverlayView(alphaTabView.context).apply {
            this.host = host
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
        }
        alphaTabView.addView(overlay)
        reference.value = overlay
        onDispose {
            reference.value?.let { alphaTabView.removeView(it) }
            reference.value = null
        }
    }
    return reference
}

@Composable
internal fun BoxScope.AlphaTabInkOverlayContent(
    overlay: MutableState<AlphaTabInkOverlayView?>,
    frame: AlphaTabInkFrame?,
    strokes: List<AlphaTabInkStroke>,
    pending: List<AlphaTabInkStroke>,
    hidden: Set<String>,
    tool: InkToolState,
    selection: Offset?,
    viewSize: IntSize,
    inkVisible: Boolean,
    stripVisible: Boolean,
    clearVisible: Boolean,
    spread: Boolean,
    onDelete: () -> Unit,
    onStripConfirm: () -> Unit,
    onStripDismiss: () -> Unit,
    onClearConfirm: () -> Unit,
    onClearDismiss: () -> Unit,
) {
    val raisePx = with(LocalDensity.current) { AlphaTabInkTokens.DELETE_BUTTON_RAISE.toPx() }
    val placementTick = rememberDeletePlacementTick(overlay)
    LaunchedEffect(frame) {
        val current = frame ?: return@LaunchedEffect
        overlay.value?.setGeometry(current.boundsLookup, current.highDpiFactor, current.displayScale)
        placementTick.intValue += 1
    }
    LaunchedEffect(strokes, pending, hidden) {
        overlay.value?.setStrokes(visibleStrokes(strokes, pending, live = null, hidden = hidden))
    }
    LaunchedEffect(inkVisible) {
        overlay.value?.inkVisible = inkVisible
    }
    LaunchedEffect(tool) {
        overlay.value?.apply {
            strokeColorArgb = tool.colorArgb
            strokeWidthUnits = tool.width
            strokeAlpha = tool.alpha
            isAnnotationMode = tool.annotating
            isSelectMode = tool.selecting
            showAnnotations = tool.visible
            selectedStrokeId = tool.selectedId
        }
    }
    if (selection != null && tool.selectedId != null) {
        InkDeleteButton(
            position = { deletePosition(overlay, selection, raisePx, placementTick) },
            container = viewSize,
            onDelete = onDelete,
        )
    }
    if (stripVisible) {
        InkConfirmDialog(
            title = stringResource(R.string.reader_ink_strip_title),
            body = stringResource(R.string.reader_ink_strip_body),
            onConfirm = onStripConfirm,
            onDismiss = onStripDismiss,
        )
    }
    if (clearVisible) {
        val clearTitle = stringResource(
            if (spread) R.string.reader_ink_clear_title_spread else R.string.reader_ink_clear_title_page,
        )
        val clearBody = stringResource(
            if (spread) R.string.reader_ink_clear_body_spread else R.string.reader_ink_clear_body_page,
        )
        InkConfirmDialog(
            title = clearTitle,
            body = clearBody,
            onConfirm = onClearConfirm,
            onDismiss = onClearDismiss,
        )
    }
}

@Composable
private fun rememberDeletePlacementTick(overlay: MutableState<AlphaTabInkOverlayView?>): MutableIntState {
    val placementTick = remember { mutableIntStateOf(0) }
    DisposableEffect(overlay.value) {
        overlay.value?.onScrollChanged = { placementTick.intValue += 1 }
        onDispose {
            overlay.value?.onScrollChanged = null
        }
    }
    return placementTick
}

internal fun deletePosition(
    overlay: MutableState<AlphaTabInkOverlayView?>,
    selection: Offset,
    raisePx: Float,
    placementTick: IntState,
): Offset {
    placementTick.intValue
    val view = overlay.value
    val live = view?.selectedStrokeAnchor()
    val (scrollX, scrollY) = view?.scrollOffsets() ?: (0 to 0)
    val anchorX = live?.first ?: selection.x
    val anchorY = live?.second ?: selection.y
    return Offset(anchorX - scrollX, anchorY - scrollY - raisePx)
}

@Composable
internal fun rememberAlphaTabInkHost(viewModel: AlphaTabReaderViewModel): AlphaTabInkOverlayView.Host =
    remember(viewModel) {
        object : AlphaTabInkOverlayView.Host {
            override fun commitStroke(
                anchorStaffIndex: Int,
                anchorStaffId: String,
                pointBars: List<Int>,
                pointBeats: List<Int>,
                points: List<Float>,
                widthUnits: Float,
                colorArgb: Int,
                alpha: Float,
            ) {
                viewModel.onInkStrokeCommitted(
                    anchorStaffIndex = anchorStaffIndex,
                    anchorStaffId = anchorStaffId,
                    pointBars = pointBars,
                    pointBeats = pointBeats,
                    points = points,
                    widthUnits = widthUnits,
                    colorArgb = colorArgb,
                    alpha = alpha,
                )
            }

            override fun onSelectionChanged(id: String?, anchorX: Float, anchorY: Float) {
                viewModel.onInkSelectionChanged(id, anchorX, anchorY)
            }

            override fun deleteStrokes(ids: List<String>) {
                viewModel.onInkClearVisible(ids)
            }
        }
    }
