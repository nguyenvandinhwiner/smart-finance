package vn.smartfinance.domain.usecase

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.domain.finance.PortfolioCalculator
import vn.smartfinance.domain.model.AssetClass
import vn.smartfinance.domain.model.Investment
import vn.smartfinance.domain.repository.InvestmentRepository
import vn.smartfinance.domain.repository.InvestmentTrade

class SaveInvestmentUseCaseTest {

    private val repo = MemoryInvestments()
    private val save = SaveInvestmentUseCase(repo)

    private fun stock(name: String, shares: Long, cost: Long, price: Long = 0, priceAt: Long? = null, symbol: String? = null) = Investment(
        profileId = 1, assetClass = AssetClass.STOCK, name = name, symbol = symbol, quantityMicros = shares * 1_000_000,
        unitPrice = price, priceAt = priceAt, costBasis = cost, startAt = 0, updatedAt = 0,
    )

    @Test fun `nhap lai cung ma thi gop, gia mua binh quan`() = runTest {
        save(stock("fpt", 1_400, cost = 1_400 * 64_000L, price = 48_050, priceAt = 99))
        val result = save(stock("FPT", 100, cost = 100 * 40_000L)) as AppResult.Success
        assertEquals(1, repo.items.size)
        val merged = repo.items.single()
        assertEquals(1_500L * 1_000_000, merged.quantityMicros)
        assertEquals(1_400 * 64_000L + 100 * 40_000L, merged.costBasis)
        // Giá thị trường cũ được giữ, không bị ghi đè thành 0.
        assertEquals(48_050L to 99L, merged.unitPrice to merged.priceAt)
        assertEquals(62_400L, PortfolioCalculator.averagePrice(merged))
        assertEquals(1_500L * 1_000_000, result.data.mergedQuantity)
    }

    @Test fun `gop theo ma tu lay gia, bo trong gia mua thi lay gia hien tai`() = runTest {
        save(stock("Cổ phiếu FPT", 10, cost = 500_000, price = 48_000, priceAt = 5, symbol = "fpt"))
        save(stock("FPT", 10, cost = 0))
        val merged = repo.items.single()
        assertEquals(500_000L + 480_000L, merged.costBasis)
        assertEquals("Cổ phiếu FPT", merged.name)
    }

    @Test fun `gia nhap tay moi ghi de gia cu, lop khac hoac ma khac khong gop`() = runTest {
        save(stock("FPT", 10, cost = 100, price = 48_000, priceAt = 5))
        save(stock("FPT", 5, cost = 50, price = 50_000))
        assertEquals(50_000L, repo.items.single().unitPrice)
        assertNull(repo.items.single().priceAt)
        save(stock("VNM", 5, cost = 50))
        save(stock("FPT", 1, cost = 1).copy(assetClass = AssetClass.CRYPTO))
        assertEquals(3, repo.items.size)
    }

    @Test fun `sua khoan da co khong gop`() = runTest {
        save(stock("FPT", 10, cost = 100))
        save(stock("VNM", 10, cost = 100))
        val vnm = repo.items.first { it.name == "VNM" }
        save(vnm.copy(name = "FPT"))
        assertEquals(2, repo.items.size)
    }

    private class MemoryInvestments : InvestmentRepository {
        private val flow = MutableStateFlow<List<Investment>>(emptyList())
        val items: List<Investment> get() = flow.value
        private var nextId = 1L
        override fun observeInvestments(profileId: Long): Flow<List<Investment>> = flow
        override suspend fun save(investment: Investment): AppResult<Long> {
            val id = if (investment.id == 0L) nextId++ else investment.id
            flow.value = flow.value.filterNot { it.id == id } + investment.copy(id = id)
            return AppResult.Success(id)
        }
        override suspend fun updatePrices(profileId: Long, prices: Map<Long, Long>, at: Long) = AppResult.Success(Unit)
        override suspend fun delete(profileId: Long, investmentId: Long) = AppResult.Success(Unit)
        override suspend fun applyTrade(profileId: Long, trade: InvestmentTrade): AppResult<Unit> = AppResult.Success(Unit)
    }
}
