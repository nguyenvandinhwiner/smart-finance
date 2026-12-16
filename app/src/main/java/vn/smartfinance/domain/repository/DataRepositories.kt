package vn.smartfinance.domain.repository

import kotlinx.coroutines.flow.Flow
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.domain.model.DriveSyncSettings
import vn.smartfinance.domain.model.ImportReport
import vn.smartfinance.domain.model.StorageMode
import vn.smartfinance.domain.model.SyncReport

/*
 * Tài liệu nguồn/đích được truyền dưới dạng chuỗi URI (content://…) do người dùng chọn qua
 * Storage Access Framework; tầng data tự mở luồng — domain không phụ thuộc Android.
 */

/** Nhập/xuất `finance_assist_records.xlsx` (11 cột chuẩn). */
interface ExcelRepository {
    suspend fun importXlsx(profileId: Long, sourceUri: String): AppResult<ImportReport>
    /** Xuất mọi giao dịch CONFIRMED của hồ sơ; trả về số dòng đã ghi. */
    suspend fun exportXlsx(profileId: Long, targetUri: String): AppResult<Int>
}

/** Sao lưu/khôi phục toàn bộ CSDL thành tệp `.zip` mã hoá bằng mật khẩu (chuyển máy mới). */
interface DatabaseBackupRepository {
    suspend fun backup(targetUri: String, password: CharArray): AppResult<Unit>
    /** Thay CSDL hiện tại; sau khi thành công ứng dụng PHẢI khởi động lại. */
    suspend fun restore(sourceUri: String, password: CharArray): AppResult<Unit>

    companion object {
        const val MIN_PASSWORD_LENGTH = 8
    }
}

/** Đồng bộ tệp Excel lên Google Drive cá nhân của người dùng, xoay vòng giữ đúng 1 bản backup. */
interface CloudSyncRepository {
    fun observeSettings(): Flow<DriveSyncSettings>
    suspend fun setStorageMode(mode: StorageMode): AppResult<Unit>
    suspend fun setFolderPath(path: String): AppResult<Unit>
    /** Gọi sau khi người dùng đã cấp quyền: kiểm tra token, ghi nhận tài khoản, tạo sẵn thư mục. */
    suspend fun connect(accountEmail: String?): AppResult<Unit>
    suspend fun disconnect(): AppResult<Unit>
    suspend fun syncNow(profileId: Long): AppResult<SyncReport>
    /** Tải tệp Excel hiện tại trên Drive về và nhập (có chống trùng). */
    suspend fun importFromDrive(profileId: Long): AppResult<ImportReport>
}
