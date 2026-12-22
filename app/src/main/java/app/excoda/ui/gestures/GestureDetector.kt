package app.excoda.ui.gestures

import com.google.mediapipe.tasks.components.containers.Category
import com.google.mediapipe.tasks.components.containers.NormalizedLandmark

data class FaceResult(val landmarks: List<NormalizedLandmark>, val blendshapes: List<Category>?)

interface GestureDetector {
    fun detect(face: FaceResult): Map<FaceGestureType, Float>

    fun reset() {}
}
