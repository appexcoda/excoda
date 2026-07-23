package app.excoda.core.facegestures

import kotlinx.coroutines.flow.StateFlow

enum class FaceGestureType(val displayName: String) {
    None("None"),
    BrowRaiseRight("Right eyebrow up"),
    BrowRaiseLeft("Left eyebrow up"),
    Smile("Smile"),
    MouthStretchRight("Mouth right"),
    MouthStretchLeft("Mouth left"),
    HeadNod("Head nod"),
}

interface FaceGestureHost {
    val isEnabled: StateFlow<Boolean>

    fun setEnabled(enabled: Boolean)
    fun setGestureHandler(handler: (FaceGestureType) -> Unit)
    fun clearGestureHandler()
}