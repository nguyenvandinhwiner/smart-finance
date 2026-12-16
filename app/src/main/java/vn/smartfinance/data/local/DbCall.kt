package vn.smartfinance.data.local

import android.database.sqlite.SQLiteConstraintException
import android.database.sqlite.SQLiteException
import kotlinx.coroutines.CancellationException
import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult

/**
 * Bọc mọi thao tác ghi DB: không để exception thoát khỏi tầng data.
 * Không log nội dung lỗi (có thể chứa dữ liệu tài chính).
 */
internal suspend fun <T> dbCall(block: suspend () -> T): AppResult<T> = try {
    AppResult.Success(block())
} catch (e: CancellationException) {
    throw e
} catch (e: SQLiteConstraintException) {
    AppResult.Failure(AppError.Duplicate)
} catch (e: SQLiteException) {
    AppResult.Failure(AppError.Storage(e))
} catch (e: Exception) {
    AppResult.Failure(AppError.Unknown(e))
}

/** Dùng cho UPDATE/DELETE: 0 dòng bị ảnh hưởng ⇒ NotFound (sai id hoặc khác profile). */
internal fun Int.requireAffected(): AppResult<Unit> =
    if (this > 0) AppResult.Success(Unit) else AppResult.Failure(AppError.NotFound)

internal fun AppResult<Int>.toUnitResult(): AppResult<Unit> = when (this) {
    is AppResult.Success -> data.requireAffected()
    is AppResult.Failure -> this
}
