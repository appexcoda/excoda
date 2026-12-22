package app.excoda.ui.reader.pdf

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.excoda.data.crop.PdfCropRect
import kotlin.math.max
import kotlin.math.roundToInt

private const val TAPZOOM = 2f

internal class PdfSpreadState {
    var scale by mutableFloatStateOf(1f)
        private set
    var offset by mutableStateOf(Offset.Zero)
        private set
    var baseScale by mutableFloatStateOf(1f)
    var initialised by mutableStateOf(false)
    var steered by mutableStateOf(false)
        private set

    fun applyZoom(manualScale: Float?) {
        scale = manualScale ?: baseScale
        offset = Offset.Zero
        steered = false
    }

    fun steer(scale: Float, offset: Offset) {
        this.scale = scale
        this.offset = offset
        steered = true
    }

    fun panBy(pan: Offset) {
        offset += pan
        steered = true
    }
}

internal class PdfSpreadStates {
    private val states = mutableMapOf<Int, PdfSpreadState>()

    fun stateFor(index: Int): PdfSpreadState = states.getOrPut(index) { PdfSpreadState() }
}

internal fun pairFitScale(
    viewportWidthDp: Float,
    viewportHeightDp: Float,
    leftWidthDp: Float,
    leftHeightDp: Float,
    hasRight: Boolean,
    rightWidthDp: Float?,
    rightHeightDp: Float?,
): Float {
    val rightWidth = rightWidthDp ?: leftWidthDp
    val rightHeight = rightHeightDp ?: leftHeightDp
    val contentWidthDp = leftWidthDp + if (hasRight) rightWidth else 0f
    val contentHeightDp = maxOf(leftHeightDp, rightHeight)
    return minOf(viewportWidthDp / contentWidthDp, viewportHeightDp / contentHeightDp)
}

@Composable
private fun PdfPairFitEffect(
    view: PdfPageView,
    left: Bitmap?,
    right: Bitmap?,
    widthDp: Float,
    heightDp: Float,
    manualScale: Float?,
    state: PdfSpreadState,
    crops: Map<Int, PdfCropRect>,
) {
    val latestLeft by rememberUpdatedState(left)
    val latestRight by rememberUpdatedState(right)
    val latestManualScale by rememberUpdatedState(manualScale)
    val leftCrop = crops[view.left]
    val rightCrop = view.right?.let { crops[it] }
    LaunchedEffect(
        latestLeft?.width,
        latestLeft?.height,
        latestRight?.width,
        latestRight?.height,
        view.right,
        leftCrop,
        rightCrop,
        widthDp,
        heightDp,
    ) {
        val current = latestLeft ?: return@LaunchedEffect
        state.baseScale = pairFitScale(
            viewportWidthDp = widthDp,
            viewportHeightDp = heightDp,
            leftWidthDp = current.width / 2f * (leftCrop?.width ?: 1f),
            leftHeightDp = current.height / 2f * (leftCrop?.height ?: 1f),
            hasRight = view.right != null,
            rightWidthDp = latestRight?.width?.div(2f)?.times(rightCrop?.width ?: 1f),
            rightHeightDp = latestRight?.height?.div(2f)?.times(rightCrop?.height ?: 1f),
        )
        if (!state.steered) state.applyZoom(latestManualScale)
        state.initialised = true
    }
}

internal object PdfBitmapTokens {
    const val PX_PER_DP = 2f
}

internal fun pdfPointsPerPixel(scale: Float, density: Float): Float = PdfBitmapTokens.PX_PER_DP / (scale * density)

internal fun pdfInkScale(bitmap: Bitmap, pageScale: Float): Float =
    PdfInkTokens.pageScale(bitmap.width / pageScale, bitmap.height / pageScale)

