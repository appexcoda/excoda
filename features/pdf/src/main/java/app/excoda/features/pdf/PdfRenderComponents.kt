package app.excoda.features.pdf

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun PdfSpread(
    viewModel: PdfReaderViewModel,
    pageIndex1: Int,
    pageIndex2: Int?,
    isLandscape: Boolean,
    screenWidth: Float,
    screenHeight: Float
) {
    
    LaunchedEffect(pageIndex1, pageIndex2) {
        viewModel.requestPage(pageIndex1)
        pageIndex2?.let { viewModel.requestPage(it) }
    }

    val bitmap1 = viewModel.pages[pageIndex1]
    val bitmap2 = pageIndex2?.let { viewModel.pages[it] }
    
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var hasInitialScale by remember { mutableStateOf(false) }

    LaunchedEffect(viewModel.currentZoomMode, viewModel.resetToggle, bitmap1, bitmap2, screenWidth, screenHeight) {
        if (bitmap1 == null) return@LaunchedEffect

        val pw = bitmap1.width.toFloat() / 2f
        val ph = bitmap1.height.toFloat() / 2f
        val contentWidth = if (isLandscape) pw * 2 else pw

        val baseScale = when (viewModel.currentZoomMode) {
            ZoomMode.FitPage -> {
                val scaleW = screenWidth / contentWidth
                val scaleH = screenHeight / ph
                minOf(scaleW, scaleH)
            }
            ZoomMode.FitWidth -> screenWidth / contentWidth
            ZoomMode.ActualSize, ZoomMode.Percent100 -> 1.0f
            ZoomMode.Percent50 -> 0.5f
            ZoomMode.Percent75 -> 0.75f
            ZoomMode.Percent150 -> 1.5f
            ZoomMode.Percent200 -> 2.0f
        }

        scale = viewModel.manualScale ?: baseScale
        offset = Offset.Zero
        hasInitialScale = true
    }

    val isNamedMode = viewModel.isNamedMode

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
            .background(Color.Black)
            .pointerInput(isNamedMode, viewModel.isAnnotationMode) {
                awaitEachGesture {
                    while (true) {
                        val initialEvent = awaitPointerEvent(pass = PointerEventPass.Initial)
                        val initialChanges = initialEvent.changes

                        if (initialChanges.size >= 2) {
                            val zoomChange = initialEvent.calculateZoom()
                            val panChange = initialEvent.calculatePan()
                            if (zoomChange != 1f || panChange != Offset.Zero) {
                                scale = (scale * zoomChange).coerceIn(0.5f, 5f)
                                offset += panChange
                                viewModel.updateManualScale(scale)
                                initialChanges.forEach { it.consume() }
                            }
                        }

                        val mainEvent = awaitPointerEvent(pass = PointerEventPass.Main)
                        val mainChanges = mainEvent.changes

                        if (!viewModel.isAnnotationMode && mainChanges.none { it.isConsumed }) {
                            if (!isNamedMode && mainChanges.size == 1) {
                                val panChange = mainEvent.calculatePan()
                                if (panChange != Offset.Zero) {
                                    offset += panChange
                                    mainChanges.forEach { it.consume() }
                                }
                            } else if (mainChanges.size >= 2) {
                                val zoomChange = mainEvent.calculateZoom()
                                val panChange = mainEvent.calculatePan()
                                if (zoomChange != 1f || panChange != Offset.Zero) {
                                    scale = (scale * zoomChange).coerceIn(0.5f, 5f)
                                    offset += panChange
                                    viewModel.updateManualScale(scale)
                                    mainChanges.forEach { it.consume() }
                                }
                            }
                        }

                        if (mainChanges.none { it.pressed }) break
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .graphicsLayer(
                    scaleX = scale,
                    scaleY = scale,
                    translationX = offset.x,
                    translationY = offset.y,
                    alpha = if (hasInitialScale) 1f else 0f
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PdfPageImage(bitmap1, pageIndex1, viewModel, scale)
            if (pageIndex2 != null) {
                if (bitmap2 != null) {
                    PdfPageImage(bitmap2, pageIndex2, viewModel, scale)
                } else {
                    bitmap1?.let {
                        val pw = (it.width.toFloat() / 2f).dp
                        val ph = (it.height.toFloat() / 2f).dp
                        Box(modifier = Modifier.size(pw, ph).background(Color.White))
                    }
                }
            }
        }
    }
}

@Composable
fun PdfPageImage(
    bitmap: android.graphics.Bitmap?,
    pageIndex: Int,
    viewModel: PdfReaderViewModel,
    currentScale: Float
) {
    if (bitmap == null) return

    val pw = (bitmap.width.toFloat() / 2f).dp
    val ph = (bitmap.height.toFloat() / 2f).dp

    val annotations by remember(pageIndex) { viewModel.getAnnotationsForPage(pageIndex) }
        .collectAsStateWithLifecycle(emptyList())
    
    BoxWithConstraints(
        modifier = Modifier
            .size(pw, ph)
            .clipToBounds()
            .background(Color.White)
            .pointerInput(viewModel.isAnnotationMode, viewModel.isSelectMode, viewModel.currentTool) {
                if (viewModel.isAnnotationMode) {
                    if (viewModel.isSelectMode) {
                        detectTapGestures { offset ->
                            viewModel.selectStrokeAt(pageIndex, offset.x / size.width, offset.y / size.height)
                        }
                    } else {
                        detectDragGestures(
                            onDragStart = { offset ->
                                viewModel.startStroke(pageIndex, offset.x / size.width, offset.y / size.height)
                            },
                            onDrag = { change, _ ->
                                viewModel.continueStroke(change.position.x / size.width, change.position.y / size.height)
                            },
                            onDragEnd = {
                                viewModel.endStroke()
                            },
                            onDragCancel = {
                                viewModel.cancelStroke()
                            }
                        )
                    }
                }
            }
    ) {
        val pageWidth = constraints.maxWidth.toFloat()
        val pageHeight = constraints.maxHeight.toFloat()
        
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = "Page $pageIndex",
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.FillBounds
        )

        if (viewModel.showAnnotations) {
            AnnotationLayer(
                strokes = annotations.filter { it.pageIndex == pageIndex },
                selectedStrokeId = viewModel.selectedStrokeId,
                pageWidth = pageWidth,
                pageHeight = pageHeight
            )
        }
        
        if (viewModel.isAnnotationMode && viewModel.drawingPageIndex == pageIndex) {
            DrawingLayer(
                currentPoints = viewModel.currentStrokePoints,
                widthRatio = viewModel.strokeWidth,
                color = viewModel.strokeColor,
                alpha = viewModel.strokeAlpha,
                pageWidth = pageWidth,
                pageHeight = pageHeight
            )
        }

        if (viewModel.selectedStrokeId != null && viewModel.currentPage == pageIndex) {
            viewModel.selectionPos?.let { pos ->
                FloatingDeleteButton(
                    onDelete = { viewModel.deleteSelectedStroke() },
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .offset {
                            IntOffset(
                                x = (pos.x * pageWidth).toInt() - (24.dp.toPx() / currentScale).toInt(),
                                y = (pos.y * pageHeight).toInt() - (60.dp.toPx() / currentScale).toInt()
                            )
                        }
                        .graphicsLayer {
                            scaleX = 1f / currentScale
                            scaleY = 1f / currentScale
                        }
                )
            }
        }
    }
}

@Composable
fun FloatingDeleteButton(
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.size(48.dp),
        shape = CircleShape,
        color = Color.Red,
        contentColor = Color.White,
        tonalElevation = 8.dp
    ) {
        IconButton(onClick = onDelete) {
            Icon(
                imageVector = Icons.Rounded.Delete,
                contentDescription = "Delete annotation",
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

@Composable
fun AnnotationLayer(
    strokes: List<AnnotationEntity>,
    selectedStrokeId: String?,
    pageWidth: Float,
    pageHeight: Float
) {
    androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
        strokes.forEach { stroke ->
            val actualWidth = stroke.widthRatio * pageWidth
            val color = Color(stroke.colorArgb)
            val isSelected = stroke.id == selectedStrokeId
            
            if (stroke.points.size == 2) {
                if (isSelected) {
                    drawCircle(
                        color = Color.Cyan,
                        alpha = 0.5f,
                        center = Offset(stroke.points[0] * pageWidth, stroke.points[1] * pageHeight),
                        radius = (actualWidth / 2f) + 8f
                    )
                }
                drawCircle(
                    color = color,
                    alpha = stroke.alpha,
                    center = Offset(stroke.points[0] * pageWidth, stroke.points[1] * pageHeight),
                    radius = actualWidth / 2f
                )
            } else if (stroke.points.size >= 4) {
                val path = Path().apply {
                    moveTo(stroke.points[0] * pageWidth, stroke.points[1] * pageHeight)
                    
                    for (i in 2 until stroke.points.size - 2 step 2) {
                        val x1 = stroke.points[i] * pageWidth
                        val y1 = stroke.points[i + 1] * pageHeight
                        val x2 = stroke.points[i + 2] * pageWidth
                        val y2 = stroke.points[i + 3] * pageHeight
                        
                        quadraticTo(x1, y1, (x1 + x2) / 2, (y1 + y2) / 2)
                    }
                    
                    val lastX = stroke.points[stroke.points.size - 2] * pageWidth
                    val lastY = stroke.points[stroke.points.size - 1] * pageHeight
                    lineTo(lastX, lastY)
                }

                if (isSelected) {
                    drawPath(
                        path = path,
                        color = Color.Cyan,
                        alpha = 0.5f,
                        style = Stroke(width = actualWidth + 8f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }

                drawPath(
                    path = path,
                    color = color,
                    alpha = stroke.alpha,
                    style = Stroke(width = actualWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }
        }
    }
}

@Composable
fun DrawingLayer(
    currentPoints: List<Float>,
    widthRatio: Float,
    color: Int,
    alpha: Float,
    pageWidth: Float,
    pageHeight: Float
) {
    androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
        if (currentPoints.size >= 4) {
             val path = Path().apply {
                    moveTo(currentPoints[0] * pageWidth, currentPoints[1] * pageHeight)
                    
                    for (i in 2 until currentPoints.size - 2 step 2) {
                        val x1 = currentPoints[i] * pageWidth
                        val y1 = currentPoints[i + 1] * pageHeight
                        val x2 = currentPoints[i + 2] * pageWidth
                        val y2 = currentPoints[i + 3] * pageHeight
                        
                        quadraticTo(x1, y1, (x1 + x2) / 2, (y1 + y2) / 2)
                    }
                    
                    val lastX = currentPoints[currentPoints.size - 2] * pageWidth
                    val lastY = currentPoints[currentPoints.size - 1] * pageHeight
                    lineTo(lastX, lastY)
                }

                drawPath(
                    path = path,
                    color = Color(color),
                    alpha = alpha,
                    style = Stroke(width = widthRatio * pageWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
        }
    }
}
