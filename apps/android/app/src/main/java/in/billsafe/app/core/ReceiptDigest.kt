package `in`.billsafe.app.core

import java.io.File
import java.security.DigestInputStream
import java.security.MessageDigest
import java.util.Locale

object ReceiptDigest {
    private val hexDigest = Regex("[0-9a-f]{64}")

    fun normalize(value: String?): String? =
        value?.lowercase(Locale.ROOT)?.takeIf(hexDigest::matches)

    fun hex(digest: MessageDigest): String = digest.digest().toHexString()

    fun matches(file: File, expected: String): Boolean {
        val normalized = normalize(expected) ?: return false
        val digest = MessageDigest.getInstance("SHA-256")
        DigestInputStream(file.inputStream(), digest).use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (input.read(buffer) != -1) {
                // Reading the stream updates the digest without loading the receipt into memory.
            }
        }
        return hex(digest) == normalized
    }
}