@Composable
internal fun RetainPages(engine: PdfRendererCore, pages: List<Int>) {
    DisposableEffect(engine, pages) {
        engine.retainPages(pages)
        onDispose { engine.releasePages(pages) }
    }
    LaunchedEffect(engine, pages) {
        snapshotFlow { pages.filter { engine.pageBitmaps[it] == null } }.collect { missing ->
            if (missing.isNotEmpty()) engine.requestPages(missing)
        }
    }
}

internal fun PdfRendererCore.pairLayout(
    view: PdfPageView,
    container: IntSize,
    density: Float,
    scale: Float,
    offset: Offset,
    crops: Map<Int, PdfCropRect>,
): PdfPairLayout? {
    val left = pageBitmaps[view.left] ?: return null
    val right = view.right?.let { pageBitmaps[it] }
    val hasRight = view.right != null
    val leftRect = crops[view.left]
    val leftScale = scaleOf(view.left)
    val leftSize = slotSize(left, leftRect, density)
    val rightSize = right?.let { slotSize(it, crops[view.right], density) } ?: leftSize
    val rowWidth = leftSize.first + if (hasRight) rightSize.first else 0f
    val rowHeight = max(leftSize.second, rightSize.second)
    val slots = buildList {
        val leftCrop = cropOffset(left, leftRect, density)
        add(
            PdfPageSlot(
                page = view.left,
                left = 0f,
                top = (rowHeight - leftSize.second) / 2f,
                width = leftSize.first,
                height = leftSize.second,
                cropLeftPx = leftCrop.first,
                cropTopPx = leftCrop.second,
                pdfPointPerPx = pdfPointsPerPixel(leftScale, density),
            ),
        )
        val rightPage = view.right
        if (rightPage != null) {
            val rightBitmap = right
            val rightCrop = rightBitmap?.let { cropOffset(it, crops[rightPage], density) } ?: (0f to 0f)
            add(
                PdfPageSlot(
                    page = rightPage,
                    left = leftSize.first,
                    top = (rowHeight - rightSize.second) / 2f,
                    width = rightSize.first,
                    height = rightSize.second,
                    cropLeftPx = rightCrop.first,
                    cropTopPx = rightCrop.second,
                    pdfPointPerPx = pdfPointsPerPixel(scaleOf(rightPage), density),
                ),
            )
        }
    }
    return PdfPairLayout(
        container = container,
        row = IntSize(rowWidth.roundToInt(), rowHeight.roundToInt()),
        slots = slots,
        scale = scale,
        offset = offset,
        pdfPointPerPx = pdfPointsPerPixel(leftScale, density),
        inkScale = pdfInkScale(left, leftScale),
    )
}

private fun slotSize(bitmap: Bitmap, rect: PdfCropRect?, density: Float): Pair<Float, Float> = Pair(
    bitmap.width / PdfBitmapTokens.PX_PER_DP * density * (rect?.width ?: 1f),
    bitmap.height / PdfBitmapTokens.PX_PER_DP * density * (rect?.height ?: 1f),
)

private fun cropOffset(bitmap: Bitmap, rect: PdfCropRect?, density: Float): Pair<Float, Float> = Pair(
    bitmap.width / PdfBitmapTokens.PX_PER_DP * density * (rect?.left ?: 0f),
    bitmap.height / PdfBitmapTokens.PX_PER_DP * density * (rect?.top ?: 0f),
)

