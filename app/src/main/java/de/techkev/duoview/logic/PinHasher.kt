package de.techkev.duoview.logic

import java.security.MessageDigest
import java.security.SecureRandom

/** PIN-Speicherung als "salt:sha256(salt+pin)". Schutz gegen Mitlesen, kein Tresor. */
object PinHasher {

    fun isValidPin(pin: String): Boolean = pin.length in 4..12 && pin.all { it in '0'..'9' }

    fun hash(pin: String): String {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }.toHex()
        return "$salt:${sha256(salt + pin)}"
    }

    fun verify(pin: String, stored: String?): Boolean {
        if (stored.isNullOrEmpty() || pin.isEmpty()) return false
        val salt = stored.substringBefore(':', missingDelimiterValue = "")
        val expected = stored.substringAfter(':', missingDelimiterValue = "")
        if (salt.isEmpty() || expected.isEmpty()) return false
        return MessageDigest.isEqual(sha256(salt + pin).toByteArray(), expected.toByteArray())
    }

    private fun sha256(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8)).toHex()

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
}
