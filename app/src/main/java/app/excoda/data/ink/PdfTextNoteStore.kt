package app.excoda.data.ink

import android.net.Uri
import android.util.Log
import androidx.room3.withWriteTransaction
import app.excoda.data.db.ExcodaDatabase
import app.excoda.data.db.PdfTextNoteEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class PdfTextNoteStore @Inject constructor(private val database: ExcodaDatabase) {
    private val dao get() = database.pdfTextNoteDao()

    fun notes(uri: Uri): Flow<List<PdfTextNote>> = dao.observeAll(uri.toString())
        .map { rows -> rows.mapNotNull { it.toNoteOrNull() } }
        .flowOn(Dispatchers.Default)

    suspend fun add(uri: Uri, note: PdfTextNote): Boolean {
        val written = guard("add") { dao.insert(note.toEntity(uri.toString())) }
        return written != null
    }

    suspend fun update(uri: Uri, note: PdfTextNote): Boolean =
        guard("update") { dao.update(note.toEntity(uri.toString())) > 0 } ?: false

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

    private fun PdfTextNoteEntity.toNoteOrNull(): PdfTextNote? {
        val note = if (!x.isFinite() || !y.isFinite()) {
            Log.w(TAG, "unusable position on page $page, note $id")
            null
        } else if (!sizePt.isFinite() || sizePt <= 0f) {
            Log.w(TAG, "unusable size on page $page, note $id")
            null
        } else if (text.isBlank()) {
            Log.w(TAG, "blank text on page $page, note $id")
            null
        } else {
            PdfTextNote(
                id = id,
                page = page,
                x = x,
                y = y,
                text = text,
                colorArgb = colorArgb,
                sizePt = sizePt,
                createdAt = createdAt,
            )
        }
        return note
    }

    private fun PdfTextNote.toEntity(fileUri: String) = PdfTextNoteEntity(
        fileUri = fileUri,
        id = id,
        page = page,
        x = x,
        y = y,
        text = text,
        colorArgb = colorArgb,
        sizePt = sizePt,
        createdAt = createdAt,
    )

    private companion object {
        const val TAG = "PdfTextNoteStore"
    }
}
