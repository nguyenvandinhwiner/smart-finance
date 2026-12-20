package vn.smartfinance.core.google

import android.accounts.Account
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.common.api.Scope

/**
 * Cấu hình Google Drive dùng chung cho UI (xin quyền) và data (gọi API).
 * Chỉ xin `drive.file`: ứng dụng chỉ thấy tệp/thư mục do chính nó tạo — không đọc được Drive khác của người dùng.
 * Cần đăng ký OAuth client loại Android (package + SHA-1) trên Google Cloud Console; không có secret trong mã nguồn.
 */
object DriveConfig {
    const val SCOPE_DRIVE_FILE = "https://www.googleapis.com/auth/drive.file"
    const val GOOGLE_ACCOUNT_TYPE = "com.google"

    /** Có [email] thì gắn đúng tài khoản đó — sau khi đổi tài khoản, token không bị lấy nhầm của tài khoản cũ. */
    fun authorizationRequest(email: String?): AuthorizationRequest = AuthorizationRequest.builder()
        .setRequestedScopes(listOf(Scope(SCOPE_DRIVE_FILE)))
        .apply { email?.let { setAccount(Account(it, GOOGLE_ACCOUNT_TYPE)) } }
        .build()
}
