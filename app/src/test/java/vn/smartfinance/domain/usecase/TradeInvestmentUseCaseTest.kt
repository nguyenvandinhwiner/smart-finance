package vn.smartfinance.domain.usecase

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.domain.model.Account
import vn.smartfinance.domain.model.AccountType
import vn.smartfinance.domain.model.AssetClass
import vn.smartfinance.domain.model.CategoryKind
import vn.smartfinance.domain.model.Investment
import vn.smartfinance.domain.repository.InvestmentRepository
import vn.smartfinance.domain.repository.InvestmentTrade

class TradeInvestmentUseCaseTest {
    private val ledger = FakeLedger(emptyList())
    private val accounts = MemoryAccountRepository(
        listOf(Account(id = 3, profileId = 1, name = "VCB", type = AccountType.WALLET), Account(id = 4, profileId = 1, name = "Sổ", type = AccountType.SAVING)),
    )
    private val repo = Investments(ledger)
    private val trade = TradeInvestmentUseCase(repo, accounts, ledger)

    private fun inv(id: Long, cls: AssetClass, name: String, qty: Long, cost: Long, price: Long = 0) = Investment(
        id = id, profileId = 1, assetClass = cls, name = name, symbol = name, quantityMicros = qty, unitPrice = price,
        costBasis = cost, startAt = 0, updatedAt = 0,
    )

    private fun ok(r: AppResult<TradeResult>) = (r as AppResult.Success).data
    private fun bad(r: AppResult<TradeResult>) = assertTrue(r is AppResult.Failure && r.error is AppError.Validation)

    @Test fun `ban mot phan chung khoan tien ve vi va tinh lai lo`() = runTest {
        repo.flow.value = listOf(inv(1, AssetClass.STOCK, "FPT", 100_000_000, 9_000_000)) // 100 cp, vốn 90k/cp
        val r = ok(trade.sellForCash(1, 1, 40_000_000, 120_000, walletId = 3, at = 9))
        assertEquals(4_800_000L to 1_200_000L, r.amount to r.profit)
        assertEquals(60_000_000L to 5_400_000L, repo.flow.value.single().let { it.quantityMicros to it.costBasis })
        val cash = ledger.transactions.single()
        assertEquals(4_800_000L to 3L, cash.amount to cash.walletId)
        assertTrue(cash.excludeFromReport)
        assertEquals(CategoryKind.ADJUSTMENT, ledger.allCategories.single { it.id == cash.categoryId }.kind)
    }

    @Test fun `ban het USDT theo ti gia thi xoa khoan`() = runTest {
        repo.flow.value = listOf(inv(5, AssetClass.CRYPTO, "USDT", 100_000_000, 2_500_000))
        assertEquals(2_610_000L, ok(trade.sellForCash(5, 1, 100_000_000, 26_100, walletId = 3, at = 9)).amount)
        assertTrue(repo.flow.value.isEmpty())
    }

    @Test fun `coin khac khong ban thang ve vi, khong ve so tiet kiem, khong ban qua so dang co`() = runTest {
        repo.flow.value = listOf(inv(1, AssetClass.CRYPTO, "BTC", 1_000_000, 2_000_000_000), inv(2, AssetClass.GOLD, "SJC", 2_000_000, 0))
        bad(trade.sellForCash(1, 1, 1_000_000, 1, walletId = 3, at = 0))
        bad(trade.sellForCash(2, 1, 1_000_000, 8_000_000, walletId = 4, at = 0))
        bad(trade.sellForCash(2, 1, 3_000_000, 8_000_000, walletId = 3, at = 0))
        assertTrue(ledger.transactions.isEmpty())
    }

    @Test fun `ban coin lay USDT tao muc USDT va chuyen von`() = runTest {
        repo.flow.value = listOf(inv(1, AssetClass.CRYPTO, "BTC", 20_000, 50_000_000)) // 0,02 BTC vốn 50tr
        val got = ok(trade.sellForUsdt(1, 1, 10_000, 100_000_000_000, at = 9)).amount // 0,01 × 100.000 USDT
        assertEquals(1_000_000_000L, got)
        val usdt = repo.flow.value.single { it.name == "USDT" }
        assertEquals(1_000_000_000L to 25_000_000L, usdt.quantityMicros to usdt.costBasis)
        assertEquals(10_000L to 25_000_000L, repo.flow.value.single { it.name == "BTC" }.let { it.quantityMicros to it.costBasis })
        assertTrue(ledger.transactions.isEmpty())
    }

