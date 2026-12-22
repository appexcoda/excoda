package app.excoda.ui.reader.pdf

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import app.excoda.R
import app.excoda.data.ink.PdfTextNote
import app.excoda.ui.reader.chrome.InkToolState
import kotlinx.coroutines.flow.drop
import kotlin.math.roundToInt

private val FieldInnerPadding = 4.dp
private val GripWidth = 24.dp
private val GripBarThickness = 4.dp
private val GripBarLength = 28.dp

@Composable
internal fun BoxScope.PdfTextNoteEditor(
    draft: NoteDraft,
    tool: InkToolState,
    textMeasurer: TextMeasurer,
    anchor: () -> Offset?,
    viewport: () -> InkViewport,
    container: IntSize,
    onText: (String) -> Unit,
    onCommit: (String) -> Unit,
    onBounds: (Rect?) -> Unit,
    onAnchorMove: (Offset) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val imeBottom = WindowInsets.ime.getBottom(density)
    var fieldHeightPx by remember { mutableIntStateOf(0) }
    val anchorOffset = anchor() ?: return
    val sizePerPoint = viewport().sizePerPoint
    val gripWidthPx = with(density) { GripWidth.toPx() }
    val innerPaddingPx = with(density) { FieldInnerPadding.toPx() }
    key(draft.session) {
        val fieldState = rememberTextFieldState(draft.text)
        val textWidthPx = with(density) {
            noteFieldWidthPx(textMeasurer, fieldState.text.toString(), tool.width * sizePerPoint, sizePerPoint)
        }
        val fieldWidthPx = gripWidthPx + textWidthPx + 2 * innerPaddingPx
        val focusRequester = remember { FocusRequester() }
        LaunchedEffect(Unit) {
            focusRequester.requestFocus()
        }
        DisposableEffect(Unit) {
            onDispose { onBounds(null) }
        }
        val placement = Modifier
            .noteFieldPlacement(
                anchorOffset = anchorOffset,
                gripWidthPx = gripWidthPx,
                innerPaddingPx = innerPaddingPx,
                container = container,
                imeBottom = imeBottom,
                fieldHeightPx = fieldHeightPx,
                onHeight = { fieldHeightPx = it },
                onBounds = onBounds,
            )
            .height(IntrinsicSize.Min)
            .width(with(density) { fieldWidthPx.toDp() })
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(modifier = modifier.align(AbsoluteAlignment.TopLeft).then(placement)) {
                NoteAnchorGrip(
                    anchor = anchor,
                    onAnchorMove = onAnchorMove,
                    modifier = Modifier
                        .width(GripWidth)
                        .fillMaxHeight(),
                )
                NoteField(
                    fieldState = fieldState,
                    colorArgb = tool.colorArgb,
                    fontSize = with(density) { (tool.width * sizePerPoint).toSp() },
                    textWidth = with(density) { textWidthPx.toDp() },
                    onText = onText,
                    onCommit = onCommit,
                    focusRequester = focusRequester,
                    modifier = Modifier
                        .fillMaxHeight()
                        .border(1.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp))
                        .testTag(PdfInkHostTokens.NOTE_EDITOR_BOX),
                )
            }
        }
    }
}

private fun Density.noteFieldWidthPx(
    textMeasurer: TextMeasurer,
    text: String,
    sizePx: Float,
    sizePerPoint: Float,
): Float {
    val measuredPx = measureNote(textMeasurer, text, sizePx, Float.MAX_VALUE).size.width.toFloat()
    return noteFieldWidthPx(measuredPx, sizePerPoint)
}

private fun noteFieldWidthPx(measuredPx: Float, sizePerPoint: Float): Float {
    val floorPx = maxOf(PdfInkLayerTokens.NOTE_MIN_WRAP_PT * sizePerPoint, PdfInkHostTokens.MIN_FIELD_WIDTH_PX)
    return measuredPx.coerceIn(floorPx, maxOf(PdfInkLayerTokens.NOTE_WRAP_PT * sizePerPoint, floorPx))
}

