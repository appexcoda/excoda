package app.excoda.data.db

import androidx.room3.Entity
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "reader_file_settings", primaryKeys = ["fileUri", "settingKey"])
data class ReaderFileSettingEntity(val fileUri: String, val settingKey: String, val settingValue: String)
