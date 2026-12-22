package app.excoda.data.db

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ScoreDao {
    @Query("SELECT * FROM scores WHERE tabId = :tabId ORDER BY position, id")
    fun observeScores(tabId: Long): Flow<List<ScoreEntity>>

    @Query("SELECT * FROM scores ORDER BY tabId, position, id")
    fun observeAllScores(): Flow<List<ScoreEntity>>

    @Query("SELECT * FROM scores")
    suspend fun readAllRows(): List<ScoreEntity>

    @Query("DELETE FROM scores")
    suspend fun deleteAllRows()

    @Query("SELECT * FROM scores WHERE tabId = :tabId ORDER BY position, id")
    suspend fun scoresInTab(tabId: Long): List<ScoreEntity>

    @Query("SELECT * FROM scores WHERE id IN (:ids) ORDER BY position, id")
    suspend fun getScoresByIdsChunk(ids: List<Long>): List<ScoreEntity>

    suspend fun getScoresByIds(ids: List<Long>): List<ScoreEntity> =
        ids.chunked(SqlInChunk.SIZE).flatMap { chunk -> getScoresByIdsChunk(chunk) }

    @Query("DELETE FROM scores WHERE id IN (:ids)")
    suspend fun deleteScoresByIdsChunk(ids: List<Long>)

    suspend fun deleteScoresByIds(ids: List<Long>) {
        ids.chunked(SqlInChunk.SIZE).forEach { chunk -> deleteScoresByIdsChunk(chunk) }
    }

    @Query("SELECT DISTINCT fileUri FROM scores")
    suspend fun selectAllUris(): List<String>

    @Insert
    suspend fun insertScores(scores: List<ScoreEntity>)

    @Query("UPDATE scores SET position = :position WHERE id = :scoreId")
    suspend fun updatePosition(scoreId: Long, position: Int)

    @Query("SELECT DISTINCT fileUri FROM scores WHERE tabId = :tabId")
    suspend fun urisInTab(tabId: Long): List<String>

    @Query("SELECT fileUri FROM scores WHERE tabId != :tabId")
    suspend fun urisOutsideTab(tabId: Long): List<String>

    @Query("SELECT COALESCE(MAX(position), -1) FROM scores WHERE tabId = :tabId")
    suspend fun maxPosition(tabId: Long): Int

    @Query("UPDATE scores SET fileUri = :newUri, name = :name, extension = :extension WHERE fileUri = :oldUri")
    suspend fun repointUri(oldUri: String, newUri: String, name: String, extension: String?)
}
