package app.excoda.data.db

import androidx.room3.Entity
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "app_settings", primaryKeys = ["settingKey"])
data class AppSettingEntity(val settingKey: String, val settingValue: String)
