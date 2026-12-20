package vn.smartfinance.core.security

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Băm mã PIN khoá app bằng PBKDF2-HMAC-SHA256 + muối ngẫu nhiên (cùng tham số với sao lưu .zip — D9).
 * Chuỗi lưu trữ: `v1:<muối Base64>:<băm Base64>`; bản này còn được mã hoá thêm bằng Keystore khi lưu.
 * Không bao giờ lưu hay log mã PIN gốc.
 */
object PinHasher {
    private const val VERSION = "v1"
    private const val ITERATIONS = 120_000
    private const val KEY_BITS = 256
    private const val SALT_BYTES = 16

    fun hash(pin: String, salt: ByteArray = newSalt()): String {
        val encoder = Base64.getEncoder()
        return "$VERSION:${encoder.encodeToString(salt)}:${encoder.encodeToString(derive(pin, salt))}"
    }

    /** So khớp thời gian hằng; chuỗi lưu hỏng ⇒ false. */
    fun verify(pin: String, stored: String): Boolean {
        val parts = stored.split(':')
        if (parts.size != 3 || parts[0] != VERSION) return false
        return runCatching {
            val decoder = Base64.getDecoder()
            MessageDigest.isEqual(derive(pin, decoder.decode(parts[1])), decoder.decode(parts[2]))
        }.getOrDefault(false)
    }

    private fun derive(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, ITERATIONS, KEY_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun newSalt(): ByteArray = ByteArray(SALT_BYTES).also(SecureRandom()::nextBytes)
}
