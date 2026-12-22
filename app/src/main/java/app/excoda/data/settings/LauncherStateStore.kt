package app.excoda.data.settings

import android.util.Log
import androidx.room3.withWriteTransaction
import app.excoda.data.db.ExcodaDatabase
import app.excoda.data.db.LauncherStateEntity
import app.excoda.data.db.TabStateEntity
import kotlinx.coroutines.CancellationException
import javax.inject.Inject

class LauncherStateStore @Inject constructor(private val database: ExcodaDatabase) {
    private val dao get() = database.launcherStateDao()

    suspend fun readLauncherState(): LauncherViewportState? =
        guard("readLauncherState") { dao.read()?.let(::toViewport) }

    suspend fun readTabStates(tabIds: List<Long>): Map<Long, TabViewportState>? {
        if (tabIds.isEmpty()) return emptyMap()
        return guard("readTabStates") {
            dao.readTabStates(tabIds).associate { it.tabId to toTabViewport(it) }
        }
    }

    suspend fun writeSelectedTab(selectedTabId: Long?) {
        guard("writeSelectedTab") {
            database.withWriteTransaction {
                val existing = dao.read()
                dao.upsert(
                    selectedTabId = selectedTabId,
                    tabRowFirstIndex = existing?.tabRowFirstIndex ?: 0,
                    tabRowFirstOffset = existing?.tabRowFirstOffset ?: 0,
                )
            }
        }
    }

    suspend fun writeTabRowPosition(firstIndex: Int, firstOffset: Int) {
        guard("writeTabRowPosition") {
            database.withWriteTransaction {
                dao.upsert(
                    selectedTabId = dao.read()?.selectedTabId,
                    tabRowFirstIndex = firstIndex,
                    tabRowFirstOffset = firstOffset,
                )
            }
        }
    }

    suspend fun writeTabPosition(tabId: Long, firstIndex: Int, firstOffset: Int) {
        guard("writeTabPosition") {
            database.withWriteTransaction { dao.upsertTabPosition(tabId, firstIndex, firstOffset) }
        }
    }

    suspend fun writeLastOpened(tabId: Long, scoreId: Long) {
        guard("writeLastOpened") {
            database.withWriteTransaction { dao.upsertLastOpened(tabId, scoreId) }
        }
    }

    private fun toViewport(entity: LauncherStateEntity) = LauncherViewportState(
        selectedTabId = entity.selectedTabId,
        tabRowFirstIndex = entity.tabRowFirstIndex,
        tabRowFirstOffset = entity.tabRowFirstOffset,
    )

    private fun toTabViewport(entity: TabStateEntity) = TabViewportState(
        lastOpenedScoreId = entity.lastOpenedScoreId,
        firstVisibleIndex = entity.firstVisibleIndex,
        firstVisibleOffset = entity.firstVisibleOffset,
    )

    private suspend fun <T> guard(operation: String, block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (expected: Exception) {
        Log.w(TAG, "$operation failed", expected)
        null
    }

    private companion object {
        const val TAG = "LauncherStateStore"
    }
}
