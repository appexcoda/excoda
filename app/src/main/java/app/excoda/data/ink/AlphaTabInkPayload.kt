package app.excoda.data.ink

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
internal data class AlphaTabInkPoints(val bars: List<Int>, val beats: List<Int>, val points: List<Float>)

internal object AlphaTabInkPayload {
    fun encode(points: AlphaTabInkPoints): String = Json.encodeToString(points)

    fun decode(raw: String): AlphaTabInkPoints? = try {
        val decoded = Json.decodeFromString<AlphaTabInkPoints>(raw)
        if (isConsistent(decoded.bars, decoded.beats, decoded.points)) decoded else null
    } catch (expected: Exception) {
        null
    }

    fun isConsistent(bars: List<Int>, beats: List<Int>, points: List<Float>): Boolean =
        beats.isNotEmpty() && bars.size == beats.size && points.size == beats.size * 2
}
