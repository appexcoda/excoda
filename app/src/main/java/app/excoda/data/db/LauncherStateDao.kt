package app.excoda.data.db

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query

internal object SingletonId {
    const val VALUE = 0
}

internal object TabExists {
    const val CLAUSE = "WHERE EXISTS (SELECT 1 FROM tabs WHERE id = :tabId) "
}

@Dao
interface LauncherStateDao {
    @Query("SELECT * FROM launcher_state WHERE id = :singletonId")
    suspend fun read(singletonId: Int = SingletonId.VALUE): LauncherStateEntity?

    @Query("SELECT * FROM tab_state")
    suspend fun readAllTabStates(): List<TabStateEntity>

    @Insert
    suspend fun insertAllTabStates(rows: List<TabStateEntity>)

    @Query(
        "INSERT OR REPLACE INTO launcher_state (id, selectedTabId, tabRowFirstIndex, tabRowFirstOffset) " +
            "VALUES (:singletonId, :selectedTabId, :tabRowFirstIndex, :tabRowFirstOffset)",
    )
    suspend fun upsert(
        singletonId: Int = SingletonId.VALUE,
        selectedTabId: Long?,
        tabRowFirstIndex: Int,
        tabRowFirstOffset: Int,
    )

    @Query("SELECT * FROM tab_state WHERE tabId IN (:tabIds)")
    suspend fun readTabStatesChunk(tabIds: List<Long>): List<TabStateEntity>

    suspend fun readTabStates(tabIds: List<Long>): List<TabStateEntity> =
        tabIds.chunked(SqlInChunk.SIZE).flatMap { chunk -> readTabStatesChunk(chunk) }

    @Query(
        "INSERT OR IGNORE INTO tab_state (tabId, lastOpenedScoreId, firstVisibleIndex, firstVisibleOffset) " +
            "SELECT :tabId, NULL, :firstVisibleIndex, :firstVisibleOffset ${TabExists.CLAUSE}",
    )
    suspend fun insertTabStateIfAbsent(tabId: Long, firstVisibleIndex: Int, firstVisibleOffset: Int)

    @Query(
        "UPDATE tab_state SET firstVisibleIndex = :firstVisibleIndex, firstVisibleOffset = :firstVisibleOffset " +
            "WHERE tabId = :tabId",
    )
    suspend fun updateTabStatePosition(tabId: Long, firstVisibleIndex: Int, firstVisibleOffset: Int)

    suspend fun upsertTabPosition(tabId: Long, firstVisibleIndex: Int, firstVisibleOffset: Int) {
        insertTabStateIfAbsent(tabId, firstVisibleIndex, firstVisibleOffset)
        updateTabStatePosition(tabId, firstVisibleIndex, firstVisibleOffset)
    }

    @Query(
        "INSERT OR IGNORE INTO tab_state (tabId, lastOpenedScoreId, firstVisibleIndex, firstVisibleOffset) " +
            "SELECT :tabId, :lastOpenedScoreId, 0, 0 ${TabExists.CLAUSE}" +
            "AND EXISTS (SELECT 1 FROM scores WHERE id = :lastOpenedScoreId)",
    )
    suspend fun insertTabStateWithScoreIfAbsent(tabId: Long, lastOpenedScoreId: Long)

    @Query(
        "UPDATE tab_state SET lastOpenedScoreId = :lastOpenedScoreId " +
            "WHERE tabId = :tabId AND EXISTS (SELECT 1 FROM scores WHERE id = :lastOpenedScoreId)",
    )
    suspend fun updateTabStateLastOpened(tabId: Long, lastOpenedScoreId: Long)

    suspend fun upsertLastOpened(tabId: Long, lastOpenedScoreId: Long) {
        insertTabStateWithScoreIfAbsent(tabId, lastOpenedScoreId)
        updateTabStateLastOpened(tabId, lastOpenedScoreId)
    }

    @Query("DELETE FROM launcher_state")
    suspend fun clearLauncherState()

    @Query("DELETE FROM tab_state")
    suspend fun clearTabStates()
}
