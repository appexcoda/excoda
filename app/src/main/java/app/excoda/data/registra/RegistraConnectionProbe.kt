package app.excoda.data.registra

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

sealed interface RegistraCheckState {
    data object Idle : RegistraCheckState
    data object Running : RegistraCheckState
    data class Connected(val host: String) : RegistraCheckState
    data class Failed(
        val reason: RegistraFailureReason,
        val detail: String?,
        val certificate: CertificateInfo? = null,
    ) : RegistraCheckState
    data object NotConfigured : RegistraCheckState
}

@Singleton
class RegistraConnectionProbe @Inject constructor(private val repository: RegistraRepository) {

    suspend fun check(host: String, apiKey: String): RegistraCheckState = withContext(Dispatchers.IO) {
        if (host.isBlank() || apiKey.isBlank()) {
            RegistraCheckState.NotConfigured
        } else {
            stateOf(repository.health(host.trim(), apiKey), host)
        }
    }

    private fun stateOf(result: RegistraResult<Unit>, host: String): RegistraCheckState = when (result) {
        is RegistraResult.Success -> RegistraCheckState.Connected(host.trim())

        is RegistraResult.Error ->
            RegistraCheckState.Failed(result.reason, result.message.ifBlank { null }, result.certificate)
    }
}