@Composable
internal fun PdfPairPager(
    engine: PdfRendererCore,
    pagerState: PagerState,
    turn: PdfPageTurn,
    landscape: Boolean,
    pageCount: Int,
    manualScale: Float?,
    annotating: Boolean,
    showing: Boolean,
    zoomBounds: ClosedFloatingPointRange<Float>,
    states: PdfSpreadStates,
    onManualZoom: (Float) -> Unit,
    onResetZoom: () -> Unit,
    modifier: Modifier = Modifier,
    crops: Map<Int, PdfCropRect>,
    cropEditing: Boolean,
    inkOverlay: @Composable BoxScope.(Int, PdfPageView, PdfSpreadState, IntSize) -> Unit = { _, _, _, _ -> },
) {
    VerticalPager(
        state = pagerState,
        modifier = modifier.fillMaxSize(),
        beyondViewportPageCount = 2,
        userScrollEnabled = manualScale == null && !annotating && !cropEditing,
    ) { viewIndex ->
        val view = pdfPageView(turn, landscape, viewIndex, pageCount)
        val state = states.stateFor(viewIndex)
        PdfEnginePair(
            engine = engine,
            view = view,
            manualScale = manualScale,
            zoomBounds = zoomBounds,
            pannable = manualScale != null,
            annotating = annotating,
            cropEditing = cropEditing,
            showing = showing,
            state = state,
            onManualZoom = onManualZoom,
            onResetZoom = onResetZoom,
            crops = crops,
            inkOverlay = { pairView, pairState, containerPx ->
                inkOverlay(viewIndex, pairView, pairState, containerPx)
            },
        )
    }
}

@Composable
private fun PdfEnginePair(
    engine: PdfRendererCore,
    view: PdfPageView,
    manualScale: Float?,
    zoomBounds: ClosedFloatingPointRange<Float>,
    pannable: Boolean,
    annotating: Boolean,
    cropEditing: Boolean,
    showing: Boolean,
    state: PdfSpreadState,
    onManualZoom: (Float) -> Unit,
    onResetZoom: () -> Unit,
    modifier: Modifier = Modifier,
    crops: Map<Int, PdfCropRect>,
    inkOverlay: @Composable BoxScope.(PdfPageView, PdfSpreadState, IntSize) -> Unit = { _, _, _ -> },
) {
    RetainPages(engine, view.pages)
    val left = engine.pageBitmaps[view.left]
    val right = view.right?.let { engine.pageBitmaps[it] }
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val widthDp = maxWidth.value
        val heightDp = maxHeight.value
        val containerPx = IntSize(constraints.maxWidth, constraints.maxHeight)
        val density = LocalDensity.current.density
        val navigation = rememberPdfInkNavigation(
            state = { state },
            layout = { engine.pairLayout(view, containerPx, density, state.scale, state.offset, crops) },
            zoomBounds = zoomBounds,
            onZoom = {},
        )
        val latestDoubleTap by rememberUpdatedState { tap: Offset ->
            handleDoubleTap(showing, manualScale, state, navigation, tap, onManualZoom, onResetZoom)
        }
        PdfPairFitEffect(view, left, right, widthDp, heightDp, manualScale, state, crops)
        LaunchedEffect(manualScale) {
            if (!state.steered || manualScale == null) state.applyZoom(manualScale)
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds()
                .background(if (showing && state.initialised) Color.Black else Color.Transparent)
                .then(
                    if (!annotating && !cropEditing && state.initialised) {
                        Modifier.pdfPairPanZoom(state, pannable, navigation, onManualZoom)
                            .pdfPairDoubleTapZoom { latestDoubleTap(it) }
                    } else {
                        Modifier
                    },
                ),
        ) {
            if (left != null) {
                PdfPairPages(view, left, right, showing, state, crops, Modifier.align(Alignment.Center))
                if (showing && state.initialised) {
                    inkOverlay(view, state, containerPx)
                }
            }
        }
    }
}

@Composable
private fun PdfPairPages(
    view: PdfPageView,
    left: Bitmap,
    right: Bitmap?,
    showing: Boolean,
    state: PdfSpreadState,
    crops: Map<Int, PdfCropRect>,
    modifier: Modifier = Modifier,
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            modifier = modifier
                .wrapContentSize(align = Alignment.Center, unbounded = true)
                .graphicsLayer {
                    alpha = if (!showing || !state.initialised) 0f else 1f
                    scaleX = state.scale
                    scaleY = state.scale
                    translationX = state.offset.x
                    translationY = state.offset.y
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PdfPageImage(
                bitmap = left,
                crop = crops[view.left],
                modifier = Modifier.pageSlotSize(left, crops[view.left]),
            )
            if (view.right != null) {
                val rightBitmap = right
                if (rightBitmap != null) {
                    PdfPageImage(
                        bitmap = rightBitmap,
                        crop = crops[view.right],
                        modifier = Modifier.pageSlotSize(rightBitmap, crops[view.right]),
                    )
                } else {
                    Box(modifier = Modifier.pageSlotSize(left, crops[view.left]))
                }
            }
        }
    }
}

