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

class BuyInvestmentUseCaseTest {
    private val ledger = FakeLedger(emptyList())
    private val accounts = MemoryAccountRepository(
        listOf(
            Account(id = 1, profileId = 1, name = "VCB", type = AccountType.WALLET),
            Account(id = 2, profileId = 1, name = "Sổ Nợ", type = AccountType.DEBT_BOOK),
        ),
    )
    private val investments = Investments()
    private val buy = BuyInvestmentUseCase(SaveInvestmentUseCase(investments), accounts, ledger, ledger)

    private fun btc(qtyMicros: Long, buyPrice: Long) = Investment(
        profileId = 1, assetClass = AssetClass.CRYPTO, name = "BTC", symbol = "BTC", quantityMicros = qtyMicros,
        unitPrice = 2_500_000_000, costBasis = qtyMicros * buyPrice / 1_000_000, startAt = 0, updatedAt = 0,
    )

    @Test fun `mua crypto so le tru dung tien o vi`() = runTest {
        val saved = (buy(btc(2_500, 2_400_000_000), fundingWalletId = 1, timestamp = 5) as AppResult.Success).data
        assertEquals(6_000_000L, saved.addedCost)
        val tx = ledger.transactions.single()
        assertEquals(-6_000_000L to 1L, tx.amount to tx.walletId)
        assertTrue(tx.excludeFromReport)
        val category = ledger.allCategories.single { it.id == tx.categoryId }
        assertEquals(CategoryKind.ADJUSTMENT to BuyInvestmentUseCase.CATEGORY_NAME, category.kind to category.name)
    }

    @Test fun `mua them cung ma chi tru phan mua moi`() = runTest {
        buy(btc(1_000_000, 2_000_000_000), fundingWalletId = null, timestamp = 0)
        buy(btc(500_000, 2_400_000_000), fundingWalletId = 1, timestamp = 1)
        assertEquals(1, investments.flow.value.size)
        assertEquals(listOf(-1_200_000_000L), ledger.transactions.map { it.amount })
    }

    @Test fun `khong chon vi thi khong tru, sua khoan cu khong tru`() = runTest {
        val first = (buy(btc(1_000_000, 2_000_000_000), fundingWalletId = null, timestamp = 0) as AppResult.Success).data
        buy(investments.flow.value.single().copy(id = first.id, quantityMicros = 3_000_000), fundingWalletId = 1, timestamp = 1)
        assertTrue(ledger.transactions.isEmpty())
    }

    @Test fun `tu choi vi so no hoac khong ton tai`() = runTest {
        assertTrue((buy(btc(1_000_000, 1), fundingWalletId = 2, timestamp = 0) as AppResult.Failure).error is AppError.Validation)
        assertTrue((buy(btc(1_000_000, 1), fundingWalletId = 9, timestamp = 0) as AppResult.Failure).error is AppError.Validation)
        assertTrue(investments.flow.value.isEmpty())
    }

    private class Investments : InvestmentRepository {
        val flow = MutableStateFlow<List<Investment>>(emptyList())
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
