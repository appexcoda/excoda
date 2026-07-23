package app.excoda.core.facegestures.detectors

import app.excoda.core.facegestures.FaceGestureType

interface SingleGestureDetector {
    val gestureType: FaceGestureType
    fun detect(scores: Map<String, Float>): Float?
    fun reset() {}
}
