package vn.smartfinance.domain.model

/** 3 nhóm kế toán của tài khoản. */
enum class AccountType { WALLET, SAVING, DEBT_BOOK }

/**
 * Loại danh mục. Dấu của `amount` là nguồn sự thật cho thu/chi;
 * `kind` dùng để phân nhóm báo cáo và nhận diện giao dịch nợ.
 */
enum class CategoryKind {
    EXPENSE, INCOME, LEND, COLLECT_DEBT, BORROW, REPAY_DEBT, ADJUSTMENT;

    val isDebt: Boolean get() = this == LEND || this == COLLECT_DEBT || this == BORROW || this == REPAY_DEBT
}

enum class TransactionStatus { CONFIRMED, PENDING_NOTE }

enum class TransactionSource { MANUAL, IMPORT, NOTIFICATION, OCR, AI }

enum class BudgetPeriod { WEEKLY, MONTHLY, YEARLY }

enum class RecurrenceUnit { DAY, WEEK, MONTH, YEAR }

/** Mục đích sử dụng chọn ở Onboarding; lưu theo hồ sơ (TEXT). */
enum class ProfilePurpose { PERSONAL, FAMILY, GROUP_FUND }

/** Nơi lưu dữ liệu: chỉ trên máy, hoặc kèm đồng bộ tệp Excel lên Google Drive của người dùng. */
enum class StorageMode { OFFLINE, GOOGLE_DRIVE }

/** Bộ danh mục mẫu trong `assets/default_categories.json`. */
enum class CategorySet(val id: String) { BASIC("basic"), DETAILED("detailed") }

/** Các phân hệ nâng cao bật/tắt độc lập theo từng hồ sơ. Thêm cờ = thêm hằng (lưu TEXT, không cần Migration). */
enum class AppFeature(val defaultEnabled: Boolean) {
    DEBT_BOOK(true),
    INVESTMENT(true),
    FIRE_TRACKER(true),
    /** Gợi ý danh mục cha–con & ngân sách bằng AI (D100); thay "Gợi ý cắt giảm" đã gỡ. */
    SMART_SUGGESTIONS(true),
    BANK_NOTIFICATION_SCAN(false),
    DRIVE_SYNC(false),
}
