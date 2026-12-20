package vn.smartfinance.domain.auth

import vn.smartfinance.core.common.AppResult
import vn.smartfinance.domain.model.DriveSyncSettings

/** Tài khoản đăng nhập trên máy này (D99). Mỗi tài khoản có CSDL và cài đặt riêng. */
data class UserAccount(val id: Long, val username: String)

sealed interface LoginResult {
    data class Success(val account: UserAccount) : LoginResult
    /** Sai tên hoặc mật khẩu; [attemptsLeft] = số lần còn thử trước khi phải chờ (null nếu tên không tồn tại). */
    data class Wrong(val attemptsLeft: Int?) : LoginResult
    data class LockedOut(val untilMillis: Long) : LoginResult
    data class Failed(val reason: String) : LoginResult
}

/**
 * Đăng ký/đăng nhập cục bộ: mật khẩu chỉ lưu dạng băm PBKDF2 (muối ngẫu nhiên) đã mã hoá Keystore.
 * Đăng nhập/đăng ký thành công hay đăng xuất chỉ ghi phiên; người gọi phải khởi động lại app để mở đúng CSDL.
 */
interface AuthRepository {
    /** Tài khoản của tiến trình hiện tại (null = chưa đăng nhập). */
    val current: UserAccount?
    suspend fun hasAccounts(): Boolean
    /** Máy còn dữ liệu từ trước khi có đăng nhập và chưa tài khoản nào nhận ⇒ tài khoản đăng ký đầu tiên sẽ nhận. */
    suspend fun hasUnclaimedData(): Boolean
    suspend fun register(username: String, password: String): AppResult<UserAccount>
    suspend fun login(username: String, password: String, now: Long): LoginResult
    suspend fun logout(): AppResult<Unit>
}

/** Luật thuần Kotlin cho tên đăng nhập và mật khẩu. */
object AccountPolicy {
    const val MIN_USERNAME = 3
    const val MAX_USERNAME = 32
    const val MIN_PASSWORD = 6
    const val MAX_PASSWORD = 64

    private val USERNAME_CHARS = Regex("""[\p{L}\p{N}._-]+""")

    /** Khoá so sánh: bỏ khoảng trắng hai đầu, không phân biệt hoa thường. */
    fun key(username: String): String = username.trim().lowercase()

    /** null = hợp lệ; ngược lại là câu báo lỗi tiếng Việt. */
    fun usernameError(username: String): String? {
        val name = username.trim()
        return when {
            name.length < MIN_USERNAME -> "Tên đăng nhập tối thiểu $MIN_USERNAME ký tự"
            name.length > MAX_USERNAME -> "Tên đăng nhập tối đa $MAX_USERNAME ký tự"
            !USERNAME_CHARS.matches(name) -> "Tên đăng nhập chỉ gồm chữ, số và . _ -"
            else -> null
        }
    }

    fun passwordError(password: String, confirm: String = password): String? = when {
        password.length < MIN_PASSWORD -> "Mật khẩu tối thiểu $MIN_PASSWORD ký tự"
        password.length > MAX_PASSWORD -> "Mật khẩu tối đa $MAX_PASSWORD ký tự"
        password.isBlank() -> "Mật khẩu không được chỉ có khoảng trắng"
        password != confirm -> "Mật khẩu nhập lại không khớp"
        else -> null
    }

    /** Hậu tố tên tệp: tài khoản nhận dữ liệu cũ giữ tên tệp cũ (""), tài khoản khác "_u<id>". */
    fun storageSuffix(id: Long, claimsLegacyData: Boolean): String = if (claimsLegacyData) "" else "_u$id"

    /**
     * Thư mục Drive mặc định: tài khoản nhận dữ liệu cũ giữ thư mục cũ; tài khoản khác có thư mục con theo tên
     * để hai người dùng chung một tài khoản Google không ghi đè tệp của nhau.
     */
    fun defaultDriveFolder(username: String, legacySuffix: Boolean): String =
        if (legacySuffix) DriveSyncSettings.DEFAULT_DRIVE_FOLDER else "${DriveSyncSettings.DEFAULT_DRIVE_FOLDER}/${username.trim()}"
}
