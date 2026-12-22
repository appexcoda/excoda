package app.excoda.ui.reader.pdf

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ViewConfiguration
import kotlin.math.max

internal data class InkPoint(val page: Int, val x: Float, val y: Float)

internal data class InkMark(val page: Int, val points: List<Float>)

internal data class InkGestureSample(val pan: Offset, val centroid: Offset, val zoomFactor: Float)

internal data class InkEdgeInsets(val left: Float = 0f, val right: Float = 0f) {
    fun holds(x: Float, width: Float): Boolean = x < left || x > width - right

    companion object {
        val None = InkEdgeInsets()
    }
}

internal data class InkGestureStep(val running: Boolean, val sample: InkGestureSample?)

internal sealed interface InkGestureOutcome {
    data class Tap(val offset: Offset) : InkGestureOutcome

    data class Stroke(val mark: InkMark) : InkGestureOutcome

    data object Nothing : InkGestureOutcome
}

internal class InkGesture(private val start: Offset, private val page: Int) {
    private val points = mutableListOf<Float>()
    private var travel = 0f
    private var lastCentroid: Offset? = null
    private var lastSpan = 0f

    var abandoned: Boolean = false
        private set

    fun addPoint(point: InkPoint?) {
        if (point != null && point.page == page) {
            points.add(point.x)
            points.add(point.y)
        }
    }

    fun onEvent(changes: List<PointerInputChange>, pointAt: (Offset) -> InkPoint?): InkGestureStep {
        val pressed = changes.filter { it.pressed }
        if (pressed.isEmpty()) return InkGestureStep(running = false, sample = null)
        return InkGestureStep(running = true, sample = react(pressed, pointAt))
    }

    fun currentMark(): InkMark? = if (abandoned || points.isEmpty()) null else InkMark(page, points.toList())

    fun finish(touchSlop: Float): InkGestureOutcome = when {
        abandoned -> InkGestureOutcome.Nothing
        points.isEmpty() -> InkGestureOutcome.Nothing
        travel <= touchSlop -> InkGestureOutcome.Tap(start)
        else -> InkGestureOutcome.Stroke(InkMark(page, points.toList()))
    }

    private fun react(pressed: List<PointerInputChange>, pointAt: (Offset) -> InkPoint?): InkGestureSample? = when {
        pressed.size > 1 -> {
            if (!abandoned) abandon()
            sample(pressed)
        }

        abandoned -> {
            resetSpan()
            null
        }

        else -> {
            val change = pressed.first()
            addPoint(pointAt(change.position))
            travel = max(travel, (change.position - start).getDistance())
            null
        }
    }

    private fun abandon() {
        points.clear()
        abandoned = true
        travel = Float.MAX_VALUE
        resetSpan()
    }

    private fun resetSpan() {
        lastCentroid = null
        lastSpan = 0f
    }

    private fun sample(pressed: List<PointerInputChange>): InkGestureSample? {
        val centroid = pressed.centroid()
        val span = pressed.span()
        val previousCentroid = lastCentroid
        val previousSpan = lastSpan
        lastCentroid = centroid
        lastSpan = span
        if (previousCentroid == null || previousSpan <= 0f) return null
        return InkGestureSample(centroid - previousCentroid, centroid, span / previousSpan)
    }
}

internal fun Modifier.pdfInkGestures(
    enabled: Boolean,
    viewConfiguration: ViewConfiguration,
    edgeInsets: InkEdgeInsets,
    pointAt: (Offset) -> InkPoint?,
    onStroke: (InkMark) -> Unit,
    onTap: (Offset) -> Unit,
    onOffPageTap: (Offset) -> Unit = {},
    onTwoFinger: (pan: Offset, centroid: Offset, zoomFactor: Float) -> Unit,
    onProgress: (InkMark?) -> Unit,
): Modifier = if (!enabled) {
    this
} else {
    pointerInput(viewConfiguration, edgeInsets) {
        try {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val width = size.width.toFloat()
                if (edgeInsets.holds(down.position.x, width)) return@awaitEachGesture
                val first = pointAt(down.position)
                if (first == null) {
                    awaitOffPageTap(down, viewConfiguration.touchSlop, onOffPageTap)
                    return@awaitEachGesture
                }
                val gesture = InkGesture(down.position, first.page).apply { addPoint(first) }
                down.consume()
                onProgress(gesture.currentMark())
                trackInkGesture(gesture, viewConfiguration, pointAt, onStroke, onTap, onTwoFinger, onProgress)
            }
        } finally {
            onProgress(null)
        }
    }
}

private suspend fun AwaitPointerEventScope.trackInkGesture(
    gesture: InkGesture,
    viewConfiguration: ViewConfiguration,
    pointAt: (Offset) -> InkPoint?,
    onStroke: (InkMark) -> Unit,
    onTap: (Offset) -> Unit,
    onTwoFinger: (pan: Offset, centroid: Offset, zoomFactor: Float) -> Unit,
    onProgress: (InkMark?) -> Unit,
) {
    var cancelled: Boolean
    while (true) {
        val event = awaitPointerEvent()
        cancelled = event.changes.any { it.isConsumed }
        event.changes.forEach { it.consume() }
        val step = gesture.onEvent(event.changes, pointAt)
        onProgress(gesture.currentMark())
        step.sample?.let { onTwoFinger(it.pan, it.centroid, it.zoomFactor) }
        if (!step.running || cancelled) break
    }
    if (cancelled) {
        onProgress(null)
    } else {
        when (val outcome = gesture.finish(viewConfiguration.touchSlop)) {
            is InkGestureOutcome.Tap -> onTap(outcome.offset)
            is InkGestureOutcome.Stroke -> onStroke(outcome.mark)
            InkGestureOutcome.Nothing -> Unit
        }
    }
}

private suspend fun AwaitPointerEventScope.awaitOffPageTap(
    down: PointerInputChange,
    touchSlop: Float,
    onTap: (Offset) -> Unit,
) {
    var cancelled: Boolean
    while (true) {
        val event = awaitPointerEvent()
        val pressed = event.changes.filter { it.pressed }
        val change = pressed.firstOrNull { it.id == down.id }
        cancelled = event.changes.any { it.isConsumed } ||
            pressed.any { it.id != down.id } ||
            (change != null && (change.position - down.position).getDistance() > touchSlop)
        if (change == null || cancelled) break
    }
    if (!cancelled) onTap(down.position)
}

private fun List<PointerInputChange>.centroid(): Offset =
    fold(Offset.Zero) { total, change -> total + change.position } / size.toFloat()

private fun List<PointerInputChange>.span(): Float = if (size < 2) {
    0f
} else {
    (this[0].position - this[1].position).getDistance()
}
