package vn.smartfinance.data.local

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase
import vn.smartfinance.data.local.dao.AccountDao
import vn.smartfinance.data.local.dao.AiProviderConfigDao
import vn.smartfinance.data.local.dao.AttachmentDao
import vn.smartfinance.data.local.dao.BudgetDao
import vn.smartfinance.data.local.dao.CategoryDao
import vn.smartfinance.data.local.dao.FeatureConfigDao
import vn.smartfinance.data.local.dao.InvestmentDao
import vn.smartfinance.data.local.dao.InvestmentSnapshotDao
import vn.smartfinance.data.local.dao.ProfileDao
import vn.smartfinance.data.local.dao.RecurringDao
import vn.smartfinance.data.local.dao.SheetSyncDao
import vn.smartfinance.data.local.dao.TransactionDao
import vn.smartfinance.data.local.entity.AccountEntity
import vn.smartfinance.data.local.entity.AiProviderConfigEntity
import vn.smartfinance.data.local.entity.AppFeatureConfigEntity
import vn.smartfinance.data.local.entity.AttachmentEntity
import vn.smartfinance.data.local.entity.BudgetEntity
import vn.smartfinance.data.local.entity.CategoryEntity
import vn.smartfinance.data.local.entity.InvestmentEntity
import vn.smartfinance.data.local.entity.InvestmentSnapshotEntity
import vn.smartfinance.data.local.entity.ProfileEntity
import vn.smartfinance.data.local.entity.RecurringEntity
import vn.smartfinance.data.local.entity.SheetSyncEntity
import vn.smartfinance.data.local.entity.TransactionEntity

/**
 * Schema JSON được xuất vào `app/schemas/` sau mỗi lần build — commit cùng code.
 * Tăng `version` ⇒ bắt buộc thêm Migration vào [AppMigrations.ALL] (xem file đó).
 */
@Database(
    entities = [
        ProfileEntity::class,
        AccountEntity::class,
        CategoryEntity::class,
        TransactionEntity::class,
        BudgetEntity::class,
        RecurringEntity::class,
        AppFeatureConfigEntity::class,
        AiProviderConfigEntity::class,
        InvestmentEntity::class,
        AttachmentEntity::class,
        InvestmentSnapshotEntity::class,
        SheetSyncEntity::class,
    ],
    version = AppDatabase.VERSION,
    exportSchema = true,
    // v2: thêm bảng investments (Bước 7); v3: investments.symbol + priceAt (tự cập nhật giá).
    // v4: bảng transaction_attachments + gộp tiết kiệm đầu tư vào sổ Tiết Kiệm (Migration3To4 viết tay).
    // v5: bảng investment_snapshots — giá trị đầu tư chốt cuối tháng (D87).
    // v6: bảng sheet_sync_queue — hàng đợi đẩy giao dịch lên Google Sheets (D105).
    // Thay đổi chỉ thêm bảng/cột ⇒ AutoMigration; còn lại viết Migration tay.
    autoMigrations = [
        AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3), AutoMigration(from = 4, to = 5),
        AutoMigration(from = 5, to = 6),
    ],
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun profileDao(): ProfileDao
    abstract fun accountDao(): AccountDao
    abstract fun categoryDao(): CategoryDao
    abstract fun transactionDao(): TransactionDao
    abstract fun budgetDao(): BudgetDao
    abstract fun recurringDao(): RecurringDao
    abstract fun featureConfigDao(): FeatureConfigDao
    abstract fun aiProviderConfigDao(): AiProviderConfigDao
    abstract fun investmentDao(): InvestmentDao
    abstract fun attachmentDao(): AttachmentDao
    abstract fun investmentSnapshotDao(): InvestmentSnapshotDao
    abstract fun sheetSyncDao(): SheetSyncDao

    companion object {
        const val VERSION = 6
    }
}
