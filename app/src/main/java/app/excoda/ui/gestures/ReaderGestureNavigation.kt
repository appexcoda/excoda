package app.excoda.ui.gestures

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect

@Composable
fun AutoEnableGesturesEffect(
    controller: FaceGestureController,
    autoEnableGestures: Boolean,
    gestureConsentGiven: Boolean,
    gesturesConfigured: Boolean,
    fileUri: String,
    isDocumentReady: Boolean = true,
    manualDisable: Boolean = false,
    tag: String = "Reader",
) {
    LaunchedEffect(
        fileUri,
        autoEnableGestures,
        gestureConsentGiven,
        gesturesConfigured,
        isDocumentReady,
        manualDisable,
    ) {
        val canAutoEnable = autoEnableGestures && gestureConsentGiven && gesturesConfigured &&
            isDocumentReady && !manualDisable
        if (canAutoEnable) {
            GestureLog.d(tag, "Auto-enabling gestures")
            controller.enable()
        }
    }
}

fun pageTurnGestureHandler(
    forwardGesture: FaceGestureType,
    backwardGesture: FaceGestureType,
    playbackActive: Boolean = false,
    suppressed: Boolean = false,
    onNextPage: () -> Unit,
    onPreviousPage: () -> Unit,
): (FaceGestureType) -> Unit {
    if (suppressed) {
        return { gestureType ->
            GestureLog.d("PageTurn", "$gestureType suppressed while annotating")
        }
    }
    val forwardDisabled = playbackActive || forwardGesture == FaceGestureType.None ||
        forwardGesture == backwardGesture
    val backwardDisabled = playbackActive || backwardGesture == FaceGestureType.None ||
        backwardGesture == forwardGesture
    return { gestureType ->
        when (gestureType) {
            forwardGesture -> if (!forwardDisabled) {
                GestureLog.d("PageTurn", "$gestureType -> Next page")
                onNextPage()
            }

            backwardGesture -> if (!backwardDisabled) {
                GestureLog.d("PageTurn", "$gestureType -> Previous page")
                onPreviousPage()
            }

            else -> {}
        }
    }
}
