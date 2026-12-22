package app.excoda.data.sync

import android.util.Log
import com.hierynomus.msdtyp.AccessMask
import com.hierynomus.msfscc.FileAttributes
import com.hierynomus.msfscc.fileinformation.FileIdBothDirectoryInformation
import com.hierynomus.mssmb2.SMB2CreateDisposition
import com.hierynomus.mssmb2.SMB2Dialect
import com.hierynomus.mssmb2.SMB2ShareAccess
import com.hierynomus.protocol.commons.socket.ProxySocketFactory
import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.SmbConfig
import com.hierynomus.smbj.auth.AuthenticationContext
import com.hierynomus.smbj.connection.Connection
import com.hierynomus.smbj.session.Session
import com.hierynomus.smbj.share.DiskShare
import java.io.IOException
import java.io.OutputStream
import java.util.EnumSet
import java.util.concurrent.TimeUnit
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

class SmbShare(
    private val host: String,
    private val shareName: String,
    private val username: String,
    private val password: String,
    private val timeout: Duration = SYNC_CONNECT_TIMEOUT,
) : SyncShare,
    SmbSession {

    private var client: SMBClient? = null
    private var connection: Connection? = null
    private var session: Session? = null
    private var share: DiskShare? = null

    @Suppress("TooGenericExceptionCaught")
    override fun connect() {
        val openedClient = SMBClient(buildConfig(timeout))
        var openedConnection: Connection? = null
        var openedSession: Session? = null
        try {
            openedConnection = openedClient.connect(host)
            reportDialect(openedConnection, host)
            openedSession = openedConnection.authenticate(
                AuthenticationContext(username, password.toCharArray(), ""),
            )
            val openedShare = openedSession.connectShare(shareName) as DiskShare
            client = openedClient
            connection = openedConnection
            session = openedSession
            share = openedShare
        } catch (e: Exception) {
            closeQuietly(openedSession, openedConnection, openedClient)
            throw e
        }
    }

    override fun list(remotePath: String): List<RemoteEntry> {
        val open = requireShare()
        return open.list(remotePath).mapNotNull { entry -> toRemoteEntry(entry) }
    }

    override fun download(remotePath: String, into: OutputStream): Long {
        val open = requireShare()
        return open.openFile(
            remotePath,
            EnumSet.of(AccessMask.GENERIC_READ),
            null,
            SMB2ShareAccess.ALL,
            SMB2CreateDisposition.FILE_OPEN,
            null,
        ).use { remote ->
            remote.inputStream.use { source -> source.copyTo(into, COPY_BUFFER) }
        }
    }

    override fun close() {
        share?.let { runQuietly { it.close() } }
        session?.let { runQuietly { it.close() } }
        connection?.let { runQuietly { it.close() } }
        client?.let { runQuietly { it.close() } }
        share = null
        session = null
        connection = null
        client = null
    }

    private fun requireShare(): DiskShare = share ?: throw IOException(NOT_OPEN)

    private fun reportDialect(connection: Connection, host: String) {
        val dialect = connection.negotiatedProtocol.dialect
        Log.i(
            TAG,
            "connected to $host on ${dialect.name} " +
                "0x${Integer.toHexString(dialect.value)}; " +
                "transact=${connection.negotiatedProtocol.maxTransactSize} " +
                "read=${connection.negotiatedProtocol.maxReadSize} " +
                "write=${connection.negotiatedProtocol.maxWriteSize}",
        )
    }

    private fun closeQuietly(openedSession: Session?, openedConnection: Connection?, openedClient: SMBClient?) {
        runQuietly { openedSession?.close() }
        runQuietly { openedConnection?.close() }
        runQuietly { openedClient?.close() }
    }

    private inline fun runQuietly(block: () -> Unit) {
        try {
            block()
        } catch (_: Exception) {
        }
    }

    companion object {
        val SYNC_CONNECT_TIMEOUT: Duration = 30.seconds

        internal fun toRemoteEntry(info: FileIdBothDirectoryInformation): RemoteEntry? = when {
            info.fileName == "." || info.fileName == ".." -> null

            info.fileAttributes and FileAttributes.FILE_ATTRIBUTE_REPARSE_POINT.value != 0L -> null

            else -> RemoteEntry(
                name = info.fileName,
                isDirectory = info.fileAttributes and
                    FileAttributes.FILE_ATTRIBUTE_DIRECTORY.value != 0L,
                size = info.endOfFile,
            )
        }

        private const val COPY_BUFFER = 256 * 1024
        private const val NOT_OPEN = "The share is not open. Call connect first."
        private const val TAG = "SmbShare"

        internal fun buildConfig(timeout: Duration = SYNC_CONNECT_TIMEOUT): SmbConfig = SmbConfig.builder()
            .withDialects(SMB2Dialect.SMB_2_0_2, SMB2Dialect.SMB_2_1)
            .withSocketFactory(ProxySocketFactory(timeout.inWholeMilliseconds.toInt()))
            .withTimeout(timeout.inWholeMilliseconds, TimeUnit.MILLISECONDS)
            .build()
    }
}
