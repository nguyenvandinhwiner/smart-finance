package vn.smartfinance.domain.security

import kotlinx.coroutines.flow.StateFlow
import vn.smartfinance.core.common.AppResult

/** Trạng thái khoá app. [lockedUntil] > 0 khi đang phải chờ vì nhập sai quá nhiều lần (epoch millis). */
data class AppLockState(
    val enabled: Boolean = false,
    val locked: Boolean = false,
    /** Cho mở khoá bằng vân tay (chỉ có tác dụng khi đã bật mã PIN). */
    val biometricEnabled: Boolean = false,
    val timeoutMillis: Long = AppLockPolicy.DEFAULT_TIMEOUT_MILLIS,
    val failedAttempts: Int = 0,
    val lockedUntil: Long = 0,
)

sealed interface UnlockResult {
    data object Success : UnlockResult
    /** Sai mã; [attemptsLeft] = số lần còn được thử trước khi bị chờ. */
    data class Wrong(val attemptsLeft: Int) : UnlockResult
    data class LockedOut(val untilMillis: Long) : UnlockResult
    /** Không đọc được mã đã lưu (khoá Keystore bị xoá…) — app vẫn giữ khoá. */
    data object Unavailable : UnlockResult
}

/** Khoá app bằng mã PIN. Bản impl lưu bản băm (PBKDF2) đã mã hoá Keystore, không lưu PIN gốc. */
interface AppLockRepository {
    val state: StateFlow<AppLockState>
    suspend fun unlock(pin: String, now: Long): UnlockResult
    /** Đặt mới hoặc đổi mã (người gọi đã xác minh mã cũ nếu đang bật). */
    suspend fun setPin(pin: String): AppResult<Unit>
    /** Tắt mã PIN — vân tay cũng tắt theo. */
    suspend fun disable(currentPin: String, now: Long): UnlockResult
    /** Gọi khi BiometricPrompt báo thành công: mở khoá và xoá bộ đếm sai. */
    fun unlockWithBiometric()
    fun setBiometricEnabled(enabled: Boolean)
    fun setTimeout(millis: Long)
    fun onBackground(now: Long)
    fun onForeground(now: Long)
}

/** Luật khoá thuần Kotlin: độ dài mã, thời gian tự khoá, thời gian chờ khi nhập sai. */
object AppLockPolicy {
    const val MIN_PIN = 4
    const val MAX_PIN = 8
    const val FREE_ATTEMPTS = 5
    const val DEFAULT_TIMEOUT_MILLIS = 30_000L
    private const val FIRST_WAIT_MILLIS = 30_000L
    private const val MAX_WAIT_MILLIS = 15 * 60_000L

    /** Lựa chọn "Tự khoá sau khi rời app". */
    val TIMEOUT_OPTIONS = listOf(0L, 30_000L, 60_000L, 5 * 60_000L)

    /** Chỉ mời dùng vân tay khi đã bật PIN, người dùng đã bật vân tay và máy đang có vân tay đăng ký. */
    fun canUseBiometric(state: AppLockState, deviceReady: Boolean): Boolean =
        state.enabled && state.biometricEnabled && deviceReady

    fun isValidPin(pin: String): Boolean = pin.length in MIN_PIN..MAX_PIN && pin.all { it in '0'..'9' }

    /** Sai tới lần thứ [FREE_ATTEMPTS] ⇒ chờ 30 giây, mỗi lần sai thêm chờ gấp đôi, tối đa 15 phút. */
    fun lockoutMillis(failedAttempts: Int): Long {
        if (failedAttempts < FREE_ATTEMPTS) return 0
        val doublings = (failedAttempts - FREE_ATTEMPTS).coerceAtMost(MAX_DOUBLINGS)
        return (FIRST_WAIT_MILLIS shl doublings).coerceAtMost(MAX_WAIT_MILLIS)
    }

    fun attemptsLeft(failedAttempts: Int): Int = (FREE_ATTEMPTS - failedAttempts).coerceAtLeast(0)

    /** Quay lại app sau khi ở nền ít nhất [timeoutMillis] ⇒ khoá lại. Đồng hồ lùi (now < backgroundAt) cũng khoá. */
    fun shouldRelock(enabled: Boolean, backgroundAt: Long?, now: Long, timeoutMillis: Long): Boolean =
        enabled && backgroundAt != null && (now - backgroundAt >= timeoutMillis || now < backgroundAt)

    private const val MAX_DOUBLINGS = 10
}
