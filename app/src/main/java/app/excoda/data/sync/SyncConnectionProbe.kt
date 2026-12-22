package app.excoda.data.sync

data class SyncProbeRequest(val host: String, val shareName: String, val username: String, val password: String)

sealed interface SyncProbeResult {
    data object Connected : SyncProbeResult
    data object Failed : SyncProbeResult
    data object NotConfigured : SyncProbeResult
    data object LocalNetworkNotGranted : SyncProbeResult
}

fun interface SyncConnectionProbe {
    suspend fun probe(request: SyncProbeRequest): SyncProbeResult
}
