package app.excoda.features.alphatab

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AlphaTabAnnotationDao {
    @Query("SELECT * FROM alphatab_annotations WHERE documentId = :documentId")
    fun getAnnotations(documentId: String): Flow<List<AlphaTabAnnotationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAnnotation(annotation: AlphaTabAnnotationEntity)

    @Query("DELETE FROM alphatab_annotations WHERE id IN (:ids)")
    suspend fun deleteAnnotations(ids: List<String>)

    @Query("DELETE FROM alphatab_annotations WHERE documentId = :documentId")
    suspend fun clearAnnotations(documentId: String)
}
