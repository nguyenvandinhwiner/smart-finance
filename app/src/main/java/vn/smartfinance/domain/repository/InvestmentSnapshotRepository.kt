package vn.smartfinance.domain.repository

import kotlinx.coroutines.flow.Flow
import vn.smartfinance.core.common.AppResult
import java.time.YearMonth

/** Giá trị đầu tư chốt cuối mỗi tháng (D87): tháng đã qua là số khoá cứng, dùng cho lịch sử và báo cáo. */
interface InvestmentSnapshotRepository {
    /** Tháng → tổng giá trị đầu tư đã chốt (đồng). */
    fun observeMonthEndValues(profileId: Long): Flow<Map<YearMonth, Long>>

    /** Ghi/ghi đè số của [month]; nơi gọi chỉ truyền tháng hiện tại nên tháng đã qua không bị sửa. */
    suspend fun record(profileId: Long, month: YearMonth, value: Long, costBasis: Long, at: Long): AppResult<Unit>
}
