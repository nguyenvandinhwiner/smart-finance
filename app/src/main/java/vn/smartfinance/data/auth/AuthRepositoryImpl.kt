package vn.smartfinance.data.auth

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.core.logging.AppLogger
import vn.smartfinance.core.security.PinHasher
import vn.smartfinance.core.security.SecureKeyStore
import vn.smartfinance.core.session.AccountRegistry
import vn.smartfinance.core.session.ActiveSession
import vn.smartfinance.core.session.StorageNames
import vn.smartfinance.domain.auth.AccountPolicy
import vn.smartfinance.domain.auth.AuthRepository
import vn.smartfinance.domain.auth.LoginResult
import vn.smartfinance.domain.auth.UserAccount
import vn.smartfinance.domain.security.AppLockPolicy
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Bản băm mật khẩu (PBKDF2, cùng tham số với mã PIN) lưu trong kho khoá riêng [AUTH_SECURE_STORE], không gắn
 * với tài khoản nào nên đọc được khi chưa đăng nhập. Nhập sai nhiều lần ⇒ chờ theo [AppLockPolicy.lockoutMillis].
 */
@Singleton
class AuthRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val session: ActiveSession,
) : AuthRepository {

    private val registry = AccountRegistry(context)
    private val secrets = SecureKeyStore(context, AUTH_SECURE_STORE)
    private val mutex = Mutex()

    override val current: UserAccount? get() = session.account

    override suspend fun hasAccounts(): Boolean = withContext(Dispatchers.IO) { registry.all().isNotEmpty() }

    override suspend fun hasUnclaimedData(): Boolean = withContext(Dispatchers.IO) { unclaimedData() }

    override suspend fun register(username: String, password: String): AppResult<UserAccount> = mutex.withLock {
        AccountPolicy.usernameError(username)?.let { return AppResult.Failure(AppError.Validation(it)) }
        AccountPolicy.passwordError(password)?.let { return AppResult.Failure(AppError.Validation(it)) }
        withContext(Dispatchers.IO) {
            if (registry.find(username) != null) return@withContext AppResult.Failure(AppError.Validation("Tên đăng nhập đã có trên máy này"))
            val hash = withContext(Dispatchers.Default) { PinHasher.hash(password) }
            val entry = registry.add(username, claimsLegacyData = unclaimedData())
                ?: return@withContext AppResult.Failure(AppError.Validation("Không lưu được tài khoản"))
            when (val saved = secrets.put(secretName(entry.account.id), hash)) {
                is AppResult.Failure -> saved
                is AppResult.Success -> startSession(entry.account)
            }
        }
    }

    override suspend fun login(username: String, password: String, now: Long): LoginResult = mutex.withLock {
        withContext(Dispatchers.IO) {
            val entry = registry.find(username) ?: return@withContext LoginResult.Wrong(null)
            val id = entry.account.id
            val until = registry.lockedUntil(id)
            if (now < until) return@withContext LoginResult.LockedOut(until)
            val stored = secrets.get(secretName(id)) ?: run {
                AppLogger.w(TAG, "hash_unreadable")
                return@withContext LoginResult.Failed("Không đọc được mật khẩu đã lưu trên máy này")
            }
            val ok = withContext(Dispatchers.Default) { PinHasher.verify(password, stored) }
            val failed = if (ok) 0 else registry.failedAttempts(id) + 1
            val wait = AppLockPolicy.lockoutMillis(failed)
            registry.setAttempts(id, failed, if (wait > 0) now + wait else 0)
            when {
                ok -> when (val started = startSession(entry.account)) {
                    is AppResult.Success -> LoginResult.Success(started.data)
                    is AppResult.Failure -> LoginResult.Failed("Không lưu được phiên đăng nhập")
                }
                wait > 0 -> LoginResult.LockedOut(now + wait)
                else -> LoginResult.Wrong(AppLockPolicy.attemptsLeft(failed))
            }
        }
    }

    override suspend fun logout(): AppResult<Unit> = withContext(Dispatchers.IO) {
        if (registry.endSession()) AppResult.Success(Unit) else AppResult.Failure(AppError.Validation("Không đăng xuất được, thử lại"))
    }

    private fun startSession(account: UserAccount): AppResult<UserAccount> =
        if (registry.startSession(account.id, System.currentTimeMillis())) AppResult.Success(account)
        else AppResult.Failure(AppError.Validation("Không lưu được phiên đăng nhập"))

    /** Còn tệp CSDL tên cũ mà chưa tài khoản nào dùng hậu tố "" ⇒ dữ liệu từ trước khi có đăng nhập. */
    private fun unclaimedData(): Boolean =
        registry.all().none { it.suffix.isEmpty() } && context.getDatabasePath(StorageNames.LEGACY_DATABASE).exists()

    private fun secretName(id: Long) = "account_password_$id"

    private companion object {
        const val TAG = "Auth"
        const val AUTH_SECURE_STORE = "secure_store_auth"
    }
}
