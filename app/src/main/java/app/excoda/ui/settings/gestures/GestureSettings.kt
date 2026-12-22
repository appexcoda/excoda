package app.excoda.ui.settings.gestures

import app.excoda.data.settings.AppSettingValue
import app.excoda.data.settings.BooleanCodec
import app.excoda.data.settings.EnumCodec
import app.excoda.data.settings.toEncoded
import app.excoda.ui.gestures.DelegateMode
import app.excoda.ui.gestures.FaceGestureType
import app.excoda.ui.gestures.HeadNodPreset

data class GestureSettings(
    val delegateMode: DelegateMode = DelegateMode.AUTO,
    val showCameraPreview: Boolean = true,
    val autoEnableGestures: Boolean = false,
    val forwardGesture: FaceGestureType = FaceGestureType.MouthStretchRight,
    val backwardGesture: FaceGestureType = FaceGestureType.MouthStretchLeft,
    val headNodPreset: HeadNodPreset = HeadNodPreset.Normal,
    val gestureConsentGiven: Boolean = false,
)

object GestureSettingsRegistry {
    const val SECTION_ID = "gestures"

    val DELEGATE_MODE = AppSettingValue("delegateMode", EnumCodec(DelegateMode.entries))
    val SHOW_CAMERA_PREVIEW = AppSettingValue("showCameraPreview", BooleanCodec)
    val AUTO_ENABLE_GESTURES = AppSettingValue("autoEnableGestures", BooleanCodec)
    val FORWARD_GESTURE = AppSettingValue("forwardGesture", EnumCodec(FaceGestureType.entries))
    val BACKWARD_GESTURE = AppSettingValue("backwardGesture", EnumCodec(FaceGestureType.entries))
    val HEAD_NOD_PRESET = AppSettingValue("headNodPreset", EnumCodec(HeadNodPreset.entries))
    val GESTURE_CONSENT_GIVEN = AppSettingValue("gestureConsentGiven", BooleanCodec)

    val values: List<AppSettingValue<*>> = listOf(
        DELEGATE_MODE,
        SHOW_CAMERA_PREVIEW,
        AUTO_ENABLE_GESTURES,
        FORWARD_GESTURE,
        BACKWARD_GESTURE,
        HEAD_NOD_PRESET,
        GESTURE_CONSENT_GIVEN,
    )

    fun encode(settings: GestureSettings): List<Pair<AppSettingValue<*>, String>> = listOf(
        DELEGATE_MODE toEncoded settings.delegateMode,
        SHOW_CAMERA_PREVIEW toEncoded settings.showCameraPreview,
        AUTO_ENABLE_GESTURES toEncoded settings.autoEnableGestures,
        FORWARD_GESTURE toEncoded settings.forwardGesture,
        BACKWARD_GESTURE toEncoded settings.backwardGesture,
        HEAD_NOD_PRESET toEncoded settings.headNodPreset,
        GESTURE_CONSENT_GIVEN toEncoded settings.gestureConsentGiven,
    )

    fun read(stored: Map<String, Any>): GestureSettings {
        val base = GestureSettings()
        return base.copy(
            delegateMode = stored[DELEGATE_MODE.id] as? DelegateMode ?: base.delegateMode,
            showCameraPreview = stored[SHOW_CAMERA_PREVIEW.id] as? Boolean ?: base.showCameraPreview,
            autoEnableGestures = stored[AUTO_ENABLE_GESTURES.id] as? Boolean
                ?: base.autoEnableGestures,
            forwardGesture = stored[FORWARD_GESTURE.id] as? FaceGestureType ?: base.forwardGesture,
            backwardGesture = stored[BACKWARD_GESTURE.id] as? FaceGestureType ?: base.backwardGesture,
            headNodPreset = stored[HEAD_NOD_PRESET.id] as? HeadNodPreset ?: base.headNodPreset,
            gestureConsentGiven = stored[GESTURE_CONSENT_GIVEN.id] as? Boolean
                ?: base.gestureConsentGiven,
        )
    }
}
