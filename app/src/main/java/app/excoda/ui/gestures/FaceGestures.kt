package app.excoda.ui.gestures

import app.excoda.data.settings.AppSettings
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FaceGestures @Inject constructor(
    val controller: FaceGestureController,
    val host: SimpleFaceGestureHost,
    val config: GestureConfig,
    val filter: SimpleGestureFilter,
    val store: AppSettings,
)
