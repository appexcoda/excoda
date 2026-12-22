package app.excoda.ui.voice

import app.excoda.data.settings.AppSettingValue
import app.excoda.data.settings.BooleanCodec

internal object VoiceSettings {
    const val SECTION_ID = "voice"

    val CONSENT_GIVEN = AppSettingValue("consentGiven", BooleanCodec)
}
