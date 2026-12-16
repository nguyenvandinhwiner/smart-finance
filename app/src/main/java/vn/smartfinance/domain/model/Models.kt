package vn.smartfinance.domain.model

/** Tiền luôn là Long theo đơn vị nhỏ nhất (VND = đồng). Thời gian là epoch millis. */

data class Profile(
    val id: Long = 0,
    val name: String,
    val currency: String = "VND",
    val purpose: ProfilePurpose = ProfilePurpose.PERSONAL,
    val createdAt: Long,
)

data class Account(
    val id: Long = 0,
    val profileId: Long,
    val name: String,
    val type: AccountType,
    val initialBalance: Long = 0,
    val currency: String = "VND",
    /** Lãi suất năm theo basis point (6.5%/năm = 650). Chỉ dùng cho SAVING. */
    val interestRateBps: Int? = null,
    val termMonths: Int? = null,
    val maturityAt: Long? = null,
    val color: String? = null,
    val icon: String? = null,
    val archived: Boolean = false,
    val sortOrder: Int = 0,
)

data class Category(
    val id: Long = 0,
    val profileId: Long,
    val parentId: Long? = null,
    val name: String,
    val kind: CategoryKind,
    val color: String,
    val icon: String,
    val hidden: Boolean = false,
    val sortOrder: Int = 0,
)

/** Khớp 11 cột của `finance_assist_records.xlsx` (xem ARCHITECTURE.md §3). */
data class Transaction(
    val id: Long = 0,
    val profileId: Long,
    val timestamp: Long,
    val amount: Long,
    val currency: String = "VND",
    val walletId: Long,
    val categoryId: Long,
    val excludeFromReport: Boolean = false,
    val event: String? = null,
    val note: String? = null,
    val linkedTransactionCode: String? = null,
    val transactionType: String? = null,
    val personName: String? = null,
    val status: TransactionStatus = TransactionStatus.CONFIRMED,
    val source: TransactionSource = TransactionSource.MANUAL,
    val dedupHash: String? = null,
)

data class Budget(
    val id: Long = 0,
    val profileId: Long,
    /** null = ngân sách tổng cho toàn hồ sơ. */
    val categoryId: Long?,
    val limitAmount: Long,
    val period: BudgetPeriod = BudgetPeriod.MONTHLY,
    val startAt: Long,
    val rollover: Boolean = false,
)

data class Recurring(
    val id: Long = 0,
    val profileId: Long,
    val accountId: Long,
    val categoryId: Long,
    val amount: Long,
    val note: String? = null,
    val unit: RecurrenceUnit = RecurrenceUnit.MONTH,
    val interval: Int = 1,
    val nextRunAt: Long,
    val endAt: Long? = null,
    val active: Boolean = true,
)

/** Cấu hình nhà cung cấp AI theo hồ sơ. API key KHÔNG nằm ở đây mà trong Keystore (Bước 5). */
data class AiProviderConfig(
    val profileId: Long,
    val providerId: String,
    val modelId: String,
    val enabled: Boolean = false,
    val priority: Int = 0,
)
