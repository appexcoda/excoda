package app.excoda.data.settings

import android.net.Uri
import android.util.Log
import androidx.room3.withWriteTransaction
import app.excoda.data.db.ExcodaDatabase
import kotlinx.coroutines.CancellationException
import javax.inject.Inject

class ReaderFileSettingStore @Inject constructor(private val database: ExcodaDatabase) {
    private val dao get() = database.readerFileSettingDao()

    suspend fun readRows(uri: Uri): Map<String, String> =
        guard("readRows") { dao.readAll(uri.toString()).associate { it.settingKey to it.settingValue } }
            .orEmpty()

    suspend fun <T> readValue(uri: Uri, value: ReaderFileValue<T>): T? =
        guard("readValue") { dao.readValue(uri.toString(), value.id)?.let(value.codec::decode) }

    suspend fun <T> writeValue(uri: Uri, value: ReaderFileValue<T>, v: T) {
        guard("writeValue") { dao.upsertGated(uri.toString(), value.id, value.codec.encode(v)) }
    }

    suspend fun <S> writeDiff(uri: Uri, settings: List<ReaderFileSetting<S, *>>, old: S, new: S) {
        val changes = settings.diffValues(old, new)
        if (changes.isEmpty()) return
        guard("writeDiff") {
            database.withWriteTransaction {
                changes.forEach { (key, raw) -> dao.upsertGated(uri.toString(), key, raw) }
            }
        }
    }

    private suspend fun <T> guard(operation: String, block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (expected: Exception) {
        Log.w(TAG, "$operation failed", expected)
        null
    }

    private companion object {
        const val TAG = "ReaderFileSettingStore"
    }
}
