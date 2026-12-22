package app.excoda.data.sync

import java.io.OutputStream

interface SyncDestination {
    suspend fun ensureDirectory(remotePath: String)

    suspend fun localSizeOf(remotePath: String): Long?

    suspend fun write(remotePath: String, name: String, bytes: (OutputStream) -> Unit)

    suspend fun removePartDocuments()
}

data class SyncFailure(val remotePath: String, val errorName: String)

data class SyncSummary(val copied: Int, val failed: List<SyncFailure>) {
    val ok: Boolean get() = failed.isEmpty()
}
