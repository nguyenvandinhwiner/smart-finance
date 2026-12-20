package vn.smartfinance.domain.usecase

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.domain.model.Account
import vn.smartfinance.domain.model.AccountType
import vn.smartfinance.domain.model.AppFeature
import vn.smartfinance.domain.model.CapturedTransaction
import vn.smartfinance.domain.model.Category
import vn.smartfinance.domain.model.CategoryKind
import vn.smartfinance.domain.model.CategorySet
import vn.smartfinance.domain.model.Profile
import vn.smartfinance.domain.model.ProfilePurpose
import vn.smartfinance.domain.model.TransactionSource
import vn.smartfinance.domain.model.TransactionStatus
import vn.smartfinance.domain.repository.AccountRepository
import vn.smartfinance.domain.repository.FeatureConfigRepository
import vn.smartfinance.domain.repository.ProfileRepository

class CaptureTransactionUseCaseTest {
    private val ledger = FakeLedger(
        listOf(
            Category(id = 1, profileId = P, name = "Khác", kind = CategoryKind.EXPENSE, color = "#000", icon = "x"),
            Category(id = 2, profileId = P, name = "Thu Nhập", kind = CategoryKind.INCOME, color = "#000", icon = "x"),
            Category(id = 3, profileId = P, parentId = 2, name = "Thu Nhập Khác", kind = CategoryKind.INCOME, color = "#000", icon = "x"),
        ),
    )
    private val accounts = FakeAccounts(
        listOf(
            Account(id = 10, profileId = P, name = "Tiền Mặt", type = AccountType.WALLET),
            Account(id = 11, profileId = P, name = "Tiền Thẻ", type = AccountType.WALLET),
            Account(id = 12, profileId = P, name = "MB Bank", type = AccountType.WALLET),
        ),
    )
    private val features = FakeFeatures(enabled = true)
    private val useCase = CaptureTransactionUseCase(FakeProfiles(), features, accounts, ledger, ledger)

    private fun captured(amount: Long, message: String?, at: Long = T0, bankId: String? = "vib", bankName: String? = "VIB") =
        CapturedTransaction(bankId, bankName, amount, at, message = message, source = TransactionSource.NOTIFICATION)

    @Test fun `generic message is saved as PENDING_NOTE in card wallet and fallback category`() = runTest {
        val result = useCase(captured(-200_000, "Thanh toan QR"))
        assertEquals(true, ((result as AppResult.Success).data as CaptureOutcome.Saved).pendingNote)
        val tx = ledger.transactions.single()
        assertEquals(TransactionStatus.PENDING_NOTE, tx.status)
        assertEquals(11L, tx.walletId)
        assertEquals(1L, tx.categoryId)
        assertEquals(TransactionSource.NOTIFICATION, tx.source)
        assertTrue(tx.dedupHash != null)
    }

    @Test fun `meaningful message is confirmed and income goes to Thu Nhap Khac`() = runTest {
        useCase(captured(3_000_000, "Luong thang 12").copy(counterparty = "CONG TY A"))
        val tx = ledger.transactions.single()
        assertEquals(TransactionStatus.CONFIRMED, tx.status)
        assertEquals(3L, tx.categoryId)
        assertEquals("Luong thang 12 — CONG TY A", tx.note)
    }

    @Test fun `same amount and wallet within 5 minutes is a duplicate`() = runTest {
        useCase(captured(-50_000, "an sang"))
        val dup = useCase(captured(-50_000, "an sang", at = T0 + 4 * MINUTE))
        assertEquals(CaptureOutcome.Duplicate, (dup as AppResult.Success).data)
        val later = useCase(captured(-50_000, "an sang", at = T0 + 6 * MINUTE))
        assertTrue((later as AppResult.Success).data is CaptureOutcome.Saved)
        val otherAmount = useCase(captured(-51_000, "an sang", at = T0 + MINUTE))
        assertTrue((otherAmount as AppResult.Success).data is CaptureOutcome.Saved)
        assertEquals(3, ledger.transactions.size)
    }

