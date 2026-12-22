package app.excoda.ui.gestures.detectors

interface SingleGestureDetector {

    fun detect(scores: Map<String, Float>): Float?

    fun reset() {}
}
