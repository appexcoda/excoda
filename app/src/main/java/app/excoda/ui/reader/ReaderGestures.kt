package app.excoda.ui.reader

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs

private object ReaderGesture {
    const val VERTICAL_DOMINANCE = 1.5f
    val SWIPE_TRAVEL: Dp = 56.dp
}

@Composable
private fun rememberSwipeTravel(): Float = with(LocalDensity.current) { ReaderGesture.SWIPE_TRAVEL.toPx() }

@Composable
fun Modifier.onSwipeToTurnPage(
    viewConfiguration: ViewConfiguration,
    playing: Boolean,
    onNextPage: () -> Unit,
    onPreviousPage: () -> Unit,
): Modifier {
    val travelPx = rememberSwipeTravel()
    return pointerInput(viewConfiguration, travelPx, playing) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val origin = down.position
            var horizontal = 0f
            var vertical = 0f
            var pointers = 1
            var finished = false
            while (!finished) {
                val event = awaitPointerEvent()
                val pressed = event.changes.count { it.pressed }
                val change = event.changes.firstOrNull { it.id == down.id }
                val ended = change == null || !change.pressed
                if (pressed > 1 || ended) {
                    pointers = if (pressed > 1) 2 else 1
                    break
                }
                val delta = change.position - origin
                horizontal = delta.x
                vertical = delta.y
                finished = abs(horizontal) > travelPx
            }
            val turns = pointers == 1 && !playing && abs(horizontal) > travelPx &&
                abs(horizontal) > abs(vertical) * ReaderGesture.VERTICAL_DOMINANCE
            if (turns) {
                if (horizontal < 0f) onNextPage() else onPreviousPage()
            }
        }
    }
}

fun Modifier.toggleChromeOnLongPress(
    chromeVisibleState: MutableState<Boolean>,
    viewConfiguration: ViewConfiguration,
    onLongPressBegan: (() -> Unit)? = null,
    onLongPressEnded: (() -> Unit)? = null,
): Modifier = pointerInput(viewConfiguration, chromeVisibleState, onLongPressBegan, onLongPressEnded) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        if (awaitHeldLongPress(down, viewConfiguration.touchSlop)) {
            chromeVisibleState.value = !chromeVisibleState.value
            onLongPressBegan?.invoke()
            try {
                var ended = false
                while (!ended) {
                    ended = awaitPointerEvent().changes.none { it.pressed }
                }
            } finally {
                onLongPressEnded?.invoke()
            }
        }
    }
}

private suspend fun AwaitPointerEventScope.awaitHeldLongPress(down: PointerInputChange, touchSlop: Float): Boolean {
    val origin = down.position
    val interrupted = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
        var done = false
        while (!done) {
            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
            done = change == null || !change.pressed ||
                (change.position - origin).getDistance() > touchSlop
        }
    }
    return interrupted == null
}
