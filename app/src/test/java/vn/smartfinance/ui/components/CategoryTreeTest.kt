package vn.smartfinance.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test
import vn.smartfinance.domain.model.Category
import vn.smartfinance.domain.model.CategoryKind
import vn.smartfinance.domain.model.Transaction
import vn.smartfinance.domain.usecase.EntryType
import vn.smartfinance.ui.feature.addtx.accepts
import vn.smartfinance.ui.feature.addtx.inferEntryType

class CategoryTreeTest {

    private val categories = listOf(
        cat(1, null, "Thiết Yếu", CategoryKind.EXPENSE),
        cat(2, 1, "Ăn Uống", CategoryKind.EXPENSE),
        cat(3, 1, "Đồ cũ", CategoryKind.EXPENSE, hidden = true),
        cat(10, null, "Vay & Nợ", CategoryKind.LEND),
        cat(11, 10, "Cho Vay", CategoryKind.LEND),
        cat(12, 10, "Thu Nợ", CategoryKind.COLLECT_DEBT),
        cat(20, null, "Thu Nhập", CategoryKind.INCOME),
        cat(21, 20, "Lương", CategoryKind.INCOME),
    )

    @Test
    fun `chi tieu chi hien nhom chi va bo danh muc an`() {
        val nodes = flattenCategories(categories, { EntryType.EXPENSE.accepts(it) })
        assertEquals(listOf(1L, 2L), nodes.map { it.category.id })
        assertEquals(listOf(false, true), nodes.map { it.isChild })
    }

    @Test
    fun `danh muc an van hien khi dang duoc chon`() {
        val nodes = flattenCategories(categories, { EntryType.EXPENSE.accepts(it) }, keepId = 3)
        assertEquals(listOf(1L, 2L, 3L), nodes.map { it.category.id })
    }

    @Test
    fun `nhom no giu cha va moi con loai no`() {
        val nodes = flattenCategories(categories, { EntryType.DEBT.accepts(it) })
        assertEquals(listOf(10L, 11L, 12L), nodes.map { it.category.id })
        assertEquals(true, nodes.first().selectable)
    }

    @Test
    fun `suy kieu nhap khi sua giao dich`() {
        val tx = Transaction(profileId = 1, timestamp = 0, amount = 500, walletId = 1, categoryId = 1)
        assertEquals(EntryType.DEBT, inferEntryType(tx, CategoryKind.COLLECT_DEBT))
        assertEquals(EntryType.INCOME, inferEntryType(tx, CategoryKind.ADJUSTMENT))
        assertEquals(EntryType.EXPENSE, inferEntryType(tx.copy(amount = -1), CategoryKind.ADJUSTMENT))
        assertEquals(EntryType.INCOME, inferEntryType(tx, null))
    }

    private fun cat(id: Long, parent: Long?, name: String, kind: CategoryKind, hidden: Boolean = false) =
        Category(id = id, profileId = 1, parentId = parent, name = name, kind = kind, color = "", icon = "", hidden = hidden)
}
