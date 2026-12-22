package app.excoda.data.repo

import kotlinx.coroutines.flow.Flow

data class Tab(val id: Long, val name: String)

data class ScoreCard(val id: Long, val name: String, val extension: String?, val fileUri: String)

data class NewScore(val name: String, val extension: String?, val fileUri: String)

interface LauncherRepository {
    fun observeTabs(): Flow<List<Tab>>
    fun observeScores(tabId: Long): Flow<List<ScoreCard>>
    fun observeScoresByTab(): Flow<Map<Long, List<ScoreCard>>>
    suspend fun allScoreUris(): Set<String>
    suspend fun addTab(name: String): Long
    suspend fun renameTab(tabId: Long, name: String)
    suspend fun removeTab(tabId: Long)
    suspend fun copyTab(tabId: Long, name: String): Long
    suspend fun reorderTabs(orderedIds: List<Long>)
    suspend fun reorderScores(tabId: Long, orderedIds: List<Long>)
    suspend fun addScores(tabId: Long, scores: List<NewScore>)
    suspend fun moveScores(fromTabId: Long, scoreIds: List<Long>, toTabId: Long)
    suspend fun copyScores(fromTabId: Long, scoreIds: List<Long>, toTabId: Long)
    suspend fun removeScores(tabId: Long, scoreIds: List<Long>)
    suspend fun repointScoreUri(oldUri: String, newUri: String, name: String, extension: String?)
}
