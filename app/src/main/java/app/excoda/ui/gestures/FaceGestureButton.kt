package app.excoda.ui.gestures

import app.excoda.R
import app.excoda.ui.theme.FaceTrackingLost
import app.excoda.ui.theme.FaceTrackingOk

fun faceGestureButtonAppearance(gesturesEnabled: Boolean, faceTracked: Boolean): GestureButtonAppearance =
    if (gesturesEnabled) {
        GestureButtonAppearance(
            iconRes = R.drawable.ic_sentiment_satisfied,
            tint = if (faceTracked) FaceTrackingOk else FaceTrackingLost,
        )
    } else {
        GestureButtonAppearance(iconRes = R.drawable.ic_gesture_shutter, tint = null)
    }
