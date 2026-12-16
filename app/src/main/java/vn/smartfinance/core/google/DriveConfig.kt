package vn.smartfinance.core.google

/**
 * Cấu hình Google Drive dùng chung cho UI (xin quyền) và data (gọi API).
 * Chỉ xin `drive.file`: ứng dụng chỉ thấy tệp/thư mục do chính nó tạo — không đọc được Drive khác của người dùng.
 * Cần đăng ký OAuth client loại Android (package + SHA-1) trên Google Cloud Console; không có secret trong mã nguồn.
 */
object DriveConfig {
    const val SCOPE_DRIVE_FILE = "https://www.googleapis.com/auth/drive.file"
}
