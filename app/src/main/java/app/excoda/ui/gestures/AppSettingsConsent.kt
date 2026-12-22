package app.excoda.ui.gestures

import app.excoda.data.settings.AppSettingValue
import app.excoda.data.settings.AppSettings
import app.excoda.data.settings.BooleanCodec
import app.excoda.data.settings.read
import app.excoda.data.settings.write

class AppSettingsConsent(private val store: AppSettings, private val sectionId: String, valueId: String) : Consent {

    private val consentValue = AppSettingValue(valueId, BooleanCodec)

    override suspend fun consentGiven(): Boolean = store.read(sectionId, consentValue) ?: false

    override suspend fun recordConsent() {
        store.write(sectionId, consentValue, true)
    }
}
