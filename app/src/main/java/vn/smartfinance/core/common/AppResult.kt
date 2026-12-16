package vn.smartfinance.core.common

/** Kết quả an toàn cho mọi thao tác IO/DB/mạng: không để exception thoát khỏi tầng data. */
sealed interface AppResult<out T> {
    data class Success<T>(val data: T) : AppResult<T>
    data class Failure(val error: AppError) : AppResult<Nothing>
}

sealed interface AppError {
    /** Trùng giao dịch (dedupHash) hoặc trùng tên duy nhất. */
    data object Duplicate : AppError
    data object NotFound : AppError
    data class Validation(val reason: String) : AppError
    data class Storage(val cause: Throwable) : AppError
    /** Lỗi mạng/HTTP khi gọi dịch vụ ngoài (Drive…). `code` = mã HTTP nếu có. */
    data class Network(val code: Int? = null, val cause: Throwable? = null) : AppError
    /** Cần người dùng cấp (lại) quyền truy cập, ví dụ Google Drive. */
    data object AuthRequired : AppError
    data class Unknown(val cause: Throwable) : AppError
}

fun <T> AppResult<T>.getOrNull(): T? = (this as? AppResult.Success)?.data

inline fun <T, R> AppResult<T>.map(transform: (T) -> R): AppResult<R> = when (this) {
    is AppResult.Success -> AppResult.Success(transform(data))
    is AppResult.Failure -> this
}

inline fun <T, R> AppResult<T>.flatMap(transform: (T) -> AppResult<R>): AppResult<R> = when (this) {
    is AppResult.Success -> transform(data)
    is AppResult.Failure -> this
}