    @Test fun `two same-amount notifications from the same bank app are both saved`() = runTest {
        val first = captured(-50_000, "gui xe").copy(origin = BANK_APP, fingerprint = "fp1")
        val second = captured(-50_000, "gui xe", at = T0 + MINUTE).copy(origin = BANK_APP, fingerprint = "fp2")
        assertTrue((useCase(first) as AppResult.Success).data is CaptureOutcome.Saved)
        assertTrue((useCase(second) as AppResult.Success).data is CaptureOutcome.Saved)
        assertEquals(2, ledger.transactions.size)
    }

    @Test fun `SMS copy of a transaction already captured from the bank app is a duplicate`() = runTest {
        useCase(captured(-50_000, "gui xe").copy(origin = BANK_APP, fingerprint = "fp1"))
        useCase(captured(-50_000, "gui xe", at = T0 + MINUTE).copy(origin = BANK_APP, fingerprint = "fp2"))
        val sms = captured(-50_000, "gui xe", at = T0 + 2 * MINUTE).copy(origin = SMS_APP, fingerprint = "sms1")
        assertEquals(CaptureOutcome.Duplicate, (useCase(sms) as AppResult.Success).data)
        assertEquals(2, ledger.transactions.size)
    }

    @Test fun `same notification content processed again is a duplicate`() = runTest {
        val tx = captured(-50_000, "gui xe").copy(origin = BANK_APP, fingerprint = "fp1")
        useCase(tx)
        // Thông báo gộp đăng lại tin cũ, kể cả khi giờ lệch quá 5 phút.
        assertEquals(CaptureOutcome.Duplicate, (useCase(tx) as AppResult.Success).data)
        assertEquals(CaptureOutcome.Duplicate, (useCase(tx.copy(timestamp = T0 + 10 * MINUTE)) as AppResult.Success).data)
        assertEquals(1, ledger.transactions.size)
    }

    @Test fun `wallet named after the bank is preferred`() = runTest {
        useCase(captured(-10_000, "gui xe", bankId = "mbbank", bankName = "MBBank"))
        assertEquals(12L, ledger.transactions.single().walletId)
    }

    @Test fun `nothing is saved when the feature is off`() = runTest {
        features.on.value = false
        assertEquals(CaptureOutcome.Disabled, (useCase(captured(-10_000, "x")) as AppResult.Success).data)
        assertTrue(ledger.transactions.isEmpty())
    }

    private fun receipt(amount: Long, at: Long, image: String = "1") =
        CapturedTransaction(null, null, amount, at, message = "an trua", source = TransactionSource.OCR, fingerprint = "image:$image")

    @Test fun `receipt image of a transaction already caught from a notification is skipped in any wallet`() = runTest {
        useCase(captured(-75_000, "an trua", bankId = "mbbank", bankName = "MBBank")) // ví MB Bank
        // Ảnh biên lai không biết ngân hàng ⇒ ví Tiền Thẻ, chụp sau 12 phút: vẫn là khoản đã có.
        assertEquals(CaptureOutcome.Duplicate, (useCase(receipt(-75_000, T0 + 12 * MINUTE)) as AppResult.Success).data)
        assertTrue((useCase(receipt(-75_000, T0 + 20 * MINUTE, image = "2")) as AppResult.Success).data is CaptureOutcome.Saved)
        assertEquals(2, ledger.transactions.size)
    }

    @Test fun `the same image scanned twice is saved once`() = runTest {
        useCase(receipt(-99_000, T0), userInitiated = true)
        assertEquals(CaptureOutcome.Duplicate, (useCase(receipt(-99_000, T0), userInitiated = true) as AppResult.Success).data)
        assertEquals(1, ledger.transactions.size)
    }

    @Test fun `manual scan saves even when automatic capture is off`() = runTest {
        features.on.value = false
        assertTrue((useCase(receipt(-30_000, T0), userInitiated = true) as AppResult.Success).data is CaptureOutcome.Saved)
    }

