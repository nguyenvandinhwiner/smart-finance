package vn.smartfinance.data.local

import androidx.room.migration.Migration

/**
 * Quy tắc migration (KHÔNG BAO GIỜ dùng fallbackToDestructiveMigration):
 * 1. Tăng [AppDatabase.VERSION], build để Room xuất `schemas/<N>.json`, commit file đó.
 * 2. Thay đổi đơn giản (thêm bảng/cột có default) → ưu tiên `@AutoMigration(from, to)` trong @Database.
 * 3. Đổi tên/xoá cột, đổi kiểu, tách bảng → viết `Migration(from, to)` thủ công và thêm vào [ALL].
 * 4. Mỗi migration có test bằng `MigrationTestHelper` (androidTest) đọc schema đã xuất.
 * 5. Không đổi tên hằng enum đã lưu trong DB nếu không có migration cập nhật dữ liệu.
 */
object AppMigrations {
    val ALL: Array<Migration> = arrayOf(Migration3To4())
}
