package app.excoda.legacy

import app.excoda.data.registra.RegistraSettingsRegistry
import app.excoda.data.settings.BooleanCodec
import app.excoda.data.settings.StringCodec
import app.excoda.data.settings.diffValues
import app.excoda.data.sync.SyncSettingsRegistry
import app.excoda.ui.gestures.DelegateMode
import app.excoda.ui.gestures.FaceGestureType
import app.excoda.ui.gestures.HeadNodPreset
import app.excoda.ui.reader.alphatab.AlphaTabFileSettings
import app.excoda.ui.reader.alphatab.AlphaTabStaveProfile
import app.excoda.ui.reader.alphatab.AlphaTabStyleSettings
import app.excoda.ui.reader.alphatab.AlphaTabTabRhythmMode
import app.excoda.ui.reader.pdf.PdfFileSettings
import app.excoda.ui.settings.gestures.GestureSettingsRegistry
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.net.URI
import java.net.URISyntaxException
import java.security.MessageDigest
import java.util.Locale

@Serializable
data class LegacyFileItem(val id: String, val fileName: String, val uri: String)

@Serializable
data class LegacyTabData(
    val id: String,
    val name: String,
    val files: List<LegacyFileItem> = emptyList(),
    val scrollIndex: Int = 0,
    val scrollOffset: Int = 0,
    val lastOpenedFileId: String? = null,
)

@Serializable
data class LegacyAppState(
    val tabs: List<LegacyTabData> = emptyList(),
    val activeTabId: String = "",
    val tabScrollIndex: Int = 0,
    val tabScrollOffset: Int = 0,
)

@Serializable
data class LegacyAlphaTabModuleSettings(val selectedTrackIndex: Int = 0)

@Serializable
data class LegacyAlphaTabTrackSettings(
    val staveProfile: String = "default",
    val scale: Float = 1.0f,
    val stretch: Float = 1.0f,
    val barsPerRow: Int = -1,
    val isAutomaticBarsPerRow: Boolean = true,
    val tabRhythmMode: String = "automatic",
    val showTempo: Boolean = true,
    val showTuning: Boolean = true,
    val showChordDiagrams: Boolean = true,
    val showChordNames: Boolean = true,
    val showBeatBarre: Boolean = true,
    val showDynamics: Boolean = true,
    val showText: Boolean = true,
    val showPickStroke: Boolean = true,
    val showLyrics: Boolean = true,
)

@Serializable
data class LegacyPdfSettings(val lastPage: Int = 0)

internal object LegacyJson {
    private val json = Json { ignoreUnknownKeys = true }

    fun parseAppState(raw: String): LegacyAppState? = decode(raw)

    fun parseAlphaTabModule(raw: String): LegacyAlphaTabModuleSettings? = decode(raw)

    fun parseAlphaTabTrack(raw: String): LegacyAlphaTabTrackSettings? = decode(raw)

    fun parsePdf(raw: String): LegacyPdfSettings? = decode(raw)

    private inline fun <reified T> decode(raw: String): T? = try {
        json.decodeFromString<T>(raw)
    } catch (_: SerializationException) {
        null
    }
}

internal object LegacyFileId {
    private const val FILE_ID_LENGTH = 16

    fun of(uri: String): String = MessageDigest
        .getInstance("SHA-256")
        .digest(uri.toByteArray())
        .joinToString(separator = "") { String.format(Locale.ROOT, "%02x", it) }
        .take(FILE_ID_LENGTH)
}

internal object LegacyAlphaTabRows {
    fun of(module: LegacyAlphaTabModuleSettings?, track: LegacyAlphaTabTrackSettings?): List<Pair<String, String>> =
        AlphaTabFileSettings.keys.diffValues(AlphaTabStyleSettings(), styleOf(module, track))

