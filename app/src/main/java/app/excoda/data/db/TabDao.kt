package app.excoda.data.db

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface TabDao {
    @Query("SELECT * FROM tabs ORDER BY position, createdAt, id")
    fun observeTabs(): Flow<List<TabEntity>>

    @Query("SELECT * FROM tabs WHERE id = :tabId")
    suspend fun getTab(tabId: Long): TabEntity?

    @Query("SELECT * FROM tabs")
    suspend fun readAllRows(): List<TabEntity>

    @Query("DELETE FROM tabs")
    suspend fun deleteAllRows()

    @Insert
    suspend fun insertTab(tab: TabEntity): Long

    @Query("UPDATE tabs SET name = :name WHERE id = :tabId")
    suspend fun renameTab(tabId: Long, name: String)

    @Query("DELETE FROM tabs WHERE id = :tabId")
    suspend fun deleteTab(tabId: Long)

    @Query("UPDATE tabs SET position = :position WHERE id = :tabId")
    suspend fun updatePosition(tabId: Long, position: Int)

    @Query("SELECT COALESCE(MAX(position), -1) FROM tabs")
    suspend fun maxPosition(): Int
}
