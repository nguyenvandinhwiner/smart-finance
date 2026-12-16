package vn.smartfinance.data.backup

import kotlinx.serialization.Serializable
import vn.smartfinance.data.excel.RecordColumns

@Serializable
data class DriveFile(val id: String, val name: String, val modifiedTime: String? = null)

/**
 * Lập kế hoạch xoay vòng sau khi đã tải bản mới lên (dưới tên tạm) — Kotlin thuần để kiểm thử.
 * Kết quả cuối: đúng 1 `finance_assist_records.xlsx` (bản mới) + tối đa 1 `..._backup.xlsx` (bản liền trước).
 * Tải lên TRƯỚC rồi mới đổi tên/xoá ⇒ lỗi giữa chừng không bao giờ làm mất bản dữ liệu nào;
 * lần đồng bộ sau lập lại kế hoạch từ trạng thái thực tế (idempotent).
 */
object DriveRotation {
    const val CURRENT = RecordColumns.FILE_NAME
    const val BACKUP = "finance_assist_records_backup.xlsx"
    const val UPLOADING = "finance_assist_records.uploading.xlsx"

    sealed interface Op {
        data class Rename(val fileId: String, val newName: String) : Op
        data class Delete(val fileId: String) : Op
    }

    fun plan(files: List<DriveFile>, uploadedId: String): List<Op> {
        val others = files.filter { it.id != uploadedId }
        // modifiedTime dạng RFC 3339 UTC ⇒ so sánh chuỗi đúng thứ tự thời gian.
        val currents = others.filter { it.name == CURRENT }.sortedByDescending { it.modifiedTime.orEmpty() }
        val backups = others.filter { it.name == BACKUP }.sortedByDescending { it.modifiedTime.orEmpty() }
        val staleUploads = others.filter { it.name == UPLOADING }

        val ops = ArrayList<Op>()
        val newest = currents.firstOrNull()
        if (newest != null) {
            ops += Op.Rename(newest.id, BACKUP)
            ops += (currents.drop(1) + backups).map { Op.Delete(it.id) }
        } else {
            ops += backups.drop(1).map { Op.Delete(it.id) }
        }
        ops += staleUploads.map { Op.Delete(it.id) }
        ops += Op.Rename(uploadedId, CURRENT)
        return ops
    }
}