    private fun styleOf(
        module: LegacyAlphaTabModuleSettings?,
        track: LegacyAlphaTabTrackSettings?,
    ): AlphaTabStyleSettings {
        val selectedTrackIndex = module?.selectedTrackIndex ?: AlphaTabStyleSettings.FIRST_TRACK
        if (track == null) {
            return AlphaTabStyleSettings(selectedTrackIndex = selectedTrackIndex)
        }
        return AlphaTabStyleSettings(
            scale = track.scale.toDouble(),
            stretch = track.stretch.toDouble(),
            barsPerRow = if (track.isAutomaticBarsPerRow) {
                AlphaTabStyleSettings.AUTOMATIC_BARS_PER_ROW
            } else {
                track.barsPerRow
            },
            staveProfile = track.staveProfile() ?: AlphaTabStaveProfile.DEFAULT,
            tabRhythmMode = track.tabRhythmMode() ?: AlphaTabTabRhythmMode.AUTOMATIC,
            selectedTrackIndex = selectedTrackIndex,
            showTempo = track.showTempo,
            showTuning = track.showTuning,
            showDynamics = track.showDynamics,
            showLyrics = track.showLyrics,
            showText = track.showText,
            showBeatBarre = track.showBeatBarre,
            showPickStroke = track.showPickStroke,
            showChordDiagrams = track.showChordDiagrams,
            showChordNames = track.showChordNames,
        )
    }

    private fun LegacyAlphaTabTrackSettings.staveProfile(): AlphaTabStaveProfile? = when (staveProfile.lowercase()) {
        "default" -> AlphaTabStaveProfile.DEFAULT
        "tabmixed", "tab" -> AlphaTabStaveProfile.TAB
        "scoretab" -> AlphaTabStaveProfile.SCORE_TAB
        "score" -> AlphaTabStaveProfile.SCORE
        else -> null
    }

    private fun LegacyAlphaTabTrackSettings.tabRhythmMode(): AlphaTabTabRhythmMode? = when (tabRhythmMode.lowercase()) {
        "automatic" -> AlphaTabTabRhythmMode.AUTOMATIC
        "showwithbars" -> AlphaTabTabRhythmMode.SHOW_WITH_BARS
        "showwithbeams" -> AlphaTabTabRhythmMode.SHOW_WITH_BEAMS
        "hidden" -> AlphaTabTabRhythmMode.HIDDEN
        else -> null
    }
}

internal object LegacyPdfRows {
    fun of(settings: LegacyPdfSettings): List<Pair<String, String>> = if (settings.lastPage > 0) {
        listOf(PdfFileSettings.lastPage.id to PdfFileSettings.lastPage.codec.encode(settings.lastPage))
    } else {
        emptyList()
    }
}

internal object LegacyGlobalRows {
    private const val FORWARD_GESTURE_KEY = "forward_gesture"
    private const val BACKWARD_GESTURE_KEY = "backward_gesture"
    private const val HEAD_NOD_PRESET_KEY = "head_nod_preset"
    private const val DELEGATE_MODE_KEY = "delegate_mode"
    private const val GESTURE_CONSENT_KEY = "gesture_consent_given"
    private const val AUTO_ENABLE_GESTURES_KEY = "auto_enable_gestures"
    private const val SHOW_CAMERA_PREVIEW_KEY = "show_camera_preview"
    private const val REGISTRA_HOST_KEY = "registra_host"
    private const val REGISTRA_API_KEY = "registra_api_key"
    private const val CERT_KEY_PREFIX = "cert_"

    fun of(raw: Map<String, Any>): List<Pair<String, String>> =
        gestureRows(raw) + registraRows(raw) + certificateRows(raw)

    private fun gestureRows(raw: Map<String, Any>): List<Pair<String, String>> = buildList {
        named(raw.string(FORWARD_GESTURE_KEY), FaceGestureType.entries)?.let {
            add(gestureRow(GestureSettingsRegistry.FORWARD_GESTURE.id, it.name))
        }
        named(raw.string(BACKWARD_GESTURE_KEY), FaceGestureType.entries)?.let {
            add(gestureRow(GestureSettingsRegistry.BACKWARD_GESTURE.id, it.name))
        }
        named(raw.string(HEAD_NOD_PRESET_KEY), HeadNodPreset.entries)?.let {
            add(gestureRow(GestureSettingsRegistry.HEAD_NOD_PRESET.id, it.name))
        }
        named(raw.string(DELEGATE_MODE_KEY), DelegateMode.entries)?.let {
            add(gestureRow(GestureSettingsRegistry.DELEGATE_MODE.id, it.name))
        }
        raw.boolean(GESTURE_CONSENT_KEY)?.let { consent ->
            add(gestureRow(GestureSettingsRegistry.GESTURE_CONSENT_GIVEN.id, BooleanCodec.encode(consent)))
        }
        raw.boolean(AUTO_ENABLE_GESTURES_KEY)?.let { enabled ->
            add(gestureRow(GestureSettingsRegistry.AUTO_ENABLE_GESTURES.id, BooleanCodec.encode(enabled)))
        }
        raw.boolean(SHOW_CAMERA_PREVIEW_KEY)?.let { visible ->
            add(gestureRow(GestureSettingsRegistry.SHOW_CAMERA_PREVIEW.id, BooleanCodec.encode(visible)))
        }
    }

