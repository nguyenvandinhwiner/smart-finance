package vn.smartfinance.data.sheets

import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.core.security.SecureKeyStore
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Webhook URL + mã bí mật của Apps Script, mã hoá trong [SecureKeyStore] (Keystore AES-GCM):
 * Web App "Anyone" ⇒ ai có URL cũng ghi được vào Sheet, nên URL được coi như khoá bí mật.
 */
@Singleton
class SheetWebhookStore @Inject constructor(private val secrets: SecureKeyStore) {

    suspend fun url(): String? = secrets.get(KEY_URL)?.takeIf(String::isNotBlank)

    suspend fun token(): String = secrets.get(KEY_TOKEN).orEmpty()

    /** URL rỗng ⇒ tắt đồng bộ (xoá cả mã bí mật). */
    suspend fun save(url: String, token: String): AppResult<Unit> {
        val cleanUrl = url.trim()
        if (cleanUrl.isEmpty()) {
            secrets.remove(KEY_TOKEN)
            return secrets.remove(KEY_URL)
        }
        SheetWebhookProtocol.validateUrl(cleanUrl)?.let { return AppResult.Failure(AppError.Validation(it)) }
        val saved = secrets.put(KEY_URL, cleanUrl)
        if (saved is AppResult.Failure) return saved
        val cleanToken = token.trim()
        return if (cleanToken.isEmpty()) secrets.remove(KEY_TOKEN) else secrets.put(KEY_TOKEN, cleanToken)
    }

    private companion object {
        const val KEY_URL = "sheets_webhook_url"
        const val KEY_TOKEN = "sheets_webhook_token"
    }
}
