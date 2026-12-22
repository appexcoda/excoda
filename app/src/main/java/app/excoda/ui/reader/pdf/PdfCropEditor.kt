package app.excoda.ui.reader.pdf

import android.graphics.Bitmap
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import app.excoda.R
import app.excoda.data.crop.PdfCropRect
import app.excoda.ui.theme.ReaderChromeTokens
import kotlin.math.roundToInt

private class PdfCropEditorFrame(
    val fit: Float,
    val boxW: Float,
    val boxH: Float,
    val boxOrigin: IntOffset,
    val pageWpx: Float,
    val pageHpx: Float,
    val layout: PdfPairLayout,
) {
    val pageRect: Rect = Rect(
        boxOrigin.x.toFloat(),
        boxOrigin.y.toFloat(),
        boxOrigin.x + boxW,
        boxOrigin.y + boxH,
    )
}

private val FLOOR: Dp = ReaderChromeTokens.TOOLBAR_STRIP + PdfCropEditorTokens.TOOLBAR_GAP

@Composable
internal fun BoxScope.PdfCropEditor(
    engine: PdfRendererCore,
    state: PdfCropEditorState,
    rect: PdfCropRect?,
    ink: PdfInkContent,
    onDraft: (PdfCropRect?) -> Unit,
    systemBars: WindowInsets = WindowInsets(),
    modifier: Modifier = Modifier,
) {
    RetainPages(engine, listOf(state.page))
    LightStatusBarIcons()
    val density = LocalDensity.current
    val barLeft = systemBars.getLeft(density, LayoutDirection.Ltr)
    val barTop = systemBars.getTop(density)
    val barRight = systemBars.getRight(density, LayoutDirection.Ltr)
    Box(
        modifier = modifier
            .fillMaxSize()
            .drawBehind {
                drawRect(
                    color = Color.Black,
                    topLeft = Offset(-barLeft.toFloat(), -barTop.toFloat()),
                    size = Size(size.width + barLeft + barRight, barTop.toFloat()),
                )
                drawRect(color = Color.Black, size = size)
            }
            .padding(bottom = FLOOR)
            .testTag(PdfCropEditorTokens.EDITOR),
    ) {
        val bitmap = engine.pageBitmaps[state.page]
        if (bitmap == null) {
            if (engine.isFailed(state.page)) {
                PdfCropEditorRefused(Modifier.align(Alignment.Center))
            } else {
                PdfReaderLoading()
            }
        } else {
            PdfCropEditorPage(engine, state, rect, ink, bitmap, onDraft)
        }
    }
}

@Composable
private fun LightStatusBarIcons() {
    val activity = LocalActivity.current ?: return
    val view = LocalView.current
    DisposableEffect(activity, view) {
        val controller = WindowCompat.getInsetsController(activity.window, view)
        val wasLight = controller.isAppearanceLightStatusBars
        controller.isAppearanceLightStatusBars = false
        onDispose { controller.isAppearanceLightStatusBars = wasLight }
    }
}

@Composable
private fun PdfCropEditorRefused(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            text = stringResource(R.string.reader_crop_page_unavailable),
            color = Color.White,
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}

@Composable
private fun PdfCropEditorPage(
    engine: PdfRendererCore,
    state: PdfCropEditorState,
    rect: PdfCropRect?,
    ink: PdfInkContent,
    bitmap: Bitmap,
    onDraft: (PdfCropRect?) -> Unit,
) {
    val density = LocalDensity.current
    val densityPx = density.density
    val pageWpx = (bitmap.width / PdfBitmapTokens.PX_PER_DP) * densityPx
    val pageHpx = (bitmap.height / PdfBitmapTokens.PX_PER_DP) * densityPx
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val pageScale = engine.scaleOf(state.page)
        val frame = pdfCropEditorFrame(
            container = IntSize(constraints.maxWidth, constraints.maxHeight),
            densityPx = densityPx,
            pageWpx = pageWpx,
            pageHpx = pageHpx,
            page = state.page,
            pageScale = pageScale,
            inkScale = pdfInkScale(bitmap, pageScale),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(pdfCropGestures(state.page, frame.pageRect, rect, onDraft, density)),
            contentAlignment = AbsoluteAlignment.TopLeft,
        ) {
            PdfCropEditorPageBox(bitmap, state, rect, ink, frame, density)
            if (rect != null) {
                PdfCropEditorHandles(rect, frame, density)
            }
        }
    }
}

