package app.excoda.data.sync

import java.io.OutputStream

interface SyncShare : AutoCloseable {
    fun list(remotePath: String): List<RemoteEntry>

    fun download(remotePath: String, into: OutputStream): Long
}
