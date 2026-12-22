package app.excoda.data.db

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query

@Dao
interface ReaderFileSettingDao {
    @Query("SELECT * FROM reader_file_settings WHERE fileUri = :fileUri")
    suspend fun readAll(fileUri: String): List<ReaderFileSettingEntity>

    @Query("SELECT * FROM reader_file_settings")
    suspend fun readAllRows(): List<ReaderFileSettingEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllRows(rows: List<ReaderFileSettingEntity>)

    @Query("DELETE FROM reader_file_settings")
    suspend fun deleteAllRows()

    @Query("SELECT settingValue FROM reader_file_settings WHERE fileUri = :fileUri AND settingKey = :settingKey")
    suspend fun readValue(fileUri: String, settingKey: String): String?

    @Query(
        "INSERT OR REPLACE INTO reader_file_settings (fileUri, settingKey, settingValue) " +
            "SELECT :fileUri, :settingKey, :settingValue " +
            "WHERE EXISTS (SELECT 1 FROM scores WHERE fileUri = :fileUri)",
    )
    suspend fun upsertGated(fileUri: String, settingKey: String, settingValue: String)

    @Query("DELETE FROM reader_file_settings WHERE fileUri IN (:fileUris)")
    suspend fun deleteForUrisChunk(fileUris: List<String>)

    suspend fun deleteForUris(fileUris: List<String>) {
        fileUris.chunked(SqlInChunk.SIZE).forEach { chunk -> deleteForUrisChunk(chunk) }
    }

    @Query("SELECT DISTINCT fileUri FROM reader_file_settings")
    suspend fun readAllUris(): List<String>
}
