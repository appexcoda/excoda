package app.excoda.core.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.globalSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "global_settings"
)

class GlobalSettingsRepository(context: Context) {
    private val dataStore = context.globalSettingsDataStore

    private val forwardGestureKey = stringPreferencesKey("forward_gesture")
    private val backwardGestureKey = stringPreferencesKey("backward_gesture")
    private val headNodPresetKey = stringPreferencesKey("head_nod_preset")
    private val registraHostKey = stringPreferencesKey("registra_host")
    private val registraRestApiKey = stringPreferencesKey("registra_api_key")
    private val gestureConsentGivenKey = booleanPreferencesKey("gesture_consent_given")
    private val autoEnableGesturesKey = booleanPreferencesKey("auto_enable_gestures")
    private val showCameraPreviewKey = booleanPreferencesKey("show_camera_preview")
    private val delegateModeKey = stringPreferencesKey("delegate_mode")

    val gestureConsentGiven: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[gestureConsentGivenKey] ?: false
    }

    suspend fun setGestureConsentGiven(given: Boolean) {
        dataStore.edit { preferences ->
            preferences[gestureConsentGivenKey] = given
        }
    }

    val autoEnableGestures: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[autoEnableGesturesKey] ?: false
    }

    suspend fun setAutoEnableGestures(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[autoEnableGesturesKey] = enabled
        }
    }

    val showCameraPreview: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[showCameraPreviewKey] ?: true
    }

    suspend fun setShowCameraPreview(show: Boolean) {
        dataStore.edit { preferences ->
            preferences[showCameraPreviewKey] = show
        }
    }

    val delegateMode: Flow<String> = dataStore.data.map { preferences ->
        preferences[delegateModeKey] ?: "AUTO"
    }

    suspend fun setDelegateMode(mode: String) {
        dataStore.edit { preferences ->
            preferences[delegateModeKey] = mode
        }
    }

    val forwardGestureName: Flow<String> = dataStore.data.map { preferences ->
        preferences[forwardGestureKey] ?: "MouthStretchRight"
    }

    suspend fun setForwardGestureName(name: String) {
        dataStore.edit { preferences ->
            preferences[forwardGestureKey] = name
        }
    }

    val backwardGestureName: Flow<String> = dataStore.data.map { preferences ->
        preferences[backwardGestureKey] ?: "MouthStretchLeft"
    }

    suspend fun setBackwardGestureName(name: String) {
        dataStore.edit { preferences ->
            preferences[backwardGestureKey] = name
        }
    }

    val headNodPreset: Flow<String> = dataStore.data.map { preferences ->
        preferences[headNodPresetKey] ?: "Normal"
    }

    suspend fun setHeadNodPreset(presetName: String?) {
        dataStore.edit { preferences ->
            if (presetName != null) {
                preferences[headNodPresetKey] = presetName
            } else {
                preferences.remove(headNodPresetKey)
            }
        }
    }

    val registraHost: Flow<String> = dataStore.data.map { preferences ->
        preferences[registraHostKey] ?: ""
    }

    suspend fun setRegistraHost(host: String) {
        dataStore.edit { preferences ->
            preferences[registraHostKey] = host
        }
    }

    val registraApiKey: Flow<String> = dataStore.data.map { preferences ->
        preferences[registraRestApiKey] ?: ""
    }

    suspend fun setRegistraApiKey(apiKey: String) {
        dataStore.edit { preferences ->
            preferences[registraRestApiKey] = apiKey
        }
    }

    suspend fun storeCertificate(host: String, fingerprint: String) {
        val key = stringPreferencesKey("cert_${host.replace(":", "_")}")
        dataStore.edit { preferences ->
            preferences[key] = fingerprint
        }
    }

    fun getCertificate(host: String): Flow<String?> {
        val key = stringPreferencesKey("cert_${host.replace(":", "_")}")
        return dataStore.data.map { preferences ->
            preferences[key]
        }
    }
}
