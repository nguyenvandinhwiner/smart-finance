package vn.smartfinance.data.security

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.core.logging.AppLogger
import vn.smartfinance.core.security.PinHasher
import vn.smartfinance.core.security.SecureKeyStore
import vn.smartfinance.core.session.ActiveSession
import vn.smartfinance.domain.security.AppLockPolicy
import vn.smartfinance.domain.security.AppLockRepository
import vn.smartfinance.domain.security.AppLockState
import vn.smartfinance.domain.security.UnlockResult
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Cờ bật/tắt, thời gian tự khoá và bộ đếm sai nằm trong SharedPreferences riêng (loại khỏi backup);
 * bản băm PIN nằm trong [SecureKeyStore] (mã hoá Keystore) ⇒ chép tệp prefs ra ngoài cũng không dò được PIN.
 * Mở app lần đầu trong tiến trình luôn ở trạng thái khoá nếu đã bật (trừ ngay sau khi đăng nhập bằng mật khẩu).
 */
@Singleton
class AppLockRepositoryImpl @Inject constructor(
    @ApplicationContext context: Context,
    private val secrets: SecureKeyStore,
    session: ActiveSession,
) : AppLockRepository {

    /** Mã PIN riêng từng tài khoản đăng nhập (D99). */
    private val prefs = context.getSharedPreferences(session.storage.appLock, Context.MODE_PRIVATE)
    private val mutex = Mutex()
    private var backgroundAt: Long? = null

    private val _state = MutableStateFlow(
        prefs.getBoolean(KEY_ENABLED, false).let { enabled ->
            AppLockState(
                enabled = enabled,
                // Vừa đăng nhập bằng mật khẩu ⇒ không hỏi PIN ngay lần mở này.
                locked = enabled && !session.justSignedIn,
                biometricEnabled = enabled && prefs.getBoolean(KEY_BIOMETRIC, false),
                timeoutMillis = prefs.getLong(KEY_TIMEOUT, AppLockPolicy.DEFAULT_TIMEOUT_MILLIS),
                failedAttempts = prefs.getInt(KEY_FAILED, 0),
                lockedUntil = prefs.getLong(KEY_LOCKED_UNTIL, 0),
            )
        },
    )
    override val state: StateFlow<AppLockState> = _state.asStateFlow()

    override suspend fun unlock(pin: String, now: Long): UnlockResult = mutex.withLock {
        val result = check(pin, now)
        if (result == UnlockResult.Success) _state.update { it.copy(locked = false) }
        result
    }

    override suspend fun setPin(pin: String): AppResult<Unit> = mutex.withLock {
        if (!AppLockPolicy.isValidPin(pin)) return AppResult.Failure(AppError.Validation("Mã PIN gồm 4–8 chữ số"))
        val hash = withContext(Dispatchers.Default) { PinHasher.hash(pin) }
        when (val saved = secrets.put(SECRET_NAME, hash)) {
            is AppResult.Failure -> saved
            is AppResult.Success -> {
                prefs.edit().putBoolean(KEY_ENABLED, true).putInt(KEY_FAILED, 0).putLong(KEY_LOCKED_UNTIL, 0).apply()
                _state.update { it.copy(enabled = true, locked = false, failedAttempts = 0, lockedUntil = 0) }
                saved
            }
        }
    }

    override suspend fun disable(currentPin: String, now: Long): UnlockResult = mutex.withLock {
        val result = check(currentPin, now)
        if (result == UnlockResult.Success) {
            secrets.remove(SECRET_NAME)
            prefs.edit().putBoolean(KEY_ENABLED, false).putBoolean(KEY_BIOMETRIC, false).apply()
            _state.update { it.copy(enabled = false, locked = false, biometricEnabled = false) }
        }
        result
    }

    override fun unlockWithBiometric() {
        if (!_state.value.biometricEnabled) return
        prefs.edit().putInt(KEY_FAILED, 0).putLong(KEY_LOCKED_UNTIL, 0).apply()
        _state.update { it.copy(locked = false, failedAttempts = 0, lockedUntil = 0) }
    }

    override fun setBiometricEnabled(enabled: Boolean) {
        val value = enabled && _state.value.enabled
        prefs.edit().putBoolean(KEY_BIOMETRIC, value).apply()
        _state.update { it.copy(biometricEnabled = value) }
    }

    override fun setTimeout(millis: Long) {
        prefs.edit().putLong(KEY_TIMEOUT, millis).apply()
        _state.update { it.copy(timeoutMillis = millis) }
    }

    override fun onBackground(now: Long) {
        if (_state.value.enabled && !_state.value.locked) backgroundAt = now
    }

    override fun onForeground(now: Long) {
        val s = _state.value
        if (AppLockPolicy.shouldRelock(s.enabled, backgroundAt, now, s.timeoutMillis)) _state.update { it.copy(locked = true) }
        backgroundAt = null
    }

    /** Kiểm tra mã + cập nhật bộ đếm sai. Gọi trong [mutex]. */
    private suspend fun check(pin: String, now: Long): UnlockResult {
        val s = _state.value
        if (now < s.lockedUntil) return UnlockResult.LockedOut(s.lockedUntil)
        val stored = secrets.get(SECRET_NAME) ?: run {
            AppLogger.w(TAG, "pin_unreadable")
            return UnlockResult.Unavailable
        }
        val ok = withContext(Dispatchers.Default) { PinHasher.verify(pin, stored) }
        val failed = if (ok) 0 else s.failedAttempts + 1
        val wait = AppLockPolicy.lockoutMillis(failed)
        val until = if (wait > 0) now + wait else 0
        prefs.edit().putInt(KEY_FAILED, failed).putLong(KEY_LOCKED_UNTIL, until).apply()
        _state.update { it.copy(failedAttempts = failed, lockedUntil = until) }
        return when {
            ok -> UnlockResult.Success
            wait > 0 -> UnlockResult.LockedOut(until)
            else -> UnlockResult.Wrong(AppLockPolicy.attemptsLeft(failed))
        }
    }

    private companion object {
        const val TAG = "AppLock"
        const val SECRET_NAME = "app_lock_pin_hash"
        const val KEY_ENABLED = "enabled"
        const val KEY_TIMEOUT = "timeout_ms"
        const val KEY_BIOMETRIC = "biometric"
        const val KEY_FAILED = "failed_attempts"
        const val KEY_LOCKED_UNTIL = "locked_until"
    }
}