    @Test fun `same amount close in time but different recipient is two transactions`() = runTest {
        val first = captured(-200_000, "chuyen tien").copy(counterparty = "NGUYEN VAN A", origin = BANK_APP, fingerprint = "a")
        val second = captured(-200_000, "chuyen tien", at = T0 + 3 * MINUTE).copy(counterparty = "TRAN THI B", origin = SMS_APP, fingerprint = "b")
        assertTrue((useCase(first) as AppResult.Success).data is CaptureOutcome.Saved)
        assertTrue((useCase(second) as AppResult.Success).data is CaptureOutcome.Saved)
        assertEquals(2, ledger.transactions.size)
    }

    @Test fun `same amount close in time but different message is two transactions`() = runTest {
        useCase(captured(-50_000, "an sang").copy(origin = BANK_APP, fingerprint = "a"))
        val other = captured(-50_000, "gui xe", at = T0 + MINUTE).copy(origin = SMS_APP, fingerprint = "b")
        assertTrue((useCase(other) as AppResult.Success).data is CaptureOutcome.Saved)
    }

    @Test fun `receipt for a different recipient than the notification is saved`() = runTest {
        useCase(captured(-75_000, "an trua", bankId = "mbbank", bankName = "MBBank").copy(counterparty = "NGUYEN VAN A"))
        val receipt = receipt(-75_000, T0 + 2 * MINUTE).copy(message = "mua sach", counterparty = "NHA SACH B")
        assertTrue((useCase(receipt) as AppResult.Success).data is CaptureOutcome.Saved)
    }

    @Test fun `manual entry is still matched by amount and time only`() = runTest {
        ledger.add(
            vn.smartfinance.domain.model.Transaction(
                profileId = P, timestamp = T0, amount = -60_000, walletId = 11, categoryId = 1, note = "bun bo voi Lan",
                source = TransactionSource.MANUAL,
            ),
        )
        assertEquals(CaptureOutcome.Duplicate, (useCase(captured(-60_000, "Thanh toan QR quan bun")) as AppResult.Success).data)
    }

    private class FakeProfiles : ProfileRepository {
        override fun observeProfiles(): Flow<List<Profile>> = emptyFlow()
        override fun observeActiveProfileId(): Flow<Long?> = flowOf(P)
        override suspend fun setActiveProfile(profileId: Long) = AppResult.Success(Unit)
        override suspend fun createProfile(name: String, purpose: ProfilePurpose, categorySet: CategorySet) = AppResult.Success(P)
        override suspend fun renameProfile(profileId: Long, name: String) = AppResult.Success(Unit)
        override suspend fun deleteProfile(profileId: Long) = AppResult.Success(Unit)
    }

    private class FakeFeatures(enabled: Boolean) : FeatureConfigRepository {
        val on = MutableStateFlow(enabled)
        override fun observeFeatures(profileId: Long): Flow<Map<AppFeature, Boolean>> =
            on.map { mapOf(AppFeature.BANK_NOTIFICATION_SCAN to it) }
        override suspend fun setEnabled(profileId: Long, feature: AppFeature, enabled: Boolean) =
            AppResult.Success(Unit).also { on.value = enabled }
    }

    private class FakeAccounts(private val list: List<Account>) : AccountRepository {
        override fun observeAccounts(profileId: Long): Flow<List<Account>> = flowOf(list)
        override suspend fun save(account: Account) = AppResult.Success(account.id)
        override suspend fun countTransactions(profileId: Long, accountId: Long) = AppResult.Success(0)
        override suspend fun delete(profileId: Long, accountId: Long, moveToId: Long?) = AppResult.Success(Unit)
        override suspend fun setArchived(profileId: Long, accountId: Long, archived: Boolean) = AppResult.Success(Unit)
    }

    private companion object {
        const val P = 1L
        const val T0 = 1_766_000_000_000L
        const val MINUTE = 60_000L
        const val BANK_APP = "com.mbmobile"
        const val SMS_APP = "com.google.android.apps.messaging"
    }
}
