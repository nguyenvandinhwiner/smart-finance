package vn.smartfinance.core.logging

import android.util.Log
import vn.smartfinance.BuildConfig

/**
 * Điểm log duy nhất: chỉ hoạt động ở bản debug và chỉ ghi tên lớp lỗi — không bao giờ ghi message
 * (có thể chứa số tiền, số tài khoản, nội dung thông báo ngân hàng).
 */
object AppLogger {
    fun w(tag: String, event: String, error: Throwable? = null) {
        if (!BuildConfig.DEBUG) return
        Log.w(tag, error?.let { "$event (${it.javaClass.simpleName})" } ?: event)
    }
}
