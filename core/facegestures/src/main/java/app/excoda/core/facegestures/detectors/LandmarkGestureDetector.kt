package app.excoda.core.facegestures.detectors

import app.excoda.core.facegestures.FaceResult
import app.excoda.core.facegestures.FaceGestureType

interface LandmarkGestureDetector {
    val gestureType: FaceGestureType
    fun detect(face: FaceResult): Float?
    fun reset() {}
}
