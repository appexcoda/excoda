package app.excoda.data.registra

import app.excoda.data.settings.AppSettingValue
import app.excoda.data.settings.AppSettings
import app.excoda.data.settings.StringCodec
import app.excoda.data.settings.read
import app.excoda.data.settings.write
import javax.inject.Inject
import javax.inject.Singleton

data class RegistraCredentials(val host: String = "", val apiKey: String = "") {
    val configured: Boolean
        get() = host.isNotBlank() && apiKey.isNotBlank()
}

object RegistraSettingsRegistry {
    const val SECTION_ID = "registra"
    private const val ESCAPE_PREFIX = "_"
    private const val HEX_RADIX = 16
    private const val ESCAPE_WIDTH = 4

    val HOST = AppSettingValue("host", StringCodec)
    val API_KEY = AppSettingValue("apiKey", StringCodec)

    val values: List<AppSettingValue<*>> = listOf(
        HOST,
        API_KEY,
    )

    fun normalizedHost(host: String): String = host.trim().trimEnd('/')

    fun sanitizeHost(host: String): String = buildString {
        normalizedHost(host).forEach { character ->
            if (character.isLetterOrDigit() || character == '.' || character == '-') {
                append(character)
            } else {
                append(ESCAPE_PREFIX).append(character.code.toString(HEX_RADIX).padStart(ESCAPE_WIDTH, '0'))
            }
        }
    }

    fun certValue(host: String): AppSettingValue<String> = AppSettingValue("cert.${sanitizeHost(host)}", StringCodec)

    fun read(stored: Map<String, Any>): RegistraCredentials = RegistraCredentials(
        host = (stored[HOST.id] as? String).orEmpty().trim(),
        apiKey = (stored[API_KEY.id] as? String).orEmpty().trim(),
    )
}

suspend fun readCredentials(store: AppSettings): RegistraCredentials = RegistraSettingsRegistry.read(
    store.readAll(RegistraSettingsRegistry.SECTION_ID, RegistraSettingsRegistry.values),
)

@Singleton
class RegistraCertificateStore @Inject constructor(private val store: AppSettings) {

    suspend fun storedFingerprint(host: String): String? {
        if (host.isBlank()) return null
        return store.read(RegistraSettingsRegistry.SECTION_ID, RegistraSettingsRegistry.certValue(host))
    }

    suspend fun storeFingerprint(host: String, fingerprint: String): Boolean {
        if (host.isBlank() || fingerprint.isBlank()) return false
        return store.write(RegistraSettingsRegistry.SECTION_ID, RegistraSettingsRegistry.certValue(host), fingerprint)
    }
}
