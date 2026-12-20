package vn.smartfinance.domain.usecase

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.domain.finance.Holding
import vn.smartfinance.domain.finance.NetWorth
import vn.smartfinance.domain.finance.PortfolioSummary
import vn.smartfinance.domain.model.AssetClass
import vn.smartfinance.domain.model.Investment
import vn.smartfinance.domain.repository.InvestmentSnapshotRepository
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneOffset

class RecordInvestmentSnapshotUseCaseTest {
    private val zone = ZoneOffset.ofHours(7)
    private val base = NetWorth(wallets = 0, savings = 0, receivables = 0, payables = 0)
    private val stock = Investment(profileId = 1, assetClass = AssetClass.STOCK, name = "A", costBasis = 4_000_000, startAt = 0, updatedAt = 0)

    @Test fun `ghi so cua thang hien tai theo gio dia phuong`() = runTest {
        val repo = Snapshots()
        // 00:30 ngày 1/1 giờ VN (UTC vẫn là 31/12) ⇒ thuộc tháng 1/2027.
        val newYear = LocalDateTime.of(2027, 1, 1, 0, 30).atZone(zone).toInstant().toEpochMilli()
        RecordInvestmentSnapshotUseCase(repo)(1, PortfolioSummary(base, listOf(Holding(stock, 5_000_000))), zone, newYear)
        assertEquals(listOf(Triple(YearMonth.of(2027, 1), 5_000_000L, 4_000_000L)), repo.saved)
    }

    @Test fun `chua tung co dau tu thi khong ghi, ban het thi ghi 0`() = runTest {
        val repo = Snapshots()
        val use = RecordInvestmentSnapshotUseCase(repo)
        use(1, PortfolioSummary(base, emptyList()), zone, 0)
        assertTrue(repo.saved.isEmpty())
        use(1, PortfolioSummary(base, emptyList(), mapOf(YearMonth.of(1970, 1) to 9L)), zone, 0)
        assertEquals(0L, repo.saved.single().second)
    }

    private class Snapshots : InvestmentSnapshotRepository {
        val saved = mutableListOf<Triple<YearMonth, Long, Long>>()
        override fun observeMonthEndValues(profileId: Long): Flow<Map<YearMonth, Long>> = flowOf(emptyMap())
        override suspend fun record(profileId: Long, month: YearMonth, value: Long, costBasis: Long, at: Long): AppResult<Unit> {
            saved += Triple(month, value, costBasis)
            return AppResult.Success(Unit)
        }
    }
}
