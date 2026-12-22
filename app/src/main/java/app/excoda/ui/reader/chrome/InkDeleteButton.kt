package app.excoda.ui.reader.chrome

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.excoda.R
import kotlin.math.roundToInt

@Composable
internal fun BoxScope.InkDeleteButton(
    position: () -> Offset?,
    container: IntSize,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val description = stringResource(R.string.reader_ink_delete_stroke_cd)
    val sizePx = with(LocalDensity.current) { BUTTON_SIZE.toPx() }
    Box(
        modifier = modifier
            .align(AbsoluteAlignment.TopLeft)
            .absoluteOffset {
                val current = position()
                if (current == null) {
                    IntOffset(-sizePx.roundToInt(), -sizePx.roundToInt())
                } else {
                    val clamped = clampToContainer(current, sizePx, container)
                    IntOffset(clamped.x.roundToInt(), clamped.y.roundToInt())
                }
            }
            .size(BUTTON_SIZE)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.error)
            .clickable(onClick = onDelete)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_delete),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onError,
            modifier = Modifier.size(ICON_SIZE),
        )
    }
}

internal fun clampToContainer(offset: Offset, sizePx: Float, container: IntSize): Offset {
    val travelX = (container.width - sizePx).coerceAtLeast(0f)
    val travelY = (container.height - sizePx).coerceAtLeast(0f)
    return Offset(
        x = (offset.x - sizePx / 2).coerceIn(0f, travelX),
        y = (offset.y - sizePx / 2).coerceIn(0f, travelY),
    )
}

private val BUTTON_SIZE: Dp = 40.dp
private val ICON_SIZE: Dp = 20.dp
