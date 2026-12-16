package vn.smartfinance.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import vn.smartfinance.domain.model.AccountType
import vn.smartfinance.domain.model.AppFeature
import vn.smartfinance.domain.model.BudgetPeriod
import vn.smartfinance.domain.model.CategoryKind
import vn.smartfinance.domain.model.ProfilePurpose
import vn.smartfinance.domain.model.RecurrenceUnit
import vn.smartfinance.domain.model.TransactionSource
import vn.smartfinance.domain.model.TransactionStatus

/*
 * Quy ước: mọi bảng có `profileId` → profiles(id) ON DELETE CASCADE và được index.
 * Enum lưu dạng TEXT (tên hằng) nhờ bộ chuyển đổi enum có sẵn của Room — KHÔNG đổi tên hằng enum
 * khi đã phát hành mà không viết Migration.
 */

private const val PROFILE_ID = "profileId"

@Entity(tableName = "profiles")
data class ProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val currency: String,
    val purpose: ProfilePurpose,
    val createdAt: Long,
)

@Entity(
    tableName = "accounts",
    foreignKeys = [ForeignKey(entity = ProfileEntity::class, parentColumns = ["id"], childColumns = [PROFILE_ID], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = [PROFILE_ID, "name"], unique = true)],
)
data class AccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val name: String,
    val type: AccountType,
    val initialBalance: Long,
    val currency: String,
    val interestRateBps: Int?,
    val termMonths: Int?,
    val maturityAt: Long?,
    val color: String?,
    val icon: String?,
    val archived: Boolean,
    val sortOrder: Int,
)

@Entity(
    tableName = "categories",
    foreignKeys = [
        ForeignKey(entity = ProfileEntity::class, parentColumns = ["id"], childColumns = [PROFILE_ID], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = CategoryEntity::class, parentColumns = ["id"], childColumns = ["parentId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index(PROFILE_ID), Index("parentId")],
)
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val parentId: Long?,
    val name: String,
    val kind: CategoryKind,
    val color: String,
    val icon: String,
    val hidden: Boolean,
    val sortOrder: Int,
)

@Entity(
    tableName = "transactions",
    foreignKeys = [
        ForeignKey(entity = ProfileEntity::class, parentColumns = ["id"], childColumns = [PROFILE_ID], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = AccountEntity::class, parentColumns = ["id"], childColumns = ["walletId"]),
        ForeignKey(entity = CategoryEntity::class, parentColumns = ["id"], childColumns = ["categoryId"]),
    ],
    indices = [
        Index(value = [PROFILE_ID, "timestamp"]),
        Index("walletId"),
        Index("categoryId"),
        Index(value = [PROFILE_ID, "status"]),
        Index(value = [PROFILE_ID, "dedupHash"], unique = true),
    ],
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    /** Thời Gian */
    val timestamp: Long,
    /** Số Tiền: âm = chi, dương = thu */
    val amount: Long,
    /** Đơn Vị Tiền */
    val currency: String,
    /** Ví */
    val walletId: Long,
    /** Danh Mục */
    val categoryId: Long,
    /** Không Đưa Vào Báo Cáo */
    val excludeFromReport: Boolean,
    /** Sự Kiện */
    val event: String?,
    /** Ghi Chú */
    val note: String?,
    /** __transaction__ (giữ nguyên giá trị gốc) */
    val linkedTransactionCode: String?,
    /** __type__ (giữ nguyên giá trị gốc) */
    val transactionType: String?,
    /** __person__ */
    val personName: String?,
    val status: TransactionStatus,
    val source: TransactionSource,
    /** Khoá chống trùng; NULL được phép lặp lại (SQLite). */
    val dedupHash: String?,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(
    tableName = "budgets",
    foreignKeys = [
        ForeignKey(entity = ProfileEntity::class, parentColumns = ["id"], childColumns = [PROFILE_ID], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = CategoryEntity::class, parentColumns = ["id"], childColumns = ["categoryId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index(PROFILE_ID), Index("categoryId")],
)
data class BudgetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val categoryId: Long?,
    val limitAmount: Long,
    val period: BudgetPeriod,
    val startAt: Long,
    val rollover: Boolean,
)

@Entity(
    tableName = "recurring",
    foreignKeys = [
        ForeignKey(entity = ProfileEntity::class, parentColumns = ["id"], childColumns = [PROFILE_ID], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = AccountEntity::class, parentColumns = ["id"], childColumns = ["accountId"]),
        ForeignKey(entity = CategoryEntity::class, parentColumns = ["id"], childColumns = ["categoryId"]),
    ],
    indices = [Index(value = [PROFILE_ID, "nextRunAt"]), Index("accountId"), Index("categoryId")],
)
data class RecurringEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val accountId: Long,
    val categoryId: Long,
    val amount: Long,
    val note: String?,
    val unit: RecurrenceUnit,
    val interval: Int,
    val nextRunAt: Long,
    val endAt: Long?,
    val active: Boolean,
)

@Entity(
    tableName = "app_feature_config",
    primaryKeys = [PROFILE_ID, "feature"],
    foreignKeys = [ForeignKey(entity = ProfileEntity::class, parentColumns = ["id"], childColumns = [PROFILE_ID], onDelete = ForeignKey.CASCADE)],
)
data class AppFeatureConfigEntity(
    val profileId: Long,
    val feature: AppFeature,
    val enabled: Boolean,
)

@Entity(
    tableName = "ai_provider_config",
    primaryKeys = [PROFILE_ID, "providerId"],
    foreignKeys = [ForeignKey(entity = ProfileEntity::class, parentColumns = ["id"], childColumns = [PROFILE_ID], onDelete = ForeignKey.CASCADE)],
)
data class AiProviderConfigEntity(
    val profileId: Long,
    val providerId: String,
    val modelId: String,
    val enabled: Boolean,
    val priority: Int,
)