@Composable
private fun PdfCropEditorPageBox(
    bitmap: Bitmap,
    state: PdfCropEditorState,
    rect: PdfCropRect?,
    ink: PdfInkContent,
    frame: PdfCropEditorFrame,
    density: Density,
) {
    Box(
        modifier = Modifier
            .absoluteOffset { frame.boxOrigin }
            .size(with(density) { frame.boxW.toDp() }, with(density) { frame.boxH.toDp() })
            .clipToBounds()
            .testTag(PdfCropEditorTokens.PAGE),
        contentAlignment = AbsoluteAlignment.TopLeft,
    ) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = null,
            modifier = Modifier
                .wrapContentSize(align = AbsoluteAlignment.TopLeft, unbounded = true)
                .size(
                    with(density) { (frame.pageWpx * frame.fit).toDp() },
                    with(density) { (frame.pageHpx * frame.fit).toDp() },
                ),
            contentScale = ContentScale.FillBounds,
        )
        PdfCropEditorInk(ink, state, frame.layout)
        if (rect != null) {
            PdfCropEditorOverlay(rect, frame, density)
        }
    }
}

private fun pdfCropEditorFrame(
    container: IntSize,
    densityPx: Float,
    pageScale: Float,
    inkScale: Float,
    pageWpx: Float,
    pageHpx: Float,
    page: Int,
): PdfCropEditorFrame {
    val framePx = PdfCropEditorTokens.PAGE_FRAME.value * densityPx
    val fit = pairFitScale(
        viewportWidthDp = (container.width - 2 * framePx).coerceAtLeast(1f) / densityPx,
        viewportHeightDp = (container.height - 2 * framePx).coerceAtLeast(1f) / densityPx,
        leftWidthDp = pageWpx / densityPx,
        leftHeightDp = pageHpx / densityPx,
        hasRight = false,
        rightWidthDp = null,
        rightHeightDp = null,
    )
    val boxW = pageWpx * fit
    val boxH = pageHpx * fit
    val box = IntSize(boxW.roundToInt(), boxH.roundToInt())
    val origin = IntOffset(
        ((container.width - box.width) / 2f).roundToInt(),
        ((container.height - box.height) / 2f).roundToInt(),
    )
    val layout = PdfPairLayout(
        container = box,
        row = box,
        slots = listOf(
            PdfPageSlot(
                page = page,
                left = 0f,
                top = 0f,
                width = boxW,
                height = boxH,
            ),
        ),
        scale = 1f,
        offset = Offset.Zero,
        pdfPointPerPx = pdfPointsPerPixel(pageScale, densityPx) / fit,
        inkScale = inkScale,
    )
    return PdfCropEditorFrame(
        fit = fit,
        boxW = box.width.toFloat(),
        boxH = box.height.toFloat(),
        boxOrigin = origin,
        pageWpx = pageWpx,
        pageHpx = pageHpx,
        layout = layout,
    )
}

@Composable
private fun BoxScope.PdfCropEditorInk(ink: PdfInkContent, state: PdfCropEditorState, layout: PdfPairLayout) {
    PdfInkOverlay(
        strokes = ink.strokes,
        mark = ink.mark,
        pending = ink.pending,
        hidden = ink.hidden,
        laidOutPages = setOf(state.page),
        visible = ink.visible,
        selectedId = ink.selectedId,
        mapper = rememberPdfInkMapper { layout },
        viewport = { InkViewport(zoom = layout.pxPerPdfPoint, scroll = layout.offset, inkScale = layout.inkScale) },
        noteRows = ink.noteRows,
        notePending = ink.notePending,
        noteSelectedId = ink.noteSelectedId,
        textMeasurer = ink.textMeasurer,
        noteHidden = ink.noteHidden,
    )
}

