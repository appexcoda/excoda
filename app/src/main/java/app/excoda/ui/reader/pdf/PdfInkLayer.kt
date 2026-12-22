package app.excoda.ui.reader.pdf

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import app.excoda.data.ink.InkStroke
import app.excoda.data.ink.PdfTextNote
import kotlin.math.roundToInt

internal sealed interface InkDraw

internal data class InkDot(val center: Offset, val radius: Float) : InkDraw

internal data class InkCurve(val path: Path, val width: Float) : InkDraw

internal data class InkLayerItem(val ink: InkDraw, val color: Color, val alpha: Float, val halo: Boolean)

internal fun inkOf(stroke: InkStroke, transform: PageTransform, sizePerPoint: Float): InkDraw? {
    val points = apply(transform, stroke.points)
    return when {
        points.size < 2 -> null
        points.size == 2 -> InkDot(Offset(points[0], points[1]), widthPx(stroke.width, sizePerPoint) / 2f)
        else -> InkCurve(inkPath(points), widthPx(stroke.width, sizePerPoint))
    }
}

internal fun haloOf(ink: InkDraw, haloPx: Float): InkDraw = when (ink) {
    is InkDot -> InkDot(ink.center, ink.radius + haloPx)
    is InkCurve -> InkCurve(ink.path, ink.width + haloPx)
}

internal fun inkLayerItems(
    strokes: List<InkStroke>,
    transforms: Map<Int, PageTransform>,
    sizePerPoint: Float,
    selectedId: String?,
    haloPx: Float,
): List<InkLayerItem> = strokes.flatMap { stroke ->
    val transform = transforms[stroke.page] ?: return@flatMap emptyList()
    val ink = inkOf(stroke, transform, sizePerPoint) ?: return@flatMap emptyList()
    val color = Color(stroke.colorArgb)
    val plain = InkLayerItem(ink, color, stroke.alpha, false)
    if (stroke.id == selectedId) {
        listOf(InkLayerItem(haloOf(ink, haloPx), color, stroke.alpha, true), plain)
    } else {
        listOf(plain)
    }
}

private fun inkPath(points: List<Float>): Path {
    val path = Path()
    path.moveTo(points[0], points[1])
    var index = 2
    while (index + 1 < points.size) {
        val next = index + 2
        val controlX = points[index]
        val controlY = points[index + 1]
        val endX = if (next >= points.size) controlX else points[next]
        val endY = if (next >= points.size) controlY else points[next + 1]
        path.quadraticTo(controlX, controlY, (controlX + endX) / 2f, (controlY + endY) / 2f)
        index = next
    }
    path.lineTo(points[points.size - 2], points[points.size - 1])
    return path
}

internal object PdfInkLayerTokens {
    const val NOTE_WRAP_PT = 1000f
    const val NOTE_MIN_WRAP_PT = 100f
    const val NOTE_CACHE_SIZE = 64
}

internal fun noteTextStyle(fontSize: TextUnit, color: Color): TextStyle = TextStyle(fontSize = fontSize, color = color)

internal fun Density.measureNote(
    textMeasurer: TextMeasurer,
    text: String,
    sizePx: Float,
    maxWidthPx: Float,
): TextLayoutResult = textMeasurer.measure(
    AnnotatedString(text),
    style = noteTextStyle(sizePx.toSp(), Color.Black),
    constraints = Constraints(maxWidth = maxWidthPx.roundToInt()),
)

internal data class MeasuredNote(val note: PdfTextNote, val topLeft: Offset, val widthPx: Float, val heightPx: Float)

private inline fun forEachPlacedNote(
    notes: List<PdfTextNote>,
    transforms: Map<Int, PageTransform>,
    sizePerPoint: Float,
    action: (note: PdfTextNote, topLeft: Offset, fontSizePx: Float, maxWidthPx: Float) -> Unit,
) {
    notes.forEach { note ->
        val transform = transforms[note.page] ?: return@forEach
        action(
            note,
            Offset(transform.originX + note.x * transform.scaleX, transform.originY + note.y * transform.scaleY),
            note.sizePt * sizePerPoint,
            PdfInkLayerTokens.NOTE_WRAP_PT * sizePerPoint,
        )
    }
}

internal fun measuredNotes(
    notes: List<PdfTextNote>,
    transforms: Map<Int, PageTransform>,
    sizePerPoint: Float,
    measure: (text: String, fontSizePx: Float, maxWidthPx: Float) -> Pair<Float, Float>,
): List<MeasuredNote> = buildList {
    forEachPlacedNote(notes, transforms, sizePerPoint) { note, topLeft, fontSizePx, maxWidthPx ->
        val (widthPx, heightPx) = measure(note.text, fontSizePx, maxWidthPx)
        add(MeasuredNote(note = note, topLeft = topLeft, widthPx = widthPx, heightPx = heightPx))
    }
}

internal data class PageTransform(val originX: Float, val originY: Float, val scaleX: Float, val scaleY: Float)

@Composable
internal fun PdfInkLayer(
    strokes: List<InkStroke>,
    viewport: () -> InkViewport,
    transforms: (InkViewport) -> Map<Int, PageTransform>,
    selectedId: String?,
    visible: Boolean,
    notes: List<PdfTextNote>,
    noteSelectedId: String?,
    textMeasurer: TextMeasurer,
    modifier: Modifier = Modifier,
) {
    if (!visible) return
    val haloPx = with(LocalDensity.current) { HALO_WIDTH.toPx() }
    Canvas(modifier) {
        val current = viewport()
        val currentTransforms = transforms(current)
        val items = inkLayerItems(strokes, currentTransforms, current.sizePerPoint, selectedId, haloPx)
        items.forEach { item -> drawInk(item) }
        forEachPlacedNote(notes, currentTransforms, current.sizePerPoint) { note, topLeft, sizePx, maxPx ->
            val layout = measureNote(textMeasurer, note.text, sizePx, maxPx)
            if (note.id == noteSelectedId) {
                drawRect(
                    Color.Cyan,
                    topLeft = topLeft,
                    size = Size(layout.size.width.toFloat(), layout.size.height.toFloat()),
                    style = Stroke(width = 1.dp.toPx()),
                )
            }
            drawText(
                layout,
                color = Color(note.colorArgb),
                topLeft = topLeft,
            )
        }
    }
}

private fun DrawScope.drawInk(item: InkLayerItem) {
    val color = if (item.halo) HALO_COLOR else item.color.copy(alpha = item.color.alpha * item.alpha)
    when (val ink = item.ink) {
        is InkDot -> drawCircle(color, ink.radius, ink.center)

        is InkCurve -> drawPath(
            ink.path,
            color,
            style = Stroke(width = ink.width, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

private val HALO_COLOR = Color.Cyan

private val HALO_WIDTH: Dp = 8.dp
