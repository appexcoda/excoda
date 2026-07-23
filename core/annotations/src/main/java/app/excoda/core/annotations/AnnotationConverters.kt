package app.excoda.core.annotations

import androidx.room.TypeConverter
import kotlinx.serialization.json.Json

class AnnotationConverters {
    @TypeConverter
    fun fromFloatList(value: List<Float>): String {
        return Json.encodeToString(value)
    }

    @TypeConverter
    fun toFloatList(value: String): List<Float> {
        return Json.decodeFromString(value)
    }

    @TypeConverter
    fun fromIntList(value: List<Int>): String {
        return Json.encodeToString(value)
    }

    @TypeConverter
    fun toIntList(value: String): List<Int> {
        return Json.decodeFromString(value)
    }
}