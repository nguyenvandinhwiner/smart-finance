package vn.smartfinance.data.ai

import kotlinx.coroutines.delay
import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult

/**
 * Máy chủ AI quá tải (500/502/503/504, Claude 529) thường chỉ thoáng qua: thử lại model đó sau [waitMillis],
 * vẫn lỗi thì chuyển sang model kế tiếp (vd model phân tích → model nhanh) trước khi bỏ cuộc.
 * Lỗi khác (key sai, 429, mất mạng…) trả về ngay để AiOrchestrator xử lý.
 */
object OverloadRetry {
    const val ATTEMPTS_PER_MODEL = 2
    private const val WAIT_MILLIS = 2_000L

    suspend fun <T> run(
        models: List<String>,
        waitMillis: Long = WAIT_MILLIS,
        call: suspend (model: String) -> AppResult<T>,
    ): AppResult<T> {
        var last: AppResult<T> = AppResult.Failure(AppError.NotFound)
        for (model in models) {
            repeat(ATTEMPTS_PER_MODEL) { attempt ->
                if (attempt > 0) delay(waitMillis)
                last = call(model)
                if (!last.isOverloaded()) return last
            }
        }
        return last
    }

    fun AppResult<*>.isOverloaded(): Boolean =
        this is AppResult.Failure && error.let { it is AppError.Network && it.code in OVERLOADED }

    private val OVERLOADED = setOf(500, 502, 503, 504, 529)
}