    @Test fun `mua coin bang USDT tru USDT, gop vao coin co san`() = runTest {
        repo.flow.value = listOf(
            inv(5, AssetClass.CRYPTO, "USDT", 1_000_000_000, 26_000_000, price = 26_000), // 1.000 USDT vốn 26tr
            inv(6, AssetClass.CRYPTO, "ETH", 1_000_000, 80_000_000, price = 90_000_000),
        )
        val coin = Investment(profileId = 1, assetClass = AssetClass.CRYPTO, name = "ETH", symbol = "ETH", costBasis = 0, startAt = 0, updatedAt = 0)
        assertEquals(400_000_000L, ok(trade.buyWithUsdt(coin, 200_000, 2_000_000_000, at = 9)).amount) // 0,2 × 2.000 USDT
        val eth = repo.flow.value.single { it.name == "ETH" }
        assertEquals(Triple(1_200_000L, 90_400_000L, 90_000_000L), Triple(eth.quantityMicros, eth.costBasis, eth.unitPrice))
        assertEquals(600_000_000L to 15_600_000L, repo.flow.value.single { it.name == "USDT" }.let { it.quantityMicros to it.costBasis })
    }

    @Test fun `mua coin khi khong du hoac chua co USDT bi tu choi`() = runTest {
        val coin = Investment(profileId = 1, assetClass = AssetClass.CRYPTO, name = "SOL", costBasis = 0, startAt = 0, updatedAt = 0)
        bad(trade.buyWithUsdt(coin, 1_000_000, 150_000_000, at = 0))
        repo.flow.value = listOf(inv(5, AssetClass.CRYPTO, "USDT", 100_000_000, 2_600_000))
        bad(trade.buyWithUsdt(coin, 1_000_000, 150_000_000, at = 0))
        assertEquals(1, repo.flow.value.size)
    }

    @Test fun `xoa khoan dau tu co hoan tien ve vi`() = runTest {
        repo.flow.value = listOf(inv(1, AssetClass.GOLD, "SJC", 2_000_000, 16_000_000, price = 8_500_000))
        val r = ok(trade.delete(1, 1, walletId = 3, refund = 17_000_000, at = 9))
        assertEquals(17_000_000L to 1_000_000L, r.amount to r.profit)
        assertTrue(repo.flow.value.isEmpty())
        val cash = ledger.transactions.single()
        assertEquals(17_000_000L to 3L, cash.amount to cash.walletId)
        assertTrue(cash.excludeFromReport)
        assertEquals(TradeInvestmentUseCase.SALE_CATEGORY, ledger.allCategories.single { it.id == cash.categoryId }.name)
    }

    @Test fun `xoa khong hoan tien chi bo khoan, so du vi giu nguyen`() = runTest {
        repo.flow.value = listOf(inv(1, AssetClass.STOCK, "FPT", 100_000_000, 9_000_000), inv(2, AssetClass.GOLD, "SJC", 1_000_000, 8_000_000))
        assertEquals(0L, ok(trade.delete(1, 1, walletId = null, refund = 0, at = 9)).amount)
        assertEquals(listOf(2L), repo.flow.value.map { it.id })
        assertTrue(ledger.transactions.isEmpty())
    }

    @Test fun `xoa hoan tien sai thi khong doi gi`() = runTest {
        repo.flow.value = listOf(inv(1, AssetClass.STOCK, "FPT", 100_000_000, 9_000_000))
        bad(trade.delete(1, 1, walletId = 3, refund = 0, at = 9)) // chưa nhập tiền
        bad(trade.delete(1, 1, walletId = 4, refund = 1_000, at = 9)) // sổ tiết kiệm không phải ví thanh toán
        bad(trade.delete(9, 1, walletId = null, refund = 0, at = 9)) // không có khoản này
        assertEquals(1, repo.flow.value.size)
        assertTrue(ledger.transactions.isEmpty())
    }

    /** Kho đầu tư trong bộ nhớ;[applyTrade] ghi cả giao dịch tiền vào [ledger]. */
    private class Investments(private val ledger: FakeLedger) : InvestmentRepository {
        val flow = MutableStateFlow<List<Investment>>(emptyList())
        private var nextId = 100L
        override fun observeInvestments(profileId: Long): Flow<List<Investment>> = flow
        override suspend fun save(investment: Investment): AppResult<Long> = AppResult.Success(investment.id)
        override suspend fun updatePrices(profileId: Long, prices: Map<Long, Long>, at: Long) = AppResult.Success(Unit)
        override suspend fun delete(profileId: Long, investmentId: Long) = AppResult.Success(Unit)
        override suspend fun applyTrade(profileId: Long, trade: InvestmentTrade): AppResult<Unit> {
            var list = flow.value.filterNot { it.id in trade.removeIds }
            trade.upserts.forEach { inv ->
                val id = if (inv.id == 0L) nextId++ else inv.id
                list = list.filterNot { it.id == id } + inv.copy(id = id)
            }
            flow.value = list
            trade.cash?.let { ledger.add(it) }
            return AppResult.Success(Unit)
        }
    }

}
