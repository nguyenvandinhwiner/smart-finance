package vn.smartfinance.data.backup

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.util.Base64
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** Thông tin không nhạy cảm đi kèm bản sao lưu (đọc được mà không cần mật khẩu). */
@Serializable
data class BackupManifest(
    val format: Int = FORMAT,
    val schemaVersion: Int,
    val createdAt: Long,
    val kdfIterations: Int,
    val salt: String,
    val iv: String,
) {
    companion object {
        const val FORMAT = 1
    }
}

/** Mật khẩu sai hoặc tệp bị sửa (thẻ GCM không khớp). */
class WrongPasswordException : IOException("Sai mật khẩu hoặc tệp sao lưu bị hỏng")

/**
 * Định dạng `.zip` sao lưu toàn bộ CSDL: `manifest.json` + `database.enc`.
 * `database.enc` = AES-256-GCM(tệp SQLite), khoá dẫn xuất từ mật khẩu bằng PBKDF2-HMAC-SHA256.
 * Kotlin/JVM thuần để kiểm thử được; không dùng Keystore vì bản sao lưu phải mở được trên máy mới.
 */
object BackupArchive {
    private const val MANIFEST = "manifest.json"
    private const val PAYLOAD = "database.enc"
    private const val ITERATIONS = 120_000
    private const val KEY_BITS = 256
    private const val TAG_BITS = 128
    private const val MAX_PAYLOAD_BYTES = 512L * 1024 * 1024
    private val json = Json { ignoreUnknownKeys = true }

    fun write(output: OutputStream, database: ByteArray, password: CharArray, schemaVersion: Int, now: Long) {
        val random = SecureRandom()
        val salt = ByteArray(16).also(random::nextBytes)
        val iv = ByteArray(12).also(random::nextBytes)
        val manifest = BackupManifest(
            schemaVersion = schemaVersion, createdAt = now, kdfIterations = ITERATIONS,
            salt = b64(salt), iv = b64(iv),
        )
        val cipher = cipher(Cipher.ENCRYPT_MODE, password, salt, iv, ITERATIONS)
        cipher.updateAAD(manifest.schemaVersion.toString().toByteArray())
        val encrypted = cipher.doFinal(database)
        ZipOutputStream(output).apply {
            putNextEntry(ZipEntry(MANIFEST)); write(json.encodeToString(BackupManifest.serializer(), manifest).toByteArray()); closeEntry()
            putNextEntry(ZipEntry(PAYLOAD)); write(encrypted); closeEntry()
            finish()
            flush()
        }
    }

    /** Trả về (manifest, bytes SQLite đã giải mã). Ném [WrongPasswordException] khi sai mật khẩu. */
    fun read(input: InputStream, password: CharArray): Pair<BackupManifest, ByteArray> {
        var manifestBytes: ByteArray? = null
        var payload: ByteArray? = null
        ZipInputStream(input).use { zip ->
            generateSequence { zip.nextEntry }.forEach { entry ->
                when (entry.name) {
                    MANIFEST -> manifestBytes = readLimited(zip)
                    PAYLOAD -> payload = readLimited(zip)
                }
            }
        }
        val manifest = manifestBytes?.let { json.decodeFromString(BackupManifest.serializer(), String(it)) }
            ?: throw IOException("Không phải tệp sao lưu Smart Finance")
        if (manifest.format > BackupManifest.FORMAT) throw IOException("Bản sao lưu từ phiên bản ứng dụng mới hơn")
        val data = payload ?: throw IOException("Tệp sao lưu thiếu dữ liệu")
        return try {
            val cipher = cipher(Cipher.DECRYPT_MODE, password, unb64(manifest.salt), unb64(manifest.iv), manifest.kdfIterations)
            cipher.updateAAD(manifest.schemaVersion.toString().toByteArray())
            manifest to cipher.doFinal(data)
        } catch (e: GeneralSecurityException) {
            throw WrongPasswordException()
        }
    }

    private fun cipher(mode: Int, password: CharArray, salt: ByteArray, iv: ByteArray, iterations: Int): Cipher {
        val spec = PBEKeySpec(password, salt, iterations, KEY_BITS)
        val keyBytes = try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
        return Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(TAG_BITS, iv))
            keyBytes.fill(0)
        }
    }

    private fun readLimited(input: InputStream): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            total += read
            if (total > MAX_PAYLOAD_BYTES) throw IOException("Tệp sao lưu quá lớn")
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    private fun b64(bytes: ByteArray) = Base64.getEncoder().encodeToString(bytes)
    private fun unb64(text: String) = Base64.getDecoder().decode(text)
}
