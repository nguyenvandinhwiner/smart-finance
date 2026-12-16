package vn.smartfinance.domain.model

/** Kết quả nhập tệp Excel: số dòng đã thêm, bỏ qua vì trùng, đã sửa lệch cột và dòng cần xem lại. */
data class ImportReport(
    val inserted: Int,
    val skippedDuplicates: Int,
    val repairedRows: Int,
    val createdAccounts: List<String>,
    val createdCategories: List<String>,
    val issues: List<ImportIssue>,
)

/** Dòng không nhập được; chỉ chứa số dòng và lý do, không chứa nội dung giao dịch. */
data class ImportIssue(val rowNumber: Int, val reason: String)

/** Trạng thái đồng bộ Google Drive hiển thị ở màn Dữ Liệu. */
data class DriveSyncSettings(
    val storageMode: StorageMode = StorageMode.OFFLINE,
    val folderPath: String = DEFAULT_DRIVE_FOLDER,
    val accountEmail: String? = null,
    val lastSyncAt: Long? = null,
) {
    companion object {
        const val DEFAULT_DRIVE_FOLDER = "Tai chinh va dau tu/tai chinh ca nhan"
    }
}

/** Kết quả một lần đồng bộ: số giao dịch đã tải lên và số bản backup cũ đã xoá. */
data class SyncReport(val exportedRows: Int, val deletedOldBackups: Int)
