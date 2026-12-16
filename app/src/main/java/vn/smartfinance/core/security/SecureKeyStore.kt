package vn.smartfinance.core.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Kho bí mật (API key, token): khoá AES-256-GCM sinh trong Android Keystore (không xuất ra được),
 * bản mã `IV ‖ ciphertext` (Base64) lưu trong SharedPreferences riêng — đã bị loại khỏi cloud backup
 * và chuyển thiết bị (`data_extraction_rules.xml`). Cùng cơ chế với EncryptedSharedPreferences nhưng
 * không phụ thuộc thư viện `security-crypto` đã ngừng phát triển (D29).
 * Giải mã thất bại (khoá Keystore bị xoá, dữ liệu hỏng) ⇒ coi như chưa lưu.
 */
@Singleton
class SecureKeyStore @Inject constructor(@ApplicationContext context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    suspend fun put(name: String, secret: String): AppResult<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, secretKey()) }
            val payload = cipher.iv + cipher.doFinal(secret.toByteArray(Charsets.UTF_8))
            check(prefs.edit().putString(name, Base64.encodeToString(payload, Base64.NO_WRAP)).commit())
        }.fold({ AppResult.Success(Unit) }, { AppResult.Failure(AppError.Storage(it)) })
    }

    suspend fun get(name: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            val payload = Base64.decode(prefs.getString(name, null) ?: return@runCatching null, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(TAG_BITS, payload, 0, IV_BYTES))
            String(cipher.doFinal(payload, IV_BYTES, payload.size - IV_BYTES), Charsets.UTF_8)
        }.getOrNull()
    }

    suspend fun remove(name: String): AppResult<Unit> = withContext(Dispatchers.IO) {
        runCatching { check(prefs.edit().remove(name).commit()) }
            .fold({ AppResult.Success(Unit) }, { AppResult.Failure(AppError.Storage(it)) })
    }

    private fun secretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val spec = KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(KEY_BITS)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE).apply { init(spec) }.generateKey()
    }

    private companion object {
        const val PREFS_NAME = "secure_store"
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "smartfinance_secrets_v1"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val KEY_BITS = 256
        const val TAG_BITS = 128
        const val IV_BYTES = 12
    }
}
