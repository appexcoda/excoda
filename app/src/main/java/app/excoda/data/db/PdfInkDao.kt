package app.excoda.data.db

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface PdfInkDao {
    @Query("SELECT * FROM pdf_ink WHERE fileUri = :fileUri ORDER BY createdAt, id")
    fun observeAll(fileUri: String): Flow<List<PdfInkEntity>>

    @Query("SELECT * FROM pdf_ink WHERE fileUri = :fileUri ORDER BY createdAt, id")
    suspend fun readAll(fileUri: String): List<PdfInkEntity>

    @Query("SELECT * FROM pdf_ink")
    suspend fun readAllRows(): List<PdfInkEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllRows(rows: List<PdfInkEntity>)

    @Query("DELETE FROM pdf_ink")
    suspend fun deleteAllRows()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(row: PdfInkEntity)

    @Query("DELETE FROM pdf_ink WHERE fileUri = :fileUri AND id = :id")
    suspend fun delete(fileUri: String, id: String)

    @Query("DELETE FROM pdf_ink WHERE fileUri = :fileUri AND page IN (:pages)")
    suspend fun deletePagesChunk(fileUri: String, pages: List<Int>)

    suspend fun deletePages(fileUri: String, pages: List<Int>) {
        pages.chunked(SqlInChunk.SIZE).forEach { chunk -> deletePagesChunk(fileUri, chunk) }
    }

    @Query("DELETE FROM pdf_ink WHERE fileUri = :fileUri")
    suspend fun deleteAll(fileUri: String)

    @Query("DELETE FROM pdf_ink WHERE fileUri IN (:fileUris)")
    suspend fun deleteForUrisChunk(fileUris: List<String>)

    suspend fun deleteForUris(fileUris: List<String>) {
        fileUris.chunked(SqlInChunk.SIZE).forEach { chunk -> deleteForUrisChunk(chunk) }
    }

    @Query("SELECT DISTINCT fileUri FROM pdf_ink")
    suspend fun readAllUris(): List<String>
}
