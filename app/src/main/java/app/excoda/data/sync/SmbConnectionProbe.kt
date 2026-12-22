package app.excoda.data.sync

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

interface SmbSession : AutoCloseable {
    fun connect()
}

@Suppress("ClassSignature")
class SmbConnectionProbe(private val open: (SyncProbeRequest) -> Unit, private val timeout: Duration = PROBE_TIMEOUT) :
    SyncConnectionProbe {

    override suspend fun probe(request: SyncProbeRequest): SyncProbeResult = withContext(Dispatchers.IO) {
        val host = request.host.trim()
        val shareName = request.shareName.trim()
        val username = request.username.trim()
        val usable = host.isNotEmpty() && shareName.isNotEmpty() && username.isNotEmpty()
        if (!usable) return@withContext SyncProbeResult.NotConfigured
        try {
            withTimeout(timeout) {
                runInterruptible { open(request.copy(host = host, shareName = shareName, username = username)) }
            }
            SyncProbeResult.Connected
        } catch (_: TimeoutCancellationException) {
            SyncProbeResult.Failed
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            SyncProbeResult.Failed
        }
    }

    companion object {
        val PROBE_TIMEOUT = 10.seconds

        fun openShare(
            session: (SyncProbeRequest, Duration) -> SmbSession = { request, timeout ->
                SmbShare(
                    host = request.host,
                    shareName = request.shareName,
                    username = request.username,
                    password = request.password,
                    timeout = timeout,
                )
            },
        ): SyncConnectionProbe = SmbConnectionProbe(open = { request ->
            session(request, PROBE_TIMEOUT).use { it.connect() }
        })
    }
}
