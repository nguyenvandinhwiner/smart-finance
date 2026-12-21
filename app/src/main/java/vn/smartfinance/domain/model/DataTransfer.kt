package vn.smartfinance.domain.model

/** Kết quả nhập tệp Excel: số dòng đã thêm, bỏ qua vì trùng, đã sửa lệch cột và dòng cần xem lại. */
data class ImportReport(
    val inserted: Int,
    val skippedDuplicates: Int,
    val repairedRows: Int,
    val createdAccounts: List<String>,
    val createdCategories: List<String>,
    val issues: List<ImportIssue>,
    /** Ví/sổ tiết kiệm được khôi phục cài đặt (loại, lãi suất, kỳ hạn…) từ sheet "Tài Khoản". */
    val restoredAccounts: Int = 0,
    /** Khoản đầu tư thêm từ sheet "Đầu Tư" (khoản đã có thì bỏ qua). */
    val restoredInvestments: Int = 0,
    /** Danh mục thêm mới/đưa về đúng nhóm cha từ sheet "Danh Mục". */
    val restoredCategories: Int = 0,
    /** Ngân sách thêm/cập nhật từ sheet "Ngân Sách". */
    val restoredBudgets: Int = 0,
)

/** Dòng không nhập được; chỉ chứa số dòng và lý do, không chứa nội dung giao dịch. */
data class ImportIssue(val rowNumber: Int, val reason: String)

/** Trạng thái đồng bộ Google Drive hiển thị ở màn Dữ Liệu. */
data class DriveSyncSettings(
    val storageMode: StorageMode = StorageMode.OFFLINE,
    val folderPath: String = DEFAULT_DRIVE_FOLDER,
    val accountEmail: String? = null,
    val lastSyncAt: Long? = null,
    /** Người dùng đã chủ động đăng xuất: các màn hình hiển thị số liệu về 0 tới khi đăng nhập lại (dữ liệu trên máy giữ nguyên). */
    val signedOut: Boolean = false,
) {
    /** Tự đồng bộ 15 phút sau giao dịch mới chỉ khi đang kết nối Drive và chưa đăng xuất (D109). */
    val autoSyncEnabled: Boolean get() = storageMode == StorageMode.GOOGLE_DRIVE && !signedOut

    companion object {
        const val DEFAULT_DRIVE_FOLDER = "Tai chinh va dau tu/tai chinh ca nhan"
    }
}

/** Kết quả một lần đồng bộ: số giao dịch đã tải lên và số bản backup cũ đã xoá. */
data class SyncReport(val exportedRows: Int, val deletedOldBackups: Int)
