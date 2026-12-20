package vn.smartfinance.domain.repository

import kotlinx.coroutines.flow.Flow
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.domain.model.Investment
import vn.smartfinance.domain.model.Transaction

/** Một lần mua/bán/hoán đổi: lưu [upserts] (id 0 = thêm mới), xoá [removeIds], ghi [cash] vào ví (nếu có). */
data class InvestmentTrade(
    val upserts: List<Investment>,
    val removeIds: List<Long> = emptyList(),
    val cash: Transaction? = null,
)

interface InvestmentRepository {
    fun observeInvestments(profileId: Long): Flow<List<Investment>>
    suspend fun save(investment: Investment): AppResult<Long>
    /** Ghi giá thị trường mới (id → giá một đơn vị) và thời điểm lấy giá. */
    suspend fun updatePrices(profileId: Long, prices: Map<Long, Long>, at: Long): AppResult<Unit>
    suspend fun delete(profileId: Long, investmentId: Long): AppResult<Unit>
    /** Ghi cả [trade] trong một DB transaction: lỗi ở bất kỳ bước nào ⇒ không thay đổi gì. */
    suspend fun applyTrade(profileId: Long, trade: InvestmentTrade): AppResult<Unit>
}
