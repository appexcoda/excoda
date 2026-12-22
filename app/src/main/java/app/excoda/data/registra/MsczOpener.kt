package app.excoda.data.registra

import android.content.Context
import android.net.Uri
import app.excoda.data.settings.AppSettings
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException

sealed interface MsczOpenResult {
    data class Opened(val uri: String, val source: String) : MsczOpenResult

    sealed interface Snackbar : MsczOpenResult
    data object NotConfigured : Snackbar
    data class Failed(
        val reason: RegistraFailureReason,
        val detail: String? = null,
        val certificate: CertificateInfo? = null,
    ) : Snackbar
}

@Singleton
class MsczOpener @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: RegistraRepository,
    private val store: AppSettings,
    private val issuer: PreviewUriIssuer,
) {

    suspend fun open(source: Uri): MsczOpenResult {
        if (!readCredentials(store).configured) return MsczOpenResult.NotConfigured
        val directory = File(context.cacheDir, RegistraScratchCleaner.DIRECTORY)
        val destination = File(directory, "mscz_${sourceKey(source)}.musicxml")
        return when (val result = repository.convertMscz(source, destination)) {
            is RegistraResult.Success -> withContext(Dispatchers.IO) { issued(destination, source) }

            is RegistraResult.Error -> MsczOpenResult.Failed(
                result.reason,
                result.message.ifBlank { null },
                result.certificate,
            )
        }
    }

    private fun issued(destination: File, source: Uri): MsczOpenResult = try {
        MsczOpenResult.Opened(issuer.issue(destination), source.toString())
    } catch (e: CancellationException) {
        throw e
    } catch (expected: Exception) {
        MsczOpenResult.Failed(RegistraFailureReason.SERVER, expected.message.orEmpty())
    }

    companion object {
        fun sourceKey(source: Uri): String = MessageDigest.getInstance("MD5")
            .digest(source.toString().toByteArray())
            .joinToString("") { String.format(Locale.US, HEX, it) }

        private const val HEX = "%02x"
    }
}
