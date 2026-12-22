package app.excoda.ui.gestures

import kotlinx.coroutines.flow.StateFlow

enum class FaceGestureType {
    None,
    BrowRaiseRight,
    BrowRaiseLeft,
    Smile,
    MouthStretchRight,
    MouthStretchLeft,
    HeadNod,
}

interface FaceGestureHost {
    val isEnabled: StateFlow<Boolean>

    fun setEnabled(enabled: Boolean)

    fun setGestureHandler(handler: (FaceGestureType) -> Unit)

    fun clearGestureHandler()
}
