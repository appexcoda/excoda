package app.excoda.core.facegestures.calibration

import app.excoda.core.facegestures.FaceGestureType
import app.excoda.core.facegestures.FaceResult

class CalibrationScoreExtractor(private val gestureType: FaceGestureType) {

    fun reset() {}

    fun extract(face: FaceResult): Pair<Float, Float> {
        return 0f to 0f
    }
}
