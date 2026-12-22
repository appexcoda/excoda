package app.excoda.data.db

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query

@Dao
interface PdfPageCropDao {
    @Query("SELECT * FROM pdf_page_crop WHERE fileUri = :fileUri ORDER BY page")
    suspend fun readAll(fileUri: String): List<PdfPageCropEntity>

    @Query("SELECT * FROM pdf_page_crop")
    suspend fun readAllRows(): List<PdfPageCropEntity>

    @Query("DELETE FROM pdf_page_crop")
    suspend fun deleteAllRows()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(rows: List<PdfPageCropEntity>)

    @Query("DELETE FROM pdf_page_crop WHERE fileUri = :fileUri")
    suspend fun deleteAll(fileUri: String): Int

    @Query("DELETE FROM pdf_page_crop WHERE fileUri IN (:fileUris)")
    suspend fun deleteForUrisChunk(fileUris: List<String>)

    suspend fun deleteForUris(fileUris: List<String>) {
        fileUris.chunked(SqlInChunk.SIZE).forEach { chunk -> deleteForUrisChunk(chunk) }
    }

    @Query("SELECT DISTINCT fileUri FROM pdf_page_crop")
    suspend fun readAllUris(): List<String>
}
