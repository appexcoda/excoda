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
    isDocumentReady: Boolean = true,
    tag: String = "Reader"
) {
    LaunchedEffect(fileUri, autoEnableGestures, gestureConsentGiven, isDocumentReady) {
        if (autoEnableGestures && gestureConsentGiven && isDocumentReady) {
            LxLog.d(tag, "Auto-enabling gestures for $fileUri")
            faceGestureController.enable()
        }
    }
}

fun pageTurnGestureHandler(
    forwardGesture: FaceGestureType,
    backwardGesture: FaceGestureType,
    onNextPage: () -> Unit,
    onPreviousPage: () -> Unit
): (FaceGestureType) -> Unit = { gestureType ->
    when (gestureType) {
        forwardGesture -> if (forwardGesture != FaceGestureType.None) {
            LxLog.d("PageTurn", "$gestureType -> Next page")
            onNextPage()
        }
        backwardGesture -> if (backwardGesture != FaceGestureType.None) {
            LxLog.d("PageTurn", "$gestureType -> Previous page")
            onPreviousPage()
        }
        else -> {}
    }
}