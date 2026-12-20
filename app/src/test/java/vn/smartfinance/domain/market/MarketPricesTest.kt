package vn.smartfinance.domain.market

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.domain.model.AssetClass
import vn.smartfinance.domain.model.Investment
import vn.smartfinance.domain.repository.InvestmentRepository
import vn.smartfinance.domain.repository.InvestmentTrade

class MarketPricesTest {

    private fun inv(id: Long, cls: AssetClass, name: String, symbol: String? = null, priceAt: Long? = null) =
        Investment(id = id, profileId = 1, assetClass = cls, name = name, symbol = symbol, quantityMicros = 1_000_000,
            unitPrice = 10, costBasis = 0, startAt = 0, updatedAt = 0, priceAt = priceAt)

    @Test fun `symbols come from ticker field or name`() {
        assertEquals("FPT", MarketSymbols.of(inv(1, AssetClass.STOCK, "fpt")))
        assertEquals("VNM", MarketSymbols.of(inv(1, AssetClass.STOCK, "Vinamilk", symbol = " vnm ")))
        assertNull(MarketSymbols.of(inv(1, AssetClass.STOCK, "Cổ phiếu công ty")))
        assertEquals("bitcoin", MarketSymbols.of(inv(1, AssetClass.CRYPTO, "BTC")))
        assertEquals("the-open-network", MarketSymbols.of(inv(1, AssetClass.CRYPTO, "ton")))
        assertEquals("pepe", MarketSymbols.of(inv(1, AssetClass.CRYPTO, "Pepe")))
        assertNull(MarketSymbols.of(inv(1, AssetClass.GOLD, "SJC")))
        assertNull(MarketSymbols.of(inv(1, AssetClass.SAVING, "VCB")))
    }

    @Test fun `refresh writes found prices and counts missing`() = runTest {
        val repo = FakeInvestments(listOf(inv(1, AssetClass.STOCK, "FPT"), inv(2, AssetClass.CRYPTO, "BTC"), inv(3, AssetClass.STOCK, "ZZZ")))
        val prices = FakePrices(AppResult.Success(MarketQuotes(mapOf("FPT" to 95_000L), mapOf("bitcoin" to 2_000_000_000L))))
        val r = RefreshMarketPricesUseCase(repo, prices)(1, now = 1_000)
        assertEquals(AppResult.Success(PriceRefresh(2, 1)), r)
        assertEquals(mapOf(1L to 95_000L, 2L to 2_000_000_000L), repo.written)
        assertEquals(setOf("FPT", "ZZZ"), prices.askedStocks)
    }

    @Test fun `two rows with the same ticker both get the price`() = runTest {
        val repo = FakeInvestments(listOf(inv(1, AssetClass.STOCK, "fpt"), inv(2, AssetClass.STOCK, "FPT")))
        val prices = FakePrices(AppResult.Success(MarketQuotes(mapOf("FPT" to 47_750L), emptyMap())))
        RefreshMarketPricesUseCase(repo, prices)(1, now = 1_000)
        assertEquals(setOf("FPT"), prices.askedStocks)
        assertEquals(mapOf(1L to 47_750L, 2L to 47_750L), repo.written)
    }

    @Test fun `fresh prices are not fetched again unless forced`() = runTest {
        val now = 10 * RefreshMarketPricesUseCase.FRESH_MILLIS
        val repo = FakeInvestments(listOf(inv(1, AssetClass.STOCK, "FPT", priceAt = now - 60_000)))
        val prices = FakePrices(AppResult.Success(MarketQuotes(mapOf("FPT" to 1L), emptyMap())))
        val skipped = RefreshMarketPricesUseCase(repo, prices)(1, now)
        assertTrue((skipped as AppResult.Success).data.skipped)
        assertNull(prices.askedStocks)
        RefreshMarketPricesUseCase(repo, prices)(1, now, force = true)
        assertEquals(mapOf(1L to 1L), repo.written)
    }

    @Test fun `network failure keeps old prices`() = runTest {
        val repo = FakeInvestments(listOf(inv(1, AssetClass.STOCK, "FPT")))
        val r = RefreshMarketPricesUseCase(repo, FakePrices(AppResult.Failure(AppError.Network(null))))(1, 0)
        assertTrue(r is AppResult.Failure)
        assertNull(repo.written)
    }

    private class FakeInvestments(private val list: List<Investment>) : InvestmentRepository {
        var written: Map<Long, Long>? = null
        override fun observeInvestments(profileId: Long): Flow<List<Investment>> = flowOf(list)
        override suspend fun save(investment: Investment): AppResult<Long> = AppResult.Success(1)
        override suspend fun updatePrices(profileId: Long, prices: Map<Long, Long>, at: Long): AppResult<Unit> {
            written = prices
            return AppResult.Success(Unit)
        }
        override suspend fun delete(profileId: Long, investmentId: Long): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun applyTrade(profileId: Long, trade: InvestmentTrade): AppResult<Unit> = AppResult.Success(Unit)
    }

    private class FakePrices(private val result: AppResult<MarketQuotes>) : MarketPriceRepository {
        var askedStocks: Set<String>? = null
        override suspend fun latest(stocks: Set<String>, cryptoIds: Set<String>): AppResult<MarketQuotes> {
            askedStocks = stocks
            return result
        }
    }
}
