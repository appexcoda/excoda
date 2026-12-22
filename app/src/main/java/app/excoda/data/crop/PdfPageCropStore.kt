package app.excoda.data.crop

import android.net.Uri
import android.util.Log
import androidx.room3.withWriteTransaction
import app.excoda.data.db.ExcodaDatabase
import app.excoda.data.db.PdfPageCropEntity
import kotlinx.coroutines.CancellationException
import javax.inject.Inject

class PdfPageCropStore @Inject constructor(private val database: ExcodaDatabase) {
    private val dao get() = database.pdfPageCropDao()

    suspend fun readAll(uri: Uri): Map<Int, PdfCropRect>? = guard("readAll") {
        dao.readAll(uri.toString()).mapNotNull { row ->
            PdfCropRect.of(row.left, row.top, row.right, row.bottom)?.let { rect -> row.page to rect } ?: run {
                Log.w(TAG, "unusable crop on page ${row.page}")
                null
            }
        }.toMap()
    }

    suspend fun replaceAll(uri: Uri, crops: Map<Int, PdfCropRect>): Boolean = guard("replaceAll") {
        database.withWriteTransaction {
            dao.deleteAll(uri.toString())
            dao.insert(crops.map { (page, rect) -> row(uri.toString(), page, rect) })
        }
        true
    } ?: false

    private fun row(fileUri: String, page: Int, rect: PdfCropRect) = PdfPageCropEntity(
        fileUri = fileUri,
        page = page,
        left = rect.left,
        top = rect.top,
        right = rect.right,
        bottom = rect.bottom,
    )

    private suspend fun <T> guard(operation: String, block: suspend () -> T): T? = try {
        block()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (expected: Exception) {
        Log.w(TAG, "$operation failed", expected)
        null
    }

    private companion object {
        const val TAG = "PdfPageCropStore"
    }
}
