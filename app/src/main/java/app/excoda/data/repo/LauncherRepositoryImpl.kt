package app.excoda.data.repo

import androidx.room3.withWriteTransaction
import app.excoda.data.db.ExcodaDatabase
import app.excoda.data.db.ScoreEntity
import app.excoda.data.db.TabEntity
import app.excoda.data.files.UriPermissionReleaser
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class LauncherRepositoryImpl @Inject constructor(
    private val database: ExcodaDatabase,
    private val uriPermissionReleaser: UriPermissionReleaser,
) : LauncherRepository {
    override fun observeTabs(): Flow<List<Tab>> = database.tabDao().observeTabs().map { tabs ->
        tabs.map { Tab(id = it.id, name = it.name) }
    }

    override fun observeScores(tabId: Long): Flow<List<ScoreCard>> =
        database.scoreDao().observeScores(tabId).map { scores ->
            scores.map { it.toCard() }
        }

    override fun observeScoresByTab(): Flow<Map<Long, List<ScoreCard>>> =
        database.scoreDao().observeAllScores().map { scores ->
            scores.groupBy(ScoreEntity::tabId) { it.toCard() }
        }

    override suspend fun allScoreUris(): Set<String> = database.scoreDao().selectAllUris().toSet()

    override suspend fun addTab(name: String): Long = database.withWriteTransaction {
        database.tabDao().insertTab(
            TabEntity(
                name = name,
                position = database.tabDao().maxPosition() + 1,
                createdAt = System.currentTimeMillis(),
            ),
        )
    }

    override suspend fun renameTab(tabId: Long, name: String) {
        database.tabDao().renameTab(tabId, name)
    }

    override suspend fun removeTab(tabId: Long) {
        val orphaned = database.withWriteTransaction {
            val removed = database.scoreDao().urisInTab(tabId)
            database.tabDao().deleteTab(tabId)
            val stillReferenced = database.scoreDao().urisOutsideTab(tabId).toSet()
            val orphans = removed.filterNot { it in stillReferenced }
            database.readerFileSettingDao().deleteForUris(orphans)
            database.pdfInkDao().deleteForUris(orphans)
            database.alphaTabInkDao().deleteForUris(orphans)
            database.pdfTextNoteDao().deleteForUris(orphans)
            database.pdfPageCropDao().deleteForUris(orphans)
            orphans
        }
        uriPermissionReleaser.release(orphaned)
    }

    override suspend fun copyTab(tabId: Long, name: String): Long = database.withWriteTransaction {
        requireNotNull(database.tabDao().getTab(tabId))
        val newId = database.tabDao().insertTab(
            TabEntity(
                name = name,
                position = database.tabDao().maxPosition() + 1,
                createdAt = System.currentTimeMillis(),
            ),
        )
        database.scoreDao().insertScores(
            database.scoreDao().scoresInTab(tabId).map { score ->
                score.copy(id = 0, tabId = newId)
            },
        )
        newId
    }

    override suspend fun reorderTabs(orderedIds: List<Long>) {
        database.withWriteTransaction {
            orderedIds.forEachIndexed { index, id -> database.tabDao().updatePosition(id, index) }
        }
    }

    override suspend fun reorderScores(tabId: Long, orderedIds: List<Long>) {
        database.withWriteTransaction {
            val owned = database.rowsOwnedBy(orderedIds, tabId).mapTo(mutableSetOf()) { it.id }
            orderedIds.forEachIndexed { index, id ->
                if (id in owned) database.scoreDao().updatePosition(id, index)
            }
        }
    }

    override suspend fun addScores(tabId: Long, scores: List<NewScore>) {
        database.withWriteTransaction {
            val start = database.scoreDao().maxPosition(tabId) + 1
            database.scoreDao().insertScores(
                scores.mapIndexed { index, score ->
                    ScoreEntity(
                        tabId = tabId,
                        name = score.name,
                        extension = score.extension,
                        fileUri = score.fileUri,
                        position = start + index,
                    )
                },
            )
        }
    }

    override suspend fun moveScores(fromTabId: Long, scoreIds: List<Long>, toTabId: Long) {
        transferScores(fromTabId, scoreIds, toTabId, dropSourceRows = true)
    }

    override suspend fun copyScores(fromTabId: Long, scoreIds: List<Long>, toTabId: Long) {
        transferScores(fromTabId, scoreIds, toTabId, dropSourceRows = false)
    }

    override suspend fun removeScores(tabId: Long, scoreIds: List<Long>) {
        val orphaned = database.withWriteTransaction {
            val removed = database.rowsOwnedBy(scoreIds, tabId)
            val removedUris = removed.map { it.fileUri }.distinct()
            database.scoreDao().deleteScoresByIds(removed.map { it.id })
            val stillReferenced = database.scoreDao().selectAllUris().toSet()
            val orphaned = removedUris.filterNot { it in stillReferenced }
            database.readerFileSettingDao().deleteForUris(orphaned)
            database.pdfInkDao().deleteForUris(orphaned)
            database.alphaTabInkDao().deleteForUris(orphaned)
            database.pdfTextNoteDao().deleteForUris(orphaned)
            database.pdfPageCropDao().deleteForUris(orphaned)
            orphaned
        }
        uriPermissionReleaser.release(orphaned)
    }

    override suspend fun repointScoreUri(oldUri: String, newUri: String, name: String, extension: String?) {
        if (oldUri == newUri) return
        database.withWriteTransaction {
            database.scoreDao().repointUri(oldUri, newUri, name, extension)
            val rows = database.readerFileSettingDao().readAll(oldUri)
            rows.forEach { row ->
                database.readerFileSettingDao().upsertGated(newUri, row.settingKey, row.settingValue)
            }
            database.readerFileSettingDao().deleteForUris(listOf(oldUri))
            database.pdfInkDao().readAll(oldUri).forEach { row ->
                database.pdfInkDao().insert(row.copy(fileUri = newUri))
            }
            database.pdfInkDao().deleteForUris(listOf(oldUri))
            database.alphaTabInkDao().readAll(oldUri).forEach { row ->
                database.alphaTabInkDao().insert(row.copy(fileUri = newUri))
            }
            database.alphaTabInkDao().deleteForUris(listOf(oldUri))
            database.pdfTextNoteDao().readAll(oldUri).forEach { row ->
                database.pdfTextNoteDao().insert(row.copy(fileUri = newUri))
            }
            database.pdfTextNoteDao().deleteForUris(listOf(oldUri))
            database.pdfPageCropDao().readAll(oldUri).forEach { row ->
                database.pdfPageCropDao().insert(listOf(row.copy(fileUri = newUri)))
            }
            database.pdfPageCropDao().deleteForUris(listOf(oldUri))
        }
        uriPermissionReleaser.release(listOf(oldUri))
    }

    private suspend fun transferScores(fromTabId: Long, scoreIds: List<Long>, toTabId: Long, dropSourceRows: Boolean) {
        database.withWriteTransaction {
            val rows = database.rowsOwnedBy(scoreIds, fromTabId)
            if (rows.isEmpty()) return@withWriteTransaction
            val start = database.scoreDao().maxPosition(toTabId) + 1
            database.scoreDao().insertScores(
                rows.mapIndexed { index, score -> score.relocatedTo(toTabId, start + index) },
            )
            if (dropSourceRows) database.scoreDao().deleteScoresByIds(rows.map { it.id })
        }
    }

    private suspend fun ExcodaDatabase.rowsOwnedBy(scoreIds: List<Long>, tabId: Long): List<ScoreEntity> {
        val rows = scoreDao().getScoresByIds(scoreIds).associateBy { it.id }
        return scoreIds.mapNotNull { rows[it] }.filter { it.tabId == tabId }
    }

    private fun ScoreEntity.relocatedTo(tabId: Long, position: Int) = copy(id = 0, tabId = tabId, position = position)

    private fun ScoreEntity.toCard(): ScoreCard =
        ScoreCard(id = id, name = name, extension = extension, fileUri = fileUri)
}
