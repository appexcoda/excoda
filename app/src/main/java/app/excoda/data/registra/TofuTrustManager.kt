package app.excoda.data.registra

import java.security.MessageDigest
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.net.ssl.X509TrustManager

data class CertificateInfo(
    val fingerprint: String,
    val subject: String,
    val issuer: String,
    val validFrom: String,
    val validTo: String,
    val host: String,
)

class CertificateRejectedException(val certificate: CertificateInfo) :
    CertificateException("Certificate rejected for ${certificate.host}")

class TofuTrustManager(private val host: String, private val storedFingerprint: String?) : X509TrustManager {

    override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit

    override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
        val certificate = chain?.firstOrNull() ?: throw CertificateException(CHAIN_EMPTY)
        val fingerprint = fingerprintOf(certificate.encoded)
        val stored = storedFingerprint
        if (stored == null || !stored.equals(fingerprint, ignoreCase = true)) {
            throw CertificateRejectedException(certificateInfo(certificate, fingerprint))
        }
    }

    override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()

    private fun certificateInfo(certificate: X509Certificate, fingerprint: String) = CertificateInfo(
        fingerprint = fingerprint,
        subject = certificate.subjectDN.name,
        issuer = certificate.issuerDN.name,
        validFrom = formatDate(certificate.notBefore),
        validTo = formatDate(certificate.notAfter),
        host = host,
    )

    private fun formatDate(date: Date): String = SimpleDateFormat(DATE_FORMAT, Locale.US).format(date)

    private fun fingerprintOf(encoded: ByteArray): String = MessageDigest.getInstance("SHA-256")
        .digest(encoded)
        .joinToString(SEPARATOR) { String.format(Locale.US, FORMAT, it) }

    private companion object {
        const val CHAIN_EMPTY = "Certificate chain is empty"
        const val DATE_FORMAT = "yyyy-MM-dd HH:mm:ss"
        const val SEPARATOR = ":"
        const val FORMAT = "%02X"
    }
}
