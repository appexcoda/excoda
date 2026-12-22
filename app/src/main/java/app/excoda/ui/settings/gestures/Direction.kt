package app.excoda.ui.settings.gestures

import app.excoda.R
import app.excoda.ui.gestures.FaceGestureType

enum class Direction { Forward, Backward }

fun GestureSettings.gestureFor(direction: Direction): FaceGestureType = when (direction) {
    Direction.Forward -> forwardGesture
    Direction.Backward -> backwardGesture
}

fun GestureSettings.gestureHeldBy(direction: Direction): FaceGestureType = when (direction) {
    Direction.Forward -> backwardGesture
    Direction.Backward -> forwardGesture
}

fun GestureSettings.choosing(direction: Direction, gesture: FaceGestureType): GestureSettings = when (direction) {
    Direction.Forward -> copy(forwardGesture = gesture)
    Direction.Backward -> copy(backwardGesture = gesture)
}

fun Direction.labelRes(): Int = when (this) {
    Direction.Forward -> R.string.gestures_forward
    Direction.Backward -> R.string.gestures_backward
}

internal fun Direction.disableRes(): Int = when (this) {
    Direction.Forward -> R.string.gestures_forward_cd
    Direction.Backward -> R.string.gestures_backward_cd
}

internal fun Direction.enableRes(): Int = when (this) {
    Direction.Forward -> R.string.gestures_forward_enable_cd
    Direction.Backward -> R.string.gestures_backward_enable_cd
}
