package app.excoda.data.ink

import android.net.Uri
import android.util.Log
import androidx.room3.withWriteTransaction
import app.excoda.data.db.ExcodaDatabase
import app.excoda.data.db.PdfInkEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class PdfInkStore @Inject constructor(private val database: ExcodaDatabase) {
    private val dao get() = database.pdfInkDao()

    fun strokes(uri: Uri): Flow<List<InkStroke>> = dao.observeAll(uri.toString())
        .map { rows -> rows.mapNotNull { it.toStrokeOrNull() } }
        .flowOn(Dispatchers.Default)

    suspend fun add(uri: Uri, stroke: InkStroke): Boolean {
        val written = guard("add") { dao.insert(stroke.toEntity(uri.toString())) }
        return written != null
    }

    suspend fun remove(uri: Uri, id: String): Boolean = guard("remove") { dao.delete(uri.toString(), id) } != null

    suspend fun clearPages(uri: Uri, pages: List<Int>): Boolean = guard("clearPages") {
        database.withWriteTransaction { dao.deletePages(uri.toString(), pages) }
    } != null

    suspend fun clearAll(uri: Uri): Boolean = guard("clearAll") { dao.deleteAll(uri.toString()) } != null

    private suspend fun <T> guard(operation: String, block: suspend () -> T): T? = try {
        block()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (expected: Exception) {
        Log.w(TAG, "$operation failed", expected)
        null
    }

    private fun PdfInkEntity.toStrokeOrNull(): InkStroke? {
        val decoded = InkPointCodec.decode(points)
        val stroke = if (decoded == null) {
            Log.w(TAG, "unreadable points on page $page, stroke $id")
            null
        } else if (decoded.isEmpty()) {
            Log.w(TAG, "empty points on page $page, stroke $id")
            null
        } else if (decoded.size % 2 != 0) {
            Log.w(TAG, "unpaired points on page $page, stroke $id")
            null
        } else if (width < 0f || !width.isFinite()) {
            Log.w(TAG, "unusable width $width on page $page, stroke $id")
            null
        } else {
            InkStroke(
                id = id,
                page = page,
                points = decoded,
                width = width,
                colorArgb = colorArgb,
                alpha = alpha,
                createdAt = createdAt,
            )
        }
        return stroke
    }

    private fun InkStroke.toEntity(fileUri: String) = PdfInkEntity(
        fileUri = fileUri,
        id = id,
        page = page,
        points = InkPointCodec.encode(points),
        width = width,
        colorArgb = colorArgb,
        alpha = alpha,
        createdAt = createdAt,
    )

    private companion object {
        const val TAG = "PdfInkStore"
    }
}
