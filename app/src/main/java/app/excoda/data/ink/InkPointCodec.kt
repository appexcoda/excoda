package app.excoda.data.ink

import kotlinx.serialization.json.Json

object InkPointCodec {
    fun encode(points: List<Float>): String = Json.encodeToString(points)

    fun decode(raw: String): List<Float>? = try {
        Json.decodeFromString<List<Float>>(raw)
    } catch (expected: Exception) {
        null
    }
}
