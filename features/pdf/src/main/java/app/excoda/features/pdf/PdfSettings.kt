package app.excoda.features.pdf

import app.excoda.core.logging.LxLog
import app.excoda.core.settings.ModuleSettings
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private val json = Json {
    encodeDefaults = true
    ignoreUnknownKeys = true
}

@Serializable
data class PdfSettings(
    override val schemaVersion: Int = 1,
    val lastPage: Int = 0,
    val zoomMode: String = ZoomMode.FitPage.name,
    val manualScale: Float? = null,
    val lastOrientation: Int = 0
) : ModuleSettings {
    override fun toJson(): String = json.encodeToString(this)

    companion object {
        val DEFAULT = PdfSettings()
        const val MODULE_NAME = "NativePdf"

        fun fromJson(jsonString: String): PdfSettings {
            return try {
                json.decodeFromString(jsonString)
            } catch (e: Exception) {
                LxLog.d("PdfSettings", "Failed to parse PdfSettings from JSON: $jsonString", e)
                DEFAULT
            }
        }
    }
}
