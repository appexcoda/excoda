package app.excoda.data.db

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AlphaTabInkDao {
    @Query("SELECT * FROM alphatab_ink WHERE fileUri = :fileUri ORDER BY createdAt, id")
    fun observeAll(fileUri: String): Flow<List<AlphaTabInkEntity>>

    @Query("SELECT * FROM alphatab_ink WHERE fileUri = :fileUri ORDER BY createdAt, id")
    suspend fun readAll(fileUri: String): List<AlphaTabInkEntity>

    @Query("SELECT * FROM alphatab_ink")
    suspend fun readAllRows(): List<AlphaTabInkEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllRows(rows: List<AlphaTabInkEntity>)

    @Query("DELETE FROM alphatab_ink")
    suspend fun deleteAllRows()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(row: AlphaTabInkEntity)

    @Query("DELETE FROM alphatab_ink WHERE fileUri = :fileUri AND id = :id")
    suspend fun delete(fileUri: String, id: String)

    @Query("DELETE FROM alphatab_ink WHERE fileUri = :fileUri AND id IN (:ids)")
    suspend fun deleteIdsChunk(fileUri: String, ids: List<String>)

    suspend fun deleteIds(fileUri: String, ids: List<String>) {
        ids.chunked(SqlInChunk.SIZE).forEach { chunk -> deleteIdsChunk(fileUri, chunk) }
    }

    @Query("DELETE FROM alphatab_ink WHERE fileUri = :fileUri")
    suspend fun deleteAll(fileUri: String)

    @Query("DELETE FROM alphatab_ink WHERE fileUri IN (:fileUris)")
    suspend fun deleteForUrisChunk(fileUris: List<String>)

    suspend fun deleteForUris(fileUris: List<String>) {
        fileUris.chunked(SqlInChunk.SIZE).forEach { chunk -> deleteForUrisChunk(chunk) }
    }

    @Query("SELECT DISTINCT fileUri FROM alphatab_ink")
    suspend fun readAllUris(): List<String>
}