@Composable
private fun BoxScope.PdfCropEditorOverlay(rect: PdfCropRect, frame: PdfCropEditorFrame, density: Density) {
    val rectPx = PdfCropGeometry.cropRectPx(Rect(0f, 0f, frame.boxW, frame.boxH), rect)
    Canvas(
        Modifier
            .matchParentSize()
            .testTag(PdfCropEditorTokens.VEIL),
    ) {
        PdfCropGeometry.veilRects(Rect(0f, 0f, size.width, size.height), rectPx).forEach { veil ->
            drawRect(
                Color.Black.copy(alpha = PdfCropEditorTokens.VEIL_ALPHA),
                topLeft = veil.topLeft,
                size = veil.size,
            )
        }
    }
    val primary = MaterialTheme.colorScheme.primary
    Box(
        Modifier
            .absoluteOffset { IntOffset(rectPx.left.roundToInt(), rectPx.top.roundToInt()) }
            .size(with(density) { rectPx.width.toDp() }, with(density) { rectPx.height.toDp() })
            .border(2.dp, primary, RectangleShape)
            .testTag(PdfCropEditorTokens.BOUNDARY),
    )
}

@Composable
private fun BoxScope.PdfCropEditorHandles(rect: PdfCropRect, frame: PdfCropEditorFrame, density: Density) {
    val primary = MaterialTheme.colorScheme.primary
    val rectPx = PdfCropGeometry.cropRectPx(Rect(0f, 0f, frame.boxW, frame.boxH), rect)
    val handlePx = with(density) { PdfCropEditorTokens.HANDLE_SIZE.toPx() }
    val handles = listOf(
        rectPx.left to rectPx.top,
        (rectPx.left + rectPx.right) / 2f to rectPx.top,
        rectPx.right to rectPx.top,
        rectPx.left to (rectPx.top + rectPx.bottom) / 2f,
        rectPx.right to (rectPx.top + rectPx.bottom) / 2f,
        rectPx.left to rectPx.bottom,
        (rectPx.left + rectPx.right) / 2f to rectPx.bottom,
        rectPx.right to rectPx.bottom,
    )
    Box(Modifier.matchParentSize(), contentAlignment = AbsoluteAlignment.TopLeft) {
        handles.forEachIndexed { index, position ->
            Box(
                Modifier
                    .absoluteOffset {
                        IntOffset(
                            frame.boxOrigin.x + (position.first - handlePx / 2f).roundToInt(),
                            frame.boxOrigin.y + (position.second - handlePx / 2f).roundToInt(),
                        )
                    }
                    .size(PdfCropEditorTokens.HANDLE_SIZE)
                    .background(primary, CircleShape)
                    .testTag(PdfCropEditorTokens.HANDLES[index]),
            )
        }
    }
}

@Composable
private fun pdfCropGestures(
    page: Int,
    pageBounds: Rect,
    rect: PdfCropRect?,
    onDraft: (PdfCropRect?) -> Unit,
    density: Density,
): Modifier {
    val latestRect by rememberUpdatedState(rect)
    val latestOnDraft by rememberUpdatedState(onDraft)
    val latestPageRect by rememberUpdatedState(pageBounds)
    val touchRadius = with(density) { PdfCropEditorTokens.HANDLE_TOUCH_RADIUS.toPx() }
    val handleRadius = with(density) { (PdfCropEditorTokens.HANDLE_SIZE / 2).toPx() }
    val touchSlop = LocalViewConfiguration.current.touchSlop
    return Modifier.pointerInput(page) {
        awaitEachGesture {
            val pageRect = latestPageRect
            val down = awaitFirstDown(requireUnconsumed = false)
            down.consume()
            val start = latestRect
            val startPx = if (start == null) pageRect else PdfCropGeometry.cropRectPx(pageRect, start)
            val grip = if (start == null) {
                CropGrip.NONE
            } else {
                PdfCropGeometry.cropGripAt(down.position, startPx, touchRadius, handleRadius)
            }
            val minWidthPx = PdfCropRect.MIN_SIDE * pageRect.width
            val minHeightPx = PdfCropRect.MIN_SIDE * pageRect.height
            drag(down.id) { change ->
                change.consume()
                if (change.id != down.id) return@drag
                if (grip == CropGrip.NONE && (change.position - down.position).getDistance() < touchSlop) {
                    return@drag
                }
                val nextPx = PdfCropGeometry.dragCrop(
                    startPx,
                    grip,
                    down.position,
                    change.position,
                    pageRect,
                    minWidthPx,
                    minHeightPx,
                )
                if (nextPx != startPx) PdfCropGeometry.normalizedCrop(nextPx, pageRect)?.let { latestOnDraft(it) }
            }
        }
    }
}
