package vn.smartfinance.data.sheets

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.smartfinance.data.local.entity.SheetSyncStatus
import vn.smartfinance.domain.model.CapturedTransaction
import vn.smartfinance.domain.model.TransactionSource
import java.time.ZoneId

class SheetRowFactoryTest {
    private val zone = ZoneId.of("Asia/Ho_Chi_Minh")
    private val text = "TK 0123456789 -50,000VND luc 20/12/2026 09:15. SD: 1,250,000VND. ND: AN SANG"
    private val origin = NotificationOrigin("com.mbmobile", "MB Bank", text, postTime = 1_798_000_002_000L)
    private val captured = CapturedTransaction(
        bankId = "mbbank", bankName = "MBBank", amount = -50_000, timestamp = 1_798_000_000_000L,
        message = "AN SANG", source = TransactionSource.NOTIFICATION,
    )

    @Test
    fun repostWithinFiveSecondBucket_sameId() {
        val again = origin.copy(postTime = 1_798_000_004_999L)
        assertEquals(SheetRowFactory.dedupId(origin), SheetRowFactory.dedupId(again))
    }

    @Test
    fun differentTextOrBucket_differentId() {
        assertNotEquals(SheetRowFactory.dedupId(origin), SheetRowFactory.dedupId(origin.copy(text = "$text.")))
        assertNotEquals(SheetRowFactory.dedupId(origin), SheetRowFactory.dedupId(origin.copy(postTime = 1_798_000_005_000L)))
    }

    @Test
    fun expense_positiveAmountChiAndBankCode() {
        val row = SheetRowFactory.create(7, captured, origin, zone)
        assertEquals(50_000L, row.amount)
        assertEquals(SheetSyncStatus.EXPENSE, row.direction)
        assertEquals("MBB", row.bankCode)
        assertEquals(7L, row.profileId)
        assertEquals(SheetSyncStatus.PENDING, row.syncStatus)
        assertEquals(0, row.retryCount)
        assertEquals("", row.category)
        assertTrue(row.formattedTime.matches(Regex("""\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2}""")))
    }

    @Test
    fun income_thu() {
        val row = SheetRowFactory.create(1, captured.copy(amount = 2_000_000), origin, zone)
        assertEquals(SheetSyncStatus.INCOME, row.direction)
        assertEquals(2_000_000L, row.amount)
    }

    @Test
    fun rawText_masksAccountNumberAndBalance() {
        val row = SheetRowFactory.create(1, captured, origin, zone)
        assertFalse(row.rawText.contains("0123456789"))
        assertFalse(row.rawText.contains("1,250,000"))
        assertTrue(row.rawText.startsWith("MB Bank | "))
        assertTrue(row.rawText.contains("AN SANG"))
    }

    @Test
    fun bankCode_unknownUppercased_nullKhac() {
        assertEquals("VCB", SheetRowFactory.bankCode("vietcombank"))
        assertEquals("TPBANK", SheetRowFactory.bankCode("tpbank"))
        assertEquals("KHAC", SheetRowFactory.bankCode(null))
    }
}
