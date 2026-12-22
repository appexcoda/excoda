package app.excoda.ui.gestures.detectors

import app.excoda.ui.gestures.FaceResult

interface LandmarkGestureDetector {

    fun detect(face: FaceResult): Float?

    fun reset() {}
}