@Composable
private fun NoteField(
    fieldState: TextFieldState,
    colorArgb: Int,
    fontSize: TextUnit,
    textWidth: Dp,
    onText: (String) -> Unit,
    onCommit: (String) -> Unit,
    focusRequester: FocusRequester,
    modifier: Modifier = Modifier,
) {
    val style = noteTextStyle(fontSize, Color(colorArgb))
    val latestOnText by rememberUpdatedState(onText)
    LaunchedEffect(fieldState) {
        snapshotFlow { fieldState.text.toString() }
            .drop(1)
            .collect { latestOnText(it) }
    }
    Box(modifier) {
        if (fieldState.text.isEmpty()) {
            Text(
                stringResource(R.string.reader_note_placeholder),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = style,
                modifier = Modifier
                    .matchParentSize()
                    .padding(horizontal = FieldInnerPadding),
            )
        }
        BasicTextField(
            state = fieldState,
            modifier = Modifier
                .padding(horizontal = FieldInnerPadding)
                .width(textWidth)
                .testTag(PdfInkHostTokens.NOTE_EDITOR_FIELD)
                .focusRequester(focusRequester),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done, autoCorrectEnabled = false),
            onKeyboardAction = KeyboardActionHandler { onCommit(fieldState.text.toString()) },
            textStyle = style,
        )
    }
}

@Composable
private fun NoteAnchorGrip(anchor: () -> Offset?, onAnchorMove: (Offset) -> Unit, modifier: Modifier = Modifier) {
    val latestAnchor by rememberUpdatedState(anchor)
    val latestOnAnchorMove by rememberUpdatedState(onAnchorMove)
    Box(
        modifier
            .testTag(PdfInkHostTokens.NOTE_EDITOR_GRIP)
            .pointerInput(Unit) {
                var start: Offset? = null
                var total = Offset.Zero
                detectDragGestures(
                    onDragStart = {
                        start = latestAnchor()
                        total = Offset.Zero
                    },
                ) { change, amount ->
                    change.consume()
                    total += amount
                    start?.let { latestOnAnchorMove(it + total) }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .testTag(PdfInkHostTokens.NOTE_EDITOR_BAR)
                .heightIn(max = GripBarLength)
                .fillMaxHeight()
                .width(GripBarThickness)
                .background(MaterialTheme.colorScheme.onSurfaceVariant, CircleShape),
        )
    }
}

private fun Modifier.noteFieldPlacement(
    anchorOffset: Offset,
    gripWidthPx: Float,
    innerPaddingPx: Float,
    container: IntSize,
    imeBottom: Int,
    fieldHeightPx: Int,
    onHeight: (Int) -> Unit,
    onBounds: (Rect?) -> Unit,
): Modifier = this
    .absoluteOffset {
        val margin = PdfInkHostTokens.FIELD_MARGIN_PX
        val left = (anchorOffset.x - gripWidthPx - innerPaddingPx).coerceAtLeast(0f)
        val top = anchorOffset.y
            .coerceAtMost(container.height - imeBottom - fieldHeightPx - margin)
            .coerceAtLeast(0f)
        IntOffset(left.roundToInt(), top.roundToInt())
    }
    .onGloballyPositioned { coords ->
        onHeight(coords.size.height)
        onBounds(
            Rect(
                coords.positionInRoot(),
                Size(coords.size.width.toFloat(), coords.size.height.toFloat()),
            ),
        )
    }

@Composable
internal fun rememberNoteCandidates(
    mapper: PdfInkMapper,
    viewport: () -> InkViewport,
    noteRows: List<PdfTextNote>,
    notePending: List<PdfTextNote>,
    hidden: Set<String>,
    textMeasurer: TextMeasurer,
): (Int) -> List<NoteCandidate> {
    val density = LocalDensity.current
    return remember(mapper, viewport, noteRows, notePending, hidden, textMeasurer, density) {
        { page: Int ->
            val current = viewport()
            val visible = visibleNotes(noteRows, notePending, hidden).filter { it.page == page }
            val transforms = mapper.transforms(setOf(page))
            measuredNotes(visible, transforms, current.sizePerPoint) { text, sizePx, maxPx ->
                with(density) { measureNote(textMeasurer, text, sizePx, maxPx) }
                    .size.let { it.width.toFloat() to it.height.toFloat() }
            }.map { m ->
                NoteCandidate(m.note, InkBox(m.note.x, m.note.y, m.widthPx / current.zoom, m.heightPx / current.zoom))
            }
        }
    }
}
