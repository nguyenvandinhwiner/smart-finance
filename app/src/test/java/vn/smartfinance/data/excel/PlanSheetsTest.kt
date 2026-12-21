package vn.smartfinance.data.excel

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import vn.smartfinance.data.local.dao.BudgetDao
import vn.smartfinance.data.local.dao.CategoryDao
import vn.smartfinance.data.local.entity.BudgetEntity
import vn.smartfinance.data.local.entity.CategoryEntity
import vn.smartfinance.domain.model.BudgetPeriod
import vn.smartfinance.domain.model.CategoryKind
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

/** Sheet "Danh Mục" + "Ngân Sách" (D113): khôi phục giữ cây cha–con và ngân sách. */
class PlanSheetsTest {
    private val t = 1_797_599_238_000L

    private fun cat(id: Long, name: String, parentId: Long? = null, hidden: Boolean = false, order: Int = 0, kind: CategoryKind = CategoryKind.EXPENSE) =
        CategoryEntity(id, 1, parentId, name, kind, "#123456", "food", hidden, order)

    private val tree = listOf(cat(1, "Ăn uống"), cat(2, "Cà phê", parentId = 1, order = 1), cat(3, "Trà sữa", parentId = 1, hidden = true, order = 2))
    private val plans = listOf(
        BudgetEntity(1, 1, 2, 500_000, BudgetPeriod.MONTHLY, t, rollover = true),
        BudgetEntity(2, 1, null, 9_000_000, BudgetPeriod.MONTHLY, t, rollover = false),
        BudgetEntity(3, 1, 99, 1, BudgetPeriod.WEEKLY, t, rollover = false), // danh mục không còn ⇒ bỏ
    )

    private fun roundTrip(): Map<String, List<SheetRow>> {
        val out = ByteArrayOutputStream()
        XlsxWriter.write(
            out,
            listOf(
                XlsxSheet(RecordColumns.SHEET_NAME, RecordColumns.ORDER, emptySequence()),
                XlsxSheet(PlanSheets.CATEGORIES, PlanSheets.CATEGORY_HEADER, PlanSheets.categoryRows(tree).asSequence().map(PlanSheets::categoryCells)),
                XlsxSheet(PlanSheets.BUDGETS, PlanSheets.BUDGET_HEADER, PlanSheets.budgetRows(plans, tree).asSequence().map(PlanSheets::budgetCells)),
            ),
        )
        return XlsxReader.readSheets(ByteArrayInputStream(out.toByteArray()))
    }

    @Test fun `xuat roi doc lai giu cay danh muc va ngan sach`() {
        val sheets = roundTrip()
        val cats = PlanSheets.parseCategories(HoldingsSheets.find(sheets, PlanSheets.CATEGORIES)!!)
        assertEquals(PlanSheets.categoryRows(tree), cats)
        assertEquals("Ăn uống", cats.first { it.name == "Cà phê" }.parent)
        val budgets = PlanSheets.parseBudgets(HoldingsSheets.find(sheets, PlanSheets.BUDGETS)!!, now = 0)
        assertEquals(PlanSheets.budgetRows(plans, tree), budgets)
        assertEquals(2, budgets.size)
        assertNull(budgets[1].category)
    }

    @Test fun `khoi phuc vao may moi tao lai danh muc con va ngan sach`() = runBlocking {
        val sheets = roundTrip()
        val catDao = FakeCategoryDao(mutableListOf(cat(10, "Ăn uống"))) // máy mới đã có nhóm mặc định
        val budgetDao = FakeBudgetDao()
        val result = PlanRestorer(catDao, budgetDao).restore(
            1, PlanSheets.parseCategories(HoldingsSheets.find(sheets, PlanSheets.CATEGORIES)!!),
            PlanSheets.parseBudgets(HoldingsSheets.find(sheets, PlanSheets.BUDGETS)!!, now = 0),
        )
        assertEquals(2, result.categories)
        assertEquals(listOf(10L, 10L), catDao.items.filter { it.parentId != null }.map { it.parentId })
        assertEquals(true, catDao.items.first { it.name == "Trà sữa" }.hidden)
        val coffee = catDao.items.first { it.name == "Cà phê" }.id
        assertEquals(setOf(coffee, null), budgetDao.items.map { it.categoryId }.toSet())
        assertEquals(2, result.budgets)
    }

    @Test fun `nhap lai lan hai khong nhan doi va dua danh muc bi lam phang ve nhom cha`() = runBlocking {
        val sheets = roundTrip()
        val rows = PlanSheets.parseCategories(HoldingsSheets.find(sheets, PlanSheets.CATEGORIES)!!)
        val budgets = PlanSheets.parseBudgets(HoldingsSheets.find(sheets, PlanSheets.BUDGETS)!!, now = 0)
        // Bản sao lưu cũ đã nhập "Cà phê" thành nhóm cha phẳng.
        val catDao = FakeCategoryDao(mutableListOf(cat(10, "Ăn uống"), cat(11, "cà phê", kind = CategoryKind.INCOME)))
        val budgetDao = FakeBudgetDao()
        PlanRestorer(catDao, budgetDao).restore(1, rows, budgets)
        assertEquals(10L, catDao.items.first { it.id == 11L }.parentId)
        assertEquals(CategoryKind.EXPENSE, catDao.items.first { it.id == 11L }.kind)
        val again = PlanRestorer(catDao, budgetDao).restore(1, rows, budgets)
        assertEquals(0, again.categories)
        assertEquals(0, again.budgets)
        assertEquals(3, catDao.items.size)
        assertEquals(2, budgetDao.items.size)
    }

    private class FakeCategoryDao(val items: MutableList<CategoryEntity>) : CategoryDao {
        override fun observeByProfile(profileId: Long, includeHidden: Boolean): Flow<List<CategoryEntity>> = flowOf(items)
        override suspend fun getByProfile(profileId: Long) = items.toList()
        override suspend fun insert(category: CategoryEntity): Long {
            val id = (items.maxOfOrNull { it.id } ?: 0) + 1
            items.add(category.copy(id = id))
            return id
        }
        override suspend fun update(category: CategoryEntity): Int {
            items[items.indexOfFirst { it.id == category.id }] = category
            return 1
        }
        override suspend fun setHidden(profileId: Long, categoryId: Long, hidden: Boolean) = 0
    }

    private class FakeBudgetDao(val items: MutableList<BudgetEntity> = mutableListOf()) : BudgetDao {
        override fun observeByProfile(profileId: Long): Flow<List<BudgetEntity>> = flowOf(items)
        override suspend fun getByProfile(profileId: Long) = items.toList()
        override suspend fun insert(budget: BudgetEntity): Long {
            val id = items.size + 1L
            items.add(budget.copy(id = id))
            return id
        }
        override suspend fun update(budget: BudgetEntity): Int {
            items[items.indexOfFirst { it.id == budget.id }] = budget
            return 1
        }
        override suspend fun delete(profileId: Long, budgetId: Long) = 0
    }
}