    private fun registraRows(raw: Map<String, Any>): List<Pair<String, String>> = buildList {
        raw.string(REGISTRA_HOST_KEY)?.let { host ->
            add(registraRow(RegistraSettingsRegistry.HOST.id, host))
        }
        raw.string(REGISTRA_API_KEY)?.let { apiKey ->
            add(registraRow(RegistraSettingsRegistry.API_KEY.id, apiKey))
        }
    }

    private fun certificateRows(raw: Map<String, Any>): List<Pair<String, String>> = buildList {
        val host = raw.string(REGISTRA_HOST_KEY) ?: return@buildList
        val fingerprint = raw.string(legacyCertKey(host)) ?: return@buildList
        val normalized = RegistraSettingsRegistry.normalizedHost(host)
        add(
            "${RegistraSettingsRegistry.SECTION_ID}.${RegistraSettingsRegistry.certValue(normalized).id}" to
                StringCodec.encode(fingerprint),
        )
    }

    private fun legacyCertKey(host: String): String {
        val trimmed = host.trim()
        val bareHost = try {
            val withScheme = if (trimmed.contains("://")) trimmed else "https://$trimmed"
            URI(withScheme).host
        } catch (_: URISyntaxException) {
            null
        } ?: trimmed
        return CERT_KEY_PREFIX + bareHost.replace(":", "_")
    }

    private inline fun <reified E : Enum<E>> named(value: String?, entries: List<E>): E? =
        value?.let { candidate -> entries.firstOrNull { it.name == candidate } }

    private fun gestureRow(valueId: String, encoded: String): Pair<String, String> =
        "${GestureSettingsRegistry.SECTION_ID}.$valueId" to encoded

    private fun registraRow(valueId: String, value: String): Pair<String, String> =
        "${RegistraSettingsRegistry.SECTION_ID}.$valueId" to StringCodec.encode(value)

    private fun Map<String, Any>.string(key: String): String? = this[key] as? String

    private fun Map<String, Any>.boolean(key: String): Boolean? = this[key] as? Boolean
}

internal object LegacySyncRows {
    private const val SYNC_SERVER_KEY = "sync_server_name"
    private const val SYNC_NAME_KEY = "sync_name"
    private const val SYNC_PASSWORD_KEY = "sync_password"
    private const val SYNC_REMOTE_FOLDER_KEY = "sync_remote_folder"
    private const val SYNC_LOCAL_FOLDER_KEY = "sync_local_folder"

    fun of(raw: Map<String, Any>): List<Pair<String, String>> = buildList {
        raw.string(SYNC_SERVER_KEY)?.let { add(syncRow(SyncSettingsRegistry.SERVER.id, it)) }
        raw.string(SYNC_NAME_KEY)?.let { add(syncRow(SyncSettingsRegistry.USERNAME.id, it)) }
        raw.string(SYNC_PASSWORD_KEY)?.let { add(syncRow(SyncSettingsRegistry.PASSWORD.id, it)) }
        raw.string(SYNC_REMOTE_FOLDER_KEY)?.let { add(syncRow(SyncSettingsRegistry.REMOTE_FOLDER.id, it)) }
        raw.string(SYNC_LOCAL_FOLDER_KEY)?.let { add(syncRow(SyncSettingsRegistry.LOCAL_FOLDER.id, it)) }
    }

    private fun syncRow(valueId: String, value: String): Pair<String, String> =
        "${SyncSettingsRegistry.SECTION_ID}.$valueId" to StringCodec.encode(value)

    private fun Map<String, Any>.string(key: String): String? = this[key] as? String
}
