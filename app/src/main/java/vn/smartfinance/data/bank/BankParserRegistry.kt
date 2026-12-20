package vn.smartfinance.data.bank

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.core.common.getOrNull
import vn.smartfinance.data.io.HttpStatusException
import vn.smartfinance.data.io.ioCall
import vn.smartfinance.domain.repository.BankRulesRepository
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Sổ đăng ký parser: parser có sẵn (Hilt `@ElementsIntoSet`) ← `assets/bank_rules.json` ← tệp tải từ xa
 * (lớp sau ghi đè lớp trước theo `bankId`). Tệp từ xa chỉ được nhận khi qua [BankRulesLoader].
 */
@Singleton
class BankParserRegistry @Inject constructor(
    @ApplicationContext private val context: Context,
    builtIns: Set<@JvmSuppressWildcards BankNotificationParser>,
) : BankRulesRepository {

    private val base = builtIns.sortedBy { it.displayName }

    private val fallback = RuleBasedParser(BuiltInBankRules.GENERIC)

    @Volatile private var catalog = ParserCatalog(base, fallback)

    @Volatile private var loaded = false

    private val client by lazy {
        OkHttpClient.Builder().callTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS).build()
    }

    /**
     * Lọc nhanh, không chặn: app nhắn tin/mạng xã hội bị bỏ ngay mà không đọc nội dung; app khác được thử mẫu chung.
     * Chưa nạp xong quy tắc thì trả true để không bỏ sót ngân hàng chỉ có trong tệp quy tắc.
     */
    fun mayWatch(packageName: String): Boolean = !loaded || catalog.watches(packageName)

    fun find(packageName: String, title: String, text: String): BankNotificationParser? =
        catalog.find(packageName, title, text)

    fun isKnownBank(packageName: String, title: String): Boolean = catalog.isKnownBank(packageName, title)

    suspend fun ensureLoaded() {
        if (!loaded) reload()
    }

    /** Nạp lại assets + tệp đệm từ xa; tệp hỏng bị bỏ qua (giữ parser có sẵn), không crash. */
    suspend fun reload(): AppResult<Unit> = ioCall {
        val assetRules = runCatching { context.assets.open(ASSET_FILE).bufferedReader().use { it.readText() } }
            .getOrNull()?.let { BankRulesLoader.parse(it).getOrNull() }.orEmpty()
        val remoteRules = remoteFile().takeIf(File::exists)?.readText()
            ?.let { BankRulesLoader.parse(it).getOrNull() }.orEmpty()
        val withAssets = ParserCatalog.merge(base, assetRules.map(::RuleBasedParser)).parsers
        catalog = ParserCatalog.merge(withAssets, remoteRules.map(::RuleBasedParser), fallback)
        loaded = true
    }

    override fun supportedBanks(): List<String> = catalog.parsers.map { it.displayName }.distinct().sorted()

    override suspend fun refreshRemote(url: String): AppResult<Int> {
        val httpUrl = url.trim().toHttpUrlOrNull()
        if (httpUrl == null || !httpUrl.isHttps) return AppResult.Failure(AppError.Validation("URL phải bắt đầu bằng https://"))
        val raw = when (val r = ioCall { download(Request.Builder().url(httpUrl).get().build()) }) {
            is AppResult.Success -> r.data
            is AppResult.Failure -> return r
        }
        val rules = when (val r = BankRulesLoader.parse(raw)) {
            is AppResult.Success -> r.data
            is AppResult.Failure -> return r
        }
        val saved = ioCall {
            val tmp = File(context.filesDir, "$REMOTE_FILE.tmp")
            tmp.writeText(raw)
            if (!tmp.renameTo(remoteFile())) throw IOException("rename failed")
        }
        if (saved is AppResult.Failure) return saved
        reload()
        return AppResult.Success(rules.size)
    }

    private fun download(request: Request): String = client.newCall(request).execute().use { response ->
        if (!response.isSuccessful) throw HttpStatusException(response.code)
        val body = response.body ?: throw IOException("empty body")
        val out = ByteArrayOutputStream()
        body.byteStream().use { input ->
            val buffer = ByteArray(BUFFER)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                if (out.size() + n > BankRulesLoader.MAX_BYTES) throw IOException("too large")
                out.write(buffer, 0, n)
            }
        }
        out.toString(Charsets.UTF_8.name())
    }

    private fun remoteFile() = File(context.filesDir, REMOTE_FILE)

    private companion object {
        const val ASSET_FILE = "bank_rules.json"
        const val REMOTE_FILE = "bank_rules_remote.json"
        const val TIMEOUT_SECONDS = 20L
        const val BUFFER = 8 * 1024
    }
}
