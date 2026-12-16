package vn.smartfinance.data.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.core.logging.AppLogger
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * HTTP cho provider cloud: chỉ HTTPS, timeout chặt, lỗi HTTP ⇒ `AppError.Network(code)` (429 = hết hạn mức).
 * Không log URL/header/body (chứa API key và nội dung giao dịch).
 */
@Singleton
class AiHttp @Inject constructor() {

    private val client = OkHttpClient.Builder()
        .connectTimeout(CONNECT_SECONDS, TimeUnit.SECONDS)
        .readTimeout(READ_SECONDS, TimeUnit.SECONDS)
        .callTimeout(CALL_SECONDS, TimeUnit.SECONDS)
        .build()

    suspend fun post(url: String, headers: Map<String, String>, json: String): AppResult<String> =
        execute(url, headers) { post(json.toRequestBody(JSON)) }

    suspend fun get(url: String, headers: Map<String, String>): AppResult<String> = execute(url, headers) { get() }

    private suspend fun execute(
        url: String,
        headers: Map<String, String>,
        method: Request.Builder.() -> Request.Builder,
    ): AppResult<String> = withContext(Dispatchers.IO) {
        if (!url.startsWith("https://")) return@withContext AppResult.Failure(AppError.Validation("Chỉ hỗ trợ địa chỉ HTTPS"))
        try {
            val request = Request.Builder().url(url).apply { headers.forEach { (k, v) -> header(k, v) } }.method().build()
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (response.isSuccessful) AppResult.Success(body) else AppResult.Failure(AppError.Network(response.code))
            }
        } catch (e: IOException) {
            AppLogger.w(TAG, "request failed", e)
            AppResult.Failure(AppError.Network(cause = e))
        } catch (e: IllegalArgumentException) {
            AppResult.Failure(AppError.Validation("Địa chỉ API không hợp lệ"))
        }
    }

    companion object {
        private const val TAG = "AiHttp"
        private val JSON = "application/json; charset=utf-8".toMediaType()
        private const val CONNECT_SECONDS = 10L
        private const val READ_SECONDS = 30L
        private const val CALL_SECONDS = 45L

        /** Base URL người dùng nhập (proxy) hoặc mặc định, bỏ "/" cuối. */
        fun base(custom: String?, default: String): String = (custom?.trim()?.takeIf(String::isNotEmpty) ?: default).trimEnd('/')
    }
}
