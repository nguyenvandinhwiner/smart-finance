package vn.smartfinance.data.excel

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import vn.smartfinance.data.local.AppDatabase
import vn.smartfinance.data.local.entity.AccountEntity
import vn.smartfinance.data.local.entity.CategoryEntity
import vn.smartfinance.data.local.entity.InvestmentEntity
import vn.smartfinance.data.local.entity.ProfileEntity
import vn.smartfinance.data.local.entity.TransactionEntity
import vn.smartfinance.domain.model.AccountType
import vn.smartfinance.domain.model.AssetClass
import vn.smartfinance.domain.model.CategoryKind
import vn.smartfinance.domain.model.ProfilePurpose
import vn.smartfinance.domain.model.TransactionSource
import vn.smartfinance.domain.model.TransactionStatus
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

/**
 * Sao lưu Excel/Drive rồi khôi phục vào hồ sơ trống giữ được Tiết kiệm và Đầu tư (D98); nhập lại lần hai không nhân đôi.
 * Chạy như [vn.smartfinance.data.local.MigrationTest] (DB trong bộ nhớ, không đụng dữ liệu app).
 */
@RunWith(AndroidJUnit4::class)
class HoldingsBackupTest {
    private val db = Room.inMemoryDatabaseBuilder(InstrumentationRegistry.getInstrumentation().targetContext, AppDatabase::class.java).build()
    private val exporter = ExcelExporter(db.transactionDao(), db.accountDao(), db.investmentDao(), db.categoryDao(), db.budgetDao())
    private val importer = ExcelImporter(db)

    @After fun close() = db.close()

    @Test fun backupAndRestoreKeepsSavingsAndInvestments() = runBlocking {
        val source = seedSource()
        val target = db.profileDao().insert(ProfileEntity(name = "Máy mới", currency = "VND", purpose = ProfilePurpose.PERSONAL, createdAt = 0))
        val file = ByteArrayOutputStream().also { exporter.export(source, it) }.toByteArray()

        val first = importer.import(target, ByteArrayInputStream(file))
        assertEquals(1, first.inserted)
        assertEquals(1, first.restoredInvestments)
        val saving = db.accountDao().getByProfile(target).single { it.name == "Sổ VCB" }
        assertEquals(listOf(AccountType.SAVING, 50_000_000L, 650, 12), listOf(saving.type, saving.initialBalance, saving.interestRateBps, saving.termMonths))
        assertEquals(1_000_000L, db.accountDao().getByProfile(target).single { it.name == "Tiền mặt" }.initialBalance)
        val gold = db.investmentDao().getByProfile(target).single()
        assertEquals(listOf("Vàng SJC", 2_000_000L, 16_000_000L), listOf(gold.name, gold.quantityMicros, gold.costBasis))

        val second = importer.import(target, ByteArrayInputStream(file))
        assertEquals(0, second.inserted)
        assertEquals(0, second.restoredInvestments)
        assertEquals(1, db.investmentDao().getByProfile(target).size)
        assertEquals(1_000_000L, db.accountDao().getByProfile(target).single { it.name == "Tiền mặt" }.initialBalance)
        assertEquals(1, db.transactionDao().dedupKeys(target).size)
    }

    private suspend fun seedSource(): Long {
        val p = db.profileDao().insert(ProfileEntity(name = "Cũ", currency = "VND", purpose = ProfilePurpose.PERSONAL, createdAt = 0))
        val wallet = db.accountDao().insert(account(p, "Tiền mặt", AccountType.WALLET, 1_000_000, null, null))
        db.accountDao().insert(account(p, "Sổ VCB", AccountType.SAVING, 50_000_000, 650, 12))
        val food = db.categoryDao().insert(
            CategoryEntity(profileId = p, parentId = null, name = "Ăn uống", kind = CategoryKind.EXPENSE, color = "#000", icon = "food", hidden = false, sortOrder = 0),
        )
        db.transactionDao().insert(
            TransactionEntity(
                profileId = p, timestamp = 1_797_599_238_000, amount = -50_000, currency = "VND", walletId = wallet, categoryId = food,
                excludeFromReport = false, event = null, note = "phở", linkedTransactionCode = null, transactionType = null, personName = null,
                status = TransactionStatus.CONFIRMED, source = TransactionSource.MANUAL, dedupHash = null, createdAt = 0, updatedAt = 0,
            ),
        )
        db.investmentDao().insert(
            InvestmentEntity(
                profileId = p, assetClass = AssetClass.GOLD, name = "Vàng SJC", quantityMicros = 2_000_000, unitPrice = 8_500_000,
                costBasis = 16_000_000, interestRateBps = 0, startAt = 1_797_000_000_000, termMonths = 0, note = null, updatedAt = 1_797_000_000_000,
            ),
        )
        return p
    }

    private fun account(p: Long, name: String, type: AccountType, initial: Long, rate: Int?, term: Int?) = AccountEntity(
        profileId = p, name = name, type = type, initialBalance = initial, currency = "VND", interestRateBps = rate, termMonths = term,
        maturityAt = null, color = null, icon = null, archived = false, sortOrder = 0,
    )
}