private fun Modifier.pageSlotSize(bitmap: Bitmap, crop: PdfCropRect?): Modifier = if (crop == null) {
    size((bitmap.width / PdfBitmapTokens.PX_PER_DP).dp, (bitmap.height / PdfBitmapTokens.PX_PER_DP).dp)
} else {
    size(
        (bitmap.width / PdfBitmapTokens.PX_PER_DP * crop.width).dp,
        (bitmap.height / PdfBitmapTokens.PX_PER_DP * crop.height).dp,
    )
}

@Composable
private fun PdfPageImage(bitmap: Bitmap, crop: PdfCropRect?, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    if (crop == null) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = null,
            modifier = modifier,
            contentScale = ContentScale.FillBounds,
        )
        return
    }
    Box(
        modifier = modifier.clipToBounds(),
    ) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = null,
            modifier = Modifier
                .wrapContentSize(align = Alignment.TopStart, unbounded = true)
                .offset {
                    IntOffset(
                        -(bitmap.width * crop.left / PdfBitmapTokens.PX_PER_DP * density.density).roundToInt(),
                        -(bitmap.height * crop.top / PdfBitmapTokens.PX_PER_DP * density.density).roundToInt(),
                    )
                }
                .size((bitmap.width / PdfBitmapTokens.PX_PER_DP).dp, (bitmap.height / PdfBitmapTokens.PX_PER_DP).dp),
            contentScale = ContentScale.FillBounds,
        )
    }
}

private fun Modifier.pdfPairPanZoom(
    state: PdfSpreadState,
    pannable: Boolean,
    navigation: PdfInkNavigation,
    onManualZoom: (Float) -> Unit,
): Modifier = pointerInput(pannable, navigation) {
    awaitEachGesture {
        while (true) {
            val initialEvent = awaitPointerEvent(pass = PointerEventPass.Initial)
            val initialChanges = initialEvent.changes

            if (initialChanges.size >= 2) {
                val zoomChange = initialEvent.calculateZoom()
                val panChange = initialEvent.calculatePan()
                if (zoomChange != 1f || panChange != Offset.Zero) {
                    if (navigation.apply(panChange, initialEvent.calculateCentroid(), zoomChange)) {
                        onManualZoom(state.scale)
                    }
                    initialChanges.forEach { it.consume() }
                }
            }

            val mainEvent = awaitPointerEvent(pass = PointerEventPass.Main)
            val mainChanges = mainEvent.changes

            if (pannable && mainChanges.size == 1 && mainChanges.none { it.isConsumed }) {
                val panChange = mainEvent.calculatePan()
                if (panChange != Offset.Zero) {
                    state.panBy(panChange)
                    mainChanges.forEach { it.consume() }
                }
            }

            if (mainChanges.none { it.pressed }) break
        }
    }
}

private fun Modifier.pdfPairDoubleTapZoom(onDoubleTap: (Offset) -> Unit): Modifier = pointerInput(Unit) {
    detectTapGestures(onDoubleTap = { tap -> onDoubleTap(tap) })
}

private fun handleDoubleTap(
    showing: Boolean,
    manualScale: Float?,
    state: PdfSpreadState,
    navigation: PdfInkNavigation,
    tap: Offset,
    onManualZoom: (Float) -> Unit,
    onResetZoom: () -> Unit,
) {
    if (!showing) return
    if (manualScale == null) {
        if (navigation.apply(Offset.Zero, tap, TAPZOOM)) {
            onManualZoom(state.scale)
        }
    } else {
        state.applyZoom(manualScale = null)
        onResetZoom()
    }
}
