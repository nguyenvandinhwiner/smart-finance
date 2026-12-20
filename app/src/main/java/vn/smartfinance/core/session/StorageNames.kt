package vn.smartfinance.core.session

import vn.smartfinance.domain.auth.UserAccount

/**
 * Tên tệp lưu trữ riêng của một tài khoản đăng nhập (D99): CSDL Room, DataStore cài đặt, kho khoá bí mật,
 * cài đặt khoá PIN và thư mục ảnh đính kèm. [database] = null ⇒ chưa đăng nhập: dùng CSDL tạm trong bộ nhớ.
 */
data class StorageNames(
    val database: String?,
    val preferences: String,
    val secureStore: String,
    val appLock: String,
    val attachments: String,
) {
    companion object {
        /** Hậu tố "" = tài khoản đầu tiên nhận lại dữ liệu đang có trên máy từ trước khi có đăng nhập (tên tệp cũ). */
        fun forSuffix(suffix: String) = StorageNames(
            database = "smart_finance$suffix.db",
            preferences = "app_prefs$suffix",
            secureStore = "secure_store$suffix",
            appLock = "app_lock$suffix",
            attachments = "attachments$suffix",
        )

        val SIGNED_OUT = StorageNames(
            database = null,
            preferences = "app_prefs_guest",
            secureStore = "secure_store_guest",
            appLock = "app_lock_guest",
            attachments = "attachments_guest",
        )

        /** Tên tệp CSDL trước khi có đăng nhập — có tệp này ⇒ tài khoản đầu tiên nhận dữ liệu cũ. */
        const val LEGACY_DATABASE = "smart_finance.db"
    }
}

/**
 * Phiên của tiến trình hiện tại, cố định từ lúc app khởi động đến khi tắt: đăng nhập/đăng xuất ghi phiên mới
 * rồi khởi động lại app, nên mọi thành phần (Room, DataStore, worker) luôn dùng cùng một bộ tệp.
 */
data class ActiveSession(
    val account: UserAccount?,
    val storage: StorageNames,
    /** Vừa đăng nhập bằng mật khẩu (trong tiến trình trước) ⇒ không bắt nhập thêm mã PIN ngay. */
    val justSignedIn: Boolean = false,
    /** Thư mục Drive mặc định khi tài khoản chưa tự chọn. */
    val defaultDriveFolder: String,
) {
    val signedIn: Boolean get() = account != null
}
