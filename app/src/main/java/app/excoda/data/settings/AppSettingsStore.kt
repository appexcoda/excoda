package app.excoda.data.settings

import android.util.Log
import androidx.room3.withWriteTransaction
import app.excoda.data.db.ExcodaDatabase
import kotlinx.coroutines.CancellationException
import javax.inject.Inject

interface AppSettings {
    suspend fun readValue(sectionId: String, value: AppSettingValue<*>): Any?

    suspend fun writeValue(sectionId: String, value: AppSettingValue<*>, encoded: String): Boolean

    suspend fun readAll(sectionId: String, values: List<AppSettingValue<*>>): Map<String, Any>

    suspend fun writeAll(sectionId: String, values: List<Pair<AppSettingValue<*>, String>>): Boolean
}

interface StrictSettingsReader {
    suspend fun readValueStrict(sectionId: String, value: AppSettingValue<*>): Any?
}

class AppSettingsStore @Inject constructor(private val database: ExcodaDatabase) :
    AppSettings,
    StrictSettingsReader {
    private val dao get() = database.appSettingDao()

    override suspend fun readValue(sectionId: String, value: AppSettingValue<*>): Any? =
        guard("readValue", sectionId) { dao.readValue(key(sectionId, value.id)) }
            ?.let { value.codec.decode(it) }

    override suspend fun readValueStrict(sectionId: String, value: AppSettingValue<*>): Any? =
        dao.readValue(key(sectionId, value.id))?.let { value.codec.decode(it) }

    override suspend fun writeValue(sectionId: String, value: AppSettingValue<*>, encoded: String): Boolean =
        guard("writeValue", sectionId) { dao.upsert(key(sectionId, value.id), encoded) } != null

    override suspend fun readAll(sectionId: String, values: List<AppSettingValue<*>>): Map<String, Any> {
        val rows = guard("readAll", sectionId) { dao.readAllWithPrefix("$sectionId.") }
            ?.associate { it.settingKey.removePrefix("$sectionId.") to it.settingValue }
            ?: return emptyMap()
        val decoded = mutableMapOf<String, Any>()
        values.forEach { value ->
            val raw = rows[value.id] ?: return@forEach
            value.codec.decode(raw)?.let { decoded[value.id] = it }
        }
        return decoded
    }

    override suspend fun writeAll(sectionId: String, values: List<Pair<AppSettingValue<*>, String>>): Boolean {
        if (values.isEmpty()) return true
        return guard("writeAll", sectionId) {
            database.withWriteTransaction {
                values.forEach { (value, encoded) ->
                    dao.upsert(key(sectionId, value.id), encoded)
                }
            }
            true
        } == true
    }

    private fun key(sectionId: String, valueId: String) = "$sectionId.$valueId"

    private suspend fun <T> guard(op: String, id: String, block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (expected: Exception) {
        Log.w(TAG, "$op failed for $id", expected)
        null
    }

    private companion object {
        const val TAG = "AppSettingsStore"
    }
}

suspend inline fun <reified T : Any> AppSettings.read(id: String, value: AppSettingValue<T>): T? =
    readValue(id, value) as? T

suspend inline fun <reified T : Any> StrictSettingsReader.readStrict(id: String, value: AppSettingValue<T>): T? =
    readValueStrict(id, value) as? T

suspend inline fun <reified T : Any> AppSettings.write(id: String, value: AppSettingValue<T>, raw: T): Boolean =
    writeValue(id, value, value.codec.encode(raw))
