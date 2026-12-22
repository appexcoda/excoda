package app.excoda.data.updates

import java.math.BigInteger

internal fun isNewerVersion(remote: String, current: String): Boolean {
    fun parse(version: String): List<BigInteger> = version
        .substringBefore('-')
        .substringBefore('+')
        .removePrefix("v")
        .removePrefix("V")
        .split('.')
        .map { it.toBigIntegerOrNull() ?: BigInteger.ZERO }
    val remoteParts = parse(remote)
    val currentParts = parse(current)
    for (index in 0 until maxOf(remoteParts.size, currentParts.size)) {
        val remotePart = remoteParts.getOrElse(index) { BigInteger.ZERO }
        val currentPart = currentParts.getOrElse(index) { BigInteger.ZERO }
        if (remotePart != currentPart) return remotePart > currentPart
    }
    return false
}
