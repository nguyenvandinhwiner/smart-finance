package vn.smartfinance.domain.repository

import kotlinx.coroutines.flow.Flow
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.domain.finance.AccountBalance
import vn.smartfinance.domain.finance.DebtFlow
import vn.smartfinance.domain.finance.DedupKey
import vn.smartfinance.domain.finance.NearbyTransaction
import vn.smartfinance.domain.finance.TransactionStamp
import vn.smartfinance.domain.model.Account
import vn.smartfinance.domain.model.AiProviderConfig
import vn.smartfinance.domain.model.AppFeature
import vn.smartfinance.domain.model.Budget
import vn.smartfinance.domain.model.Category
import vn.smartfinance.domain.model.CategorySet
import vn.smartfinance.domain.model.Profile
import vn.smartfinance.domain.model.ProfilePurpose
import vn.smartfinance.domain.model.Recurring
import vn.smartfinance.domain.model.Transaction

interface ProfileRepository {
    fun observeProfiles(): Flow<List<Profile>>
    fun observeActiveProfileId(): Flow<Long?>
    suspend fun setActiveProfile(profileId: Long): AppResult<Unit>
    /** Tạo hồ sơ + ví mặc định + bộ danh mục mẫu trong một DB transaction. */
    suspend fun createProfile(name: String, purpose: ProfilePurpose, categorySet: CategorySet): AppResult<Long>
    suspend fun renameProfile(profileId: Long, name: String): AppResult<Unit>
    /** Xoá hồ sơ và toàn bộ dữ liệu của nó (CASCADE). Không cho xoá hồ sơ cuối cùng. */
    suspend fun deleteProfile(profileId: Long): AppResult<Unit>
}

interface AccountRepository {
    fun observeAccounts(profileId: Long): Flow<List<Account>>
    suspend fun save(account: Account): AppResult<Long>
    suspend fun setArchived(profileId: Long, accountId: Long, archived: Boolean): AppResult<Unit>
    suspend fun countTransactions(profileId: Long, accountId: Long): AppResult<Int>
    /** [moveToId] khác null ⇒ giao dịch chuyển sang ví đó; null ⇒ xoá cả giao dịch. Tất cả hoặc không gì cả. */
    suspend fun delete(profileId: Long, accountId: Long, moveToId: Long?): AppResult<Unit>
}

interface CategoryRepository {
    fun observeCategories(profileId: Long, includeHidden: Boolean = false): Flow<List<Category>>
    suspend fun save(category: Category): AppResult<Long>
    suspend fun setHidden(profileId: Long, categoryId: Long, hidden: Boolean): AppResult<Unit>
}

interface TransactionRepository {
    fun observeTransactions(profileId: Long, from: Long, to: Long): Flow<List<Transaction>>
    fun observePendingNotes(profileId: Long): Flow<List<Transaction>>
    fun observeAccountBalances(profileId: Long): Flow<List<AccountBalance>>
    fun observeDebtFlows(profileId: Long): Flow<List<DebtFlow>>
    /** Mọi giao dịch thuộc danh mục nợ (Cho Vay/Thu Nợ/Đi Vay/Trả Nợ), mới nhất trước — cho Sổ Nợ. */
    fun observeDebtTransactions(profileId: Long): Flow<List<Transaction>>
    suspend fun get(profileId: Long, transactionId: Long): AppResult<Transaction>
    /** Khoá chống trùng của các giao dịch có thời gian trong [from, to] — cho nguồn nhập tự động. */
    suspend fun dedupKeysBetween(profileId: Long, from: Long, to: Long): AppResult<List<DedupKey>>
    /** Như [dedupKeysBetween] nhưng kèm ghi chú + nguồn — để so nội dung chuyển khoản (D108). */
    suspend fun nearbyForDedup(profileId: Long, from: Long, to: Long): AppResult<List<NearbyTransaction>>
    /** Phát lại mỗi khi bảng giao dịch của hồ sơ đổi — để hẹn tự đồng bộ Drive (D109). */
    fun observeStamp(profileId: Long): Flow<TransactionStamp>
    /** Trả về [vn.smartfinance.core.common.AppError.Duplicate] nếu trùng `dedupHash`. */
    suspend fun add(transaction: Transaction): AppResult<Long>
    /** Thêm nhiều giao dịch trong MỘT DB transaction (vd 2 vế chuyển khoản nội bộ): tất cả hoặc không gì cả. */
    suspend fun addAll(transactions: List<Transaction>): AppResult<List<Long>>
    suspend fun update(transaction: Transaction): AppResult<Unit>
    suspend fun delete(profileId: Long, transactionId: Long): AppResult<Unit>
    /** Xoá nhiều giao dịch trong một câu lệnh (một DB transaction); trả số dòng đã xoá. */
    suspend fun deleteAll(profileId: Long, transactionIds: List<Long>): AppResult<Int>
    /** Chuyển nhiều giao dịch sang danh mục [categoryId] trong một câu lệnh; trả số dòng đã đổi. */
    suspend fun recategorize(profileId: Long, transactionIds: List<Long>, categoryId: Long): AppResult<Int>
}

interface BudgetRepository {
    fun observeBudgets(profileId: Long): Flow<List<Budget>>
    suspend fun save(budget: Budget): AppResult<Long>
    suspend fun delete(profileId: Long, budgetId: Long): AppResult<Unit>
}

interface RecurringRepository {
    fun observeRecurring(profileId: Long): Flow<List<Recurring>>
    suspend fun save(recurring: Recurring): AppResult<Long>
    suspend fun delete(profileId: Long, recurringId: Long): AppResult<Unit>
}

interface FeatureConfigRepository {
    /** Luôn trả đủ mọi [AppFeature]: giá trị đã lưu, nếu chưa có thì dùng mặc định. */
    fun observeFeatures(profileId: Long): Flow<Map<AppFeature, Boolean>>
    suspend fun setEnabled(profileId: Long, feature: AppFeature, enabled: Boolean): AppResult<Unit>
}

interface AiConfigRepository {
    fun observeConfigs(profileId: Long): Flow<List<AiProviderConfig>>
    suspend fun save(config: AiProviderConfig): AppResult<Unit>
}
