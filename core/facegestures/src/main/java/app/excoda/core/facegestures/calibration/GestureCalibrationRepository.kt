package app.excoda.core.facegestures.calibration

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import app.excoda.core.facegestures.FaceGestureType
import app.excoda.core.settings.GlobalSettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.gestureCalibrationDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "gesture_calibration"
)

class GestureCalibrationRepository(
    context: Context,
    private val globalSettings: GlobalSettingsRepository,
) {

    private val dataStore = context.gestureCalibrationDataStore

    val calibration: Flow<GestureCalibration> = globalSettings.headNodPreset.map { presetName ->
        val headNod = HeadNodPreset.entries.find { it.name == presetName }?.thresholds
            ?: HeadNodPreset.Normal.thresholds
        GestureCalibration(headNod = headNod)
    }

    suspend fun setSmileThresholds(thresholds: SmileThresholds) {}

    suspend fun setBrowRaiseRightThresholds(thresholds: BrowThresholds) {}

    suspend fun setBrowRaiseLeftThresholds(thresholds: BrowThresholds) {}

    suspend fun setMouthRightThresholds(thresholds: MouthThresholds) {}

    suspend fun setMouthLeftThresholds(thresholds: MouthThresholds) {}

    suspend fun setHeadNodThresholds(thresholds: HeadNodThresholds) {}

    suspend fun resetGesture(type: FaceGestureType) {
        when (type) {
            FaceGestureType.HeadNod -> {
                globalSettings.setHeadNodPreset(null)
            }
            else -> {}
        }
    }

    fun isCalibrated(type: FaceGestureType, prefs: Preferences): Boolean = false

    val rawPreferences: Flow<Preferences> = dataStore.data
}
