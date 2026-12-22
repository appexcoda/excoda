package app.excoda.data.registra

import java.net.InetAddress
import java.net.UnknownHostException
import java.security.cert.CertificateParsingException
import java.security.cert.X509Certificate
import java.util.regex.Pattern
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.SSLSession
import javax.security.auth.x500.X500Principal

internal class RegistraHostnameVerifier(private val host: String) : HostnameVerifier {

    override fun verify(requested: String?, session: SSLSession?): Boolean {
        val expected = hostWithoutSchemeOrPort(host)
        val peer = session?.peerCertificates?.firstOrNull() as? X509Certificate
        val names = if (expected.isEmpty() || peer == null) emptyList() else subjectAlternativeNames(peer)
        return when {
            expected.isEmpty() -> false
            peer == null -> false
            names.isEmpty() -> commonName(peer) == expected
            else -> names.any { it.matches(expected) }
        }
    }

    private fun hostWithoutSchemeOrPort(value: String): String {
        val rest = value.trim().substringAfter(SCHEME_SEPARATOR).substringBefore(PATH_SEPARATOR).trimEnd(ROOT_LABEL)
        val bracketed = rest.takeIf { it.startsWith(IPV6_OPEN) }
        return when {
            bracketed != null -> bracketed.drop(1).takeWhile { it != IPV6_CLOSE }.lowercase()
            rest.count { it == PORT_SEPARATOR } > 1 -> rest.lowercase()
            else -> rest.substringBefore(PORT_SEPARATOR).lowercase()
        }
    }

    private fun subjectAlternativeNames(certificate: X509Certificate): List<AlternativeName> = try {
        certificate.subjectAlternativeNames.orEmpty().mapNotNull(::alternativeName)
    } catch (_: CertificateParsingException) {
        emptyList()
    }

    private fun alternativeName(entry: List<*>): AlternativeName? {
        val type = entry.getOrNull(0) as? Int
        val value = entry.getOrNull(1)
        return when {
            type == TYPE_DNS && value is String -> AlternativeName.Dns(value.lowercase())
            type == TYPE_ADDRESS && value != null -> addressBytes(value)?.let { AlternativeName.Address(it) }
            else -> null
        }
    }

    private fun addressBytes(value: Any): ByteArray? = when (value) {
        is ByteArray -> value
        is String -> literalAddressBytes(value)
        else -> null
    }

    private fun literalAddressBytes(value: String): ByteArray? {
        if (!isAddressLiteral(value)) return null
        return try {
            InetAddress.getByName(value).address
        } catch (_: UnknownHostException) {
            null
        }
    }

    private fun commonName(certificate: X509Certificate): String? {
        val name = certificate.subjectX500Principal.getName(X500Principal.RFC2253)
        val match = COMMON_NAME_PATTERN.matcher(name)
        if (!match.find()) return null
        return match.group(1).orEmpty().trim(QUOTE).trim().lowercase()
    }

    private sealed interface AlternativeName {
        data class Dns(val value: String) : AlternativeName
        data class Address(val bytes: ByteArray) : AlternativeName {
            override fun equals(other: Any?): Boolean = other is Address && bytes.contentEquals(other.bytes)
            override fun hashCode(): Int = bytes.contentHashCode()
        }
    }

    private fun AlternativeName.matches(expected: String): Boolean = when (this) {
        is AlternativeName.Dns -> !isAddressLiteral(expected) && matchesName(value, expected)
        is AlternativeName.Address -> literalAddressBytes(expected)?.contentEquals(bytes) ?: false
    }

    private fun matchesName(entry: String, expected: String): Boolean = when {
        entry.startsWith(WILDCARD_PREFIX) -> {
            val base = entry.removePrefix("*")
            val covered = expected.removeSuffix(base)
            expected.endsWith(base) && covered.isNotEmpty() && !covered.contains('.')
        }

        else -> entry == expected
    }

    private companion object {
        val COMMON_NAME_PATTERN: Pattern =
            Pattern.compile("""(?:^|,)\s*CN=("[^"]*"|[^,]+)""", Pattern.CASE_INSENSITIVE)
        val IPV4_PATTERN: Pattern = Pattern.compile("""\d{1,3}(\.\d{1,3}){3}""")
        const val TYPE_DNS = 2
        const val TYPE_ADDRESS = 7
        const val SCHEME_SEPARATOR = "://"
        const val PATH_SEPARATOR = '/'
        const val PORT_SEPARATOR = ':'
        const val ROOT_LABEL = '.'
        const val IPV6_OPEN = '['
        const val IPV6_CLOSE = ']'
        const val QUOTE = '"'
        const val WILDCARD_PREFIX = "*."

        fun isAddressLiteral(value: String): Boolean = value.contains(':') || IPV4_PATTERN.matcher(value).matches()
    }
}
