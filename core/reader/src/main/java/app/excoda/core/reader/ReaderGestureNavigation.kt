package app.excoda.core.reader

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import app.excoda.core.facegestures.FaceGestureController
import app.excoda.core.facegestures.FaceGestureType
import app.excoda.core.logging.LxLog

@Composable
fun AutoEnableGesturesEffect(
    faceGestureController: FaceGestureController,
    autoEnableGestures: Boolean,
    gestureConsentGiven: Boolean,
    fileUri: String,
    tag: String = "Reader"
) {
    LaunchedEffect(fileUri, autoEnableGestures, gestureConsentGiven) {
        if (autoEnableGestures && gestureConsentGiven) {
            LxLog.d(tag, "Auto-enabling gestures for $fileUri")
            faceGestureController.enable()
        }
    }
}

fun pageTurnGestureHandler(
    onNextPage: () -> Unit,
    onPreviousPage: () -> Unit
): (FaceGestureType) -> Unit = { gestureType ->
    when (gestureType) {
        FaceGestureType.MouthStretchRight, FaceGestureType.BrowRaiseRight -> {
            LxLog.d("PageTurn", "$gestureType -> Next page")
            onNextPage()
        }
        FaceGestureType.MouthStretchLeft, FaceGestureType.Smile -> {
            LxLog.d("PageTurn", "$gestureType -> Previous page")
            onPreviousPage()
        }
    }
}