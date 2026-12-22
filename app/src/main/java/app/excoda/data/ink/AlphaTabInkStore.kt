package app.excoda.data.ink

import android.net.Uri
import android.util.Log
import androidx.room3.withWriteTransaction
import app.excoda.data.db.AlphaTabInkEntity
import app.excoda.data.db.ExcodaDatabase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class AlphaTabInkStore @Inject constructor(private val database: ExcodaDatabase) {
    private val dao get() = database.alphaTabInkDao()

    fun strokes(uri: Uri): Flow<List<AlphaTabInkStroke>> = dao.observeAll(uri.toString())
        .map { rows -> rows.mapNotNull { it.toStrokeOrNull() } }
        .flowOn(Dispatchers.Default)

    suspend fun add(uri: Uri, stroke: AlphaTabInkStroke): Boolean {
        if (!AlphaTabInkPayload.isConsistent(stroke.pointBars, stroke.pointBeats, stroke.points)) {
            Log.w(TAG, "refused a stroke whose point lists do not agree")
            return false
        }
        val written = guard("add") { dao.insert(stroke.toEntity(uri.toString())) }
        return written != null
    }

    suspend fun remove(uri: Uri, id: String): Boolean = guard("remove") { dao.delete(uri.toString(), id) } != null

    suspend fun removeIds(uri: Uri, ids: List<String>): Boolean {
        if (ids.isEmpty()) return true
        return guard("removeIds") {
            database.withWriteTransaction { dao.deleteIds(uri.toString(), ids) }
        } != null
    }

    suspend fun clearAll(uri: Uri): Boolean = guard("clearAll") { dao.deleteAll(uri.toString()) } != null

    private suspend fun <T> guard(operation: String, block: suspend () -> T): T? = try {
        block()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (expected: Exception) {
        Log.w(TAG, "$operation failed", expected)
        null
    }

    private fun AlphaTabInkEntity.toStrokeOrNull(): AlphaTabInkStroke? {
        val decoded = AlphaTabInkPayload.decode(payload)
        return if (decoded == null) {
            Log.w(TAG, "unreadable points on stroke $id")
            null
        } else if (width < 0f || !width.isFinite()) {
            Log.w(TAG, "unusable width $width on stroke $id")
            null
        } else {
            AlphaTabInkStroke(
                id = id,
                anchorStaffIndex = anchorStaffIndex,
                anchorStaffId = anchorStaffId,
                pointBars = decoded.bars,
                pointBeats = decoded.beats,
                points = decoded.points,
                width = width,
                colorArgb = colorArgb,
                alpha = alpha,
                createdAt = createdAt,
            )
        }
    }

    private fun AlphaTabInkStroke.toEntity(fileUri: String) = AlphaTabInkEntity(
        fileUri = fileUri,
        id = id,
        anchorStaffIndex = anchorStaffIndex,
        anchorStaffId = anchorStaffId,
        payload = AlphaTabInkPayload.encode(
            AlphaTabInkPoints(bars = pointBars, beats = pointBeats, points = points),
        ),
        width = width,
        colorArgb = colorArgb,
        alpha = alpha,
        createdAt = createdAt,
    )

    private companion object {
        const val TAG = "AlphaTabInkStore"
    }
}
