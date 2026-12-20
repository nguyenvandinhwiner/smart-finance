package vn.smartfinance.core.session

import android.content.Context
import vn.smartfinance.domain.auth.AccountPolicy
import vn.smartfinance.domain.auth.UserAccount

/**
 * Danh sách tài khoản trên máy + phiên hiện tại, trong SharedPreferences riêng (loại khỏi sao lưu tự động,
 * xem data_extraction_rules.xml). Không chứa mật khẩu — bản băm nằm trong kho khoá của AuthRepositoryImpl.
 * Mọi lệnh ghi dùng commit() vì ngay sau đó app có thể khởi động lại. Gọi ngoài luồng chính (trừ [session] lúc khởi động).
 */
class AccountRegistry(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    data class Entry(val account: UserAccount, val suffix: String)

    fun all(): List<Entry> = ids().mapNotNull(::entry)

    fun find(username: String): Entry? = all().firstOrNull { AccountPolicy.key(it.account.username) == AccountPolicy.key(username) }

    fun entry(id: Long): Entry? {
        val name = prefs.getString(NAME + id, null) ?: return null
        return Entry(UserAccount(id, name), prefs.getString(SUFFIX + id, null) ?: return null)
    }

    /** Thêm tài khoản (người gọi đã kiểm tra trùng tên). Trả về null nếu không ghi được. */
    fun add(username: String, claimsLegacyData: Boolean): Entry? {
        val id = prefs.getLong(NEXT_ID, 1L)
        val suffix = AccountPolicy.storageSuffix(id, claimsLegacyData)
        val ok = prefs.edit()
            .putLong(NEXT_ID, id + 1)
            .putString(NAME + id, username.trim())
            .putString(SUFFIX + id, suffix)
            .putString(IDS, (ids() + id).joinToString(","))
            .commit()
        return if (ok) Entry(UserAccount(id, username.trim()), suffix) else null
    }

    fun failedAttempts(id: Long): Int = prefs.getInt(FAILED + id, 0)
    fun lockedUntil(id: Long): Long = prefs.getLong(UNTIL + id, 0)
    fun setAttempts(id: Long, failed: Int, until: Long): Boolean =
        prefs.edit().putInt(FAILED + id, failed).putLong(UNTIL + id, until).commit()

    /** Ghi phiên đăng nhập; lần khởi động kế tiếp sẽ mở CSDL của tài khoản này. */
    fun startSession(id: Long, now: Long): Boolean = prefs.edit().putLong(SESSION, id).putLong(LOGIN_AT, now).commit()

    fun endSession(): Boolean = prefs.edit().remove(SESSION).remove(LOGIN_AT).commit()

    /** Đọc phiên lúc khởi động; dấu "vừa đăng nhập" chỉ dùng được một lần. */
    fun session(now: Long): ActiveSession {
        val entry = prefs.getLong(SESSION, NONE).takeIf { it != NONE }?.let(::entry)
            ?: return ActiveSession(null, StorageNames.SIGNED_OUT, defaultDriveFolder = AccountPolicy.defaultDriveFolder("", true))
        val loginAt = prefs.getLong(LOGIN_AT, 0)
        if (loginAt != 0L) prefs.edit().remove(LOGIN_AT).apply()
        return ActiveSession(
            account = entry.account,
            storage = StorageNames.forSuffix(entry.suffix),
            justSignedIn = now - loginAt in 0..FRESH_LOGIN_MILLIS,
            defaultDriveFolder = AccountPolicy.defaultDriveFolder(entry.account.username, entry.suffix.isEmpty()),
        )
    }

    private fun ids(): List<Long> = prefs.getString(IDS, null).orEmpty().split(',').mapNotNull { it.toLongOrNull() }

    private companion object {
        const val PREFS_NAME = "auth_accounts"
        const val IDS = "ids"
        const val NEXT_ID = "next_id"
        const val NAME = "name_"
        const val SUFFIX = "suffix_"
        const val FAILED = "failed_"
        const val UNTIL = "until_"
        const val SESSION = "session"
        const val LOGIN_AT = "login_at"
        const val NONE = -1L
        const val FRESH_LOGIN_MILLIS = 60_000L
    }
}

/** Phiên của tiến trình, đọc một lần (cả nơi không có Hilt như [vn.smartfinance.core.files.AttachmentFiles]). */
object SessionStorage {
    @Volatile private var cached: ActiveSession? = null

    fun current(context: Context): ActiveSession = cached ?: synchronized(this) {
        cached ?: AccountRegistry(context).session(System.currentTimeMillis()).also { cached = it }
    }
}
