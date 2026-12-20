package vn.smartfinance.domain.finance

import org.junit.Assert.assertEquals
import org.junit.Test
import vn.smartfinance.domain.model.Category
import vn.smartfinance.domain.model.CategoryKind
import vn.smartfinance.domain.model.Transaction
import vn.smartfinance.domain.model.TransactionStatus
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class TransactionFiltersTest {

    private val zone = ZoneId.of("Asia/Ho_Chi_Minh")
    private val categories = listOf(
        Category(id = 1, profileId = 1, name = "Thiết Yếu", kind = CategoryKind.EXPENSE, color = "", icon = ""),
        Category(id = 2, profileId = 1, parentId = 1, name = "Ăn Uống", kind = CategoryKind.EXPENSE, color = "", icon = ""),
        Category(id = 3, profileId = 1, name = "Lương", kind = CategoryKind.INCOME, color = "", icon = ""),
    )
    private val txs = listOf(
        tx(1, "2026-12-01T08:00", -50_000, wallet = 10, category = 2, note = "Phở bò"),
        tx(2, "2026-12-01T12:00", 20_000_000, wallet = 11, category = 3, note = "Lương tháng 11"),
        tx(3, "2026-12-02T19:00", -300_000, wallet = 10, category = 1, event = "Đà Lạt", status = TransactionStatus.PENDING_NOTE),
    )

    @Test
    fun `loc chi khoan chi hoac chi khoan thu va tinh vao so bo loc`() {
        val expense = TransactionFilter(flow = MoneyFlow.EXPENSE)
        assertEquals(listOf(1L, 3L), TransactionFilters.apply(txs, categories, expense).map { it.id })
        assertEquals(listOf(2L), TransactionFilters.apply(txs, categories, TransactionFilter(flow = MoneyFlow.INCOME)).map { it.id })
        assertEquals(1, expense.activeCount)
        assertEquals(0, TransactionFilter(sort = TransactionSort.AMOUNT_DESC).activeCount)
    }

    @Test
    fun `gom theo ngay cu nhat truoc`() {
        val days = TransactionFilters.groupByDay(txs, zone, newestFirst = false)
        assertEquals(listOf(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 2)), days.map { it.date })
        assertEquals(listOf(1L, 2L), days.first().items.map { it.id })
    }

    @Test
    fun `sap theo do lon so tien thu chi cung xet tri tuyet doi`() {
        assertEquals(listOf(2L, 3L, 1L), TransactionFilters.sortByAmount(txs, largestFirst = true).map { it.id })
        assertEquals(listOf(1L, 3L, 2L), TransactionFilters.sortByAmount(txs, largestFirst = false).map { it.id })
    }

    @Test
    fun `chon danh muc cha gom ca danh muc con`() {
        val result = TransactionFilters.apply(txs, categories, TransactionFilter(categoryId = 1))
        assertEquals(listOf(1L, 3L), result.map { it.id })
    }

    @Test
    fun `ket hop vi su kien va trang thai cho ghi chu`() {
        assertEquals(listOf(1L, 3L), TransactionFilters.apply(txs, categories, TransactionFilter(walletId = 10)).map { it.id })
        assertEquals(listOf(3L), TransactionFilters.apply(txs, categories, TransactionFilter(event = "đà lạt")).map { it.id })
        assertEquals(listOf(3L), TransactionFilters.apply(txs, categories, TransactionFilter(pendingOnly = true)).map { it.id })
        assertEquals(emptyList<Long>(), TransactionFilters.apply(txs, categories, TransactionFilter(walletId = 11, pendingOnly = true)).map { it.id })
    }

    @Test
    fun `tim kiem khong dau khop ghi chu va ten danh muc`() {
        assertEquals(listOf(1L), TransactionFilters.apply(txs, categories, TransactionFilter(query = "pho bo")).map { it.id })
        assertEquals(listOf(1L), TransactionFilters.apply(txs, categories, TransactionFilter(query = "an uong")).map { it.id })
        assertEquals(listOf(3L), TransactionFilters.apply(txs, categories, TransactionFilter(query = "da lat")).map { it.id })
    }

    @Test
    fun `nhom theo ngay voi tong thu chi`() {
        val groups = TransactionFilters.groupByDay(txs, zone)
        assertEquals(listOf(LocalDate.of(2026, 12, 2), LocalDate.of(2026, 12, 1)), groups.map { it.date })
        assertEquals(20_000_000L, groups[1].income)
        assertEquals(-50_000L, groups[1].expense)
        assertEquals(listOf(2L, 1L), groups[1].items.map { it.id })
    }

    @Test
    fun `khoang thoi gian dung san`() {
        val today = LocalDate.of(2026, 12, 17)
        val month = PeriodPreset.THIS_MONTH.range(today, zone)
        assertEquals(millis("2026-12-01T00:00"), month.first)
        assertEquals(millis("2027-01-01T00:00"), month.last + 1)
        val lastMonth = PeriodPreset.LAST_MONTH.range(today, zone)
        assertEquals(millis("2026-11-01T00:00"), lastMonth.first)
        assertEquals(millis("2026-10-01T00:00"), PeriodPreset.LAST_3_MONTHS.range(today, zone).first)
        assertEquals(0L, PeriodPreset.ALL.range(today, zone).first)
    }

    @Test
    fun `su kien khac nhau khong phan biet hoa thuong`() {
        val events = TransactionFilters.distinctEvents(txs + tx(4, "2026-12-03T10:00", -1, 10, 2, event = "đà lạt"))
        assertEquals(listOf("Đà Lạt"), events)
    }

    private fun millis(iso: String) = LocalDateTime.parse(iso).atZone(zone).toInstant().toEpochMilli()

    private fun tx(
        id: Long, iso: String, amount: Long, wallet: Long, category: Long,
        note: String? = null, event: String? = null, status: TransactionStatus = TransactionStatus.CONFIRMED,
    ) = Transaction(
        id = id, profileId = 1, timestamp = millis(iso), amount = amount, walletId = wallet,
        categoryId = category, note = note, event = event, status = status,
    )
}
