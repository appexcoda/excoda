package app.excoda.data.db

import androidx.room3.Dao
import androidx.room3.Query

@Dao
interface AppSettingDao {
    @Query("SELECT settingValue FROM app_settings WHERE settingKey = :key")
    suspend fun readValue(key: String): String?

    @Query("SELECT * FROM app_settings")
    suspend fun readAllRows(): List<AppSettingEntity>

    @Query("SELECT settingKey, settingValue FROM app_settings WHERE settingKey LIKE :prefix || '%'")
    suspend fun readAllWithPrefix(prefix: String): List<AppSettingEntity>

    @Query("INSERT OR REPLACE INTO app_settings (settingKey, settingValue) VALUES (:key, :value)")
    suspend fun upsert(key: String, value: String)

    @Query("DELETE FROM app_settings")
    suspend fun deleteAll()
}
