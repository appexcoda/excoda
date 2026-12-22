package app.excoda.data.sync

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.IOException

fun interface SyncShareFactory {
    suspend fun open(): SyncShare?
}

class ShortRead(expected: Long, received: Long) : IOException("expected $expected bytes, read $received")

class SyncEngine(private val openShare: SyncShareFactory, private val destination: SyncDestination) {
    suspend fun sync(): SyncSummary = withContext(Dispatchers.IO) {
        destination.removePartDocuments()
        val share = openShare.open()
            ?: return@withContext SyncSummary(copied = 0, failed = listOf(SyncFailure("", NOT_CONFIGURED)))
        share.use {
            val failed = mutableListOf<SyncFailure>()
            val copied = walk(share, "", failed)
            SyncSummary(copied = copied, failed = failed.toList())
        }
    }

    private suspend fun walk(share: SyncShare, remotePath: String, failed: MutableList<SyncFailure>): Int {
        var listed: List<RemoteEntry>? = null
        attempt(failed, remotePath.ifEmpty { ROOT }) { listed = share.list(remotePath) }
        val entries = listed ?: return 0
        var copied = 0
        for (entry in entries) {
            currentCoroutineContext().ensureActive()
            val entryPath = if (remotePath.isEmpty()) entry.name else "$remotePath/${entry.name}"
            if (SyncPlanner.isSkipped(entry.name, entry.isDirectory)) continue
            if (entry.isDirectory) {
                attempt(failed, entryPath) { destination.ensureDirectory(entryPath) }
                copied += walk(share, entryPath, failed)
            } else if (SyncPlanner.needsCopy(entry.size, destination.localSizeOf(entryPath))) {
                attempt(failed, entryPath) {
                    destination.write(entryPath, entry.name) { sink ->
                        val received = share.download(entryPath, sink)
                        if (received != entry.size) throw ShortRead(entry.size, received)
                    }
                    copied += 1
                }
            }
        }
        return copied
    }

    @Suppress("TooGenericExceptionCaught")
    private suspend fun attempt(failed: MutableList<SyncFailure>, remotePath: String, block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failed += SyncFailure(remotePath, e.javaClass.simpleName)
        }
    }

    private companion object {
        const val NOT_CONFIGURED = "SyncNotConfigured"
        const val ROOT = "/"
    }
}
