package app.excoda.ui.gestures

import android.util.Size

private object GestureCameraTokens {
    const val WIDTH = 640
    const val HEIGHT = 480
}

enum class DelegateMode { AUTO, CPU, GPU }

data class GestureConfig(
    val cameraResolution: Size = Size(GestureCameraTokens.WIDTH, GestureCameraTokens.HEIGHT),
    val minFaceConfidence: Float = 0.6f,
    val minTrackingConfidence: Float = 0.6f,
    val detectionThreshold: Float = 0.2f,
    val smoothingAlpha: Float = 0.5f,
    val consecutiveFrames: Int = 3,
    val delegateMode: DelegateMode = DelegateMode.AUTO,
)
