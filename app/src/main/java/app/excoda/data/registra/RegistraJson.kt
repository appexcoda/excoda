package app.excoda.data.registra

import kotlinx.serialization.json.Json

val registraJson: Json = Json { ignoreUnknownKeys = true }

private val registraQrJson: Json = Json {
    ignoreUnknownKeys = true
    isLenient = true
}

fun decodeRegistraQrData(raw: String): RegistraQrData? {
    if (raw.isBlank()) return null
    return runCatching { registraQrJson.decodeFromString<RegistraQrData>(raw) }.getOrNull()
        ?.takeIf { it.url.isNotBlank() && it.key.isNotBlank() }
}

internal fun parseErrorMessage(body: String?): String? {
    val trimmed = body?.takeIf { it.isNotBlank() } ?: return null
    return runCatching { registraJson.decodeFromString<ErrorResponse>(trimmed) }.getOrNull()?.error
}

internal fun parseConflictResponse(body: String?): ConflictResponse? {
    val trimmed = body?.takeIf { it.isNotBlank() } ?: return null
    return runCatching { registraJson.decodeFromString<ConflictResponse>(trimmed) }.getOrNull()
}
