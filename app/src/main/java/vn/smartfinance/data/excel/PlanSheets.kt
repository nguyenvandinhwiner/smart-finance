package vn.smartfinance.data.excel

import vn.smartfinance.data.excel.HoldingsSheets.enumOrNull
import vn.smartfinance.data.excel.HoldingsSheets.long
import vn.smartfinance.data.local.entity.BudgetEntity
import vn.smartfinance.data.local.entity.CategoryEntity
import vn.smartfinance.domain.model.BudgetPeriod
import vn.smartfinance.domain.model.CategoryKind

/**
 * Hai sheet phụ "Danh Mục" (cây cha–con, ẩn/hiện, thứ tự) và "Ngân Sách" (D113). Thiếu hai sheet này thì khôi phục
 * từ Drive/Excel chỉ dựng lại được danh mục phẳng từ cột `Danh Mục` của giao dịch ⇒ mất danh mục con và ngân sách.
 * Danh mục được nhận diện theo (tên nhóm cha, tên) thay vì id vì id khác nhau giữa các máy.
 */
object PlanSheets {
    const val CATEGORIES = "Danh Mục"
    const val BUDGETS = "Ngân Sách"

    private const val NAME = "Tên"
    private const val PARENT = "Nhóm Cha"
    private const val KIND = "Loại"
    private const val COLOR = "Màu"
    private const val ICON = "Biểu Tượng"
    private const val HIDDEN = "Ẩn"
    private const val ORDER = "Thứ Tự"
    private const val CATEGORY = "Danh Mục"
    private const val LIMIT = "Hạn Mức"
    private const val PERIOD = "Kỳ"
    private const val START = "Bắt Đầu"
    private const val ROLLOVER = "Cộng Dồn"

    val CATEGORY_HEADER = listOf(NAME, PARENT, KIND, COLOR, ICON, HIDDEN, ORDER)
    val BUDGET_HEADER = listOf(CATEGORY, PARENT, LIMIT, PERIOD, START, ROLLOVER)

    /** Một dòng sheet "Danh Mục"; [parent] = null là nhóm cha. */
    data class CategoryRow(
        val name: String, val parent: String?, val kind: CategoryKind, val color: String, val icon: String,
        val hidden: Boolean, val order: Int,
    )

    /** Một dòng sheet "Ngân Sách"; [category] = null là ngân sách tổng. */
    data class BudgetRow(
        val category: String?, val parent: String?, val limit: Long, val period: BudgetPeriod, val startAt: Long, val rollover: Boolean,
    )

    /** Nhóm cha đứng trước để khi đọc lại, nhóm cha luôn có trước danh mục con. */
    fun categoryRows(all: List<CategoryEntity>): List<CategoryRow> {
        val byId = all.associateBy { it.id }
        return all.sortedWith(compareBy({ it.parentId != null }, { it.sortOrder })).map { c ->
            CategoryRow(c.name, c.parentId?.let { byId[it]?.name }, c.kind, c.color, c.icon, c.hidden, c.sortOrder)
        }
    }

    /** Ngân sách trỏ tới danh mục không còn tồn tại bị bỏ qua. */
    fun budgetRows(budgets: List<BudgetEntity>, all: List<CategoryEntity>): List<BudgetRow> {
        val byId = all.associateBy { it.id }
        return budgets.mapNotNull { b ->
            val category = b.categoryId?.let { byId[it] ?: return@mapNotNull null }
            BudgetRow(category?.name, category?.parentId?.let { byId[it]?.name }, b.limitAmount, b.period, b.startAt, b.rollover)
        }
    }

    fun categoryCells(r: CategoryRow): List<XlsxCell?> = listOf(
        XlsxCell.Text(r.name), r.parent?.let(XlsxCell::Text), XlsxCell.Text(r.kind.name), XlsxCell.Text(r.color),
        XlsxCell.Text(r.icon), XlsxCell.Number(if (r.hidden) 1 else 0), XlsxCell.Number(r.order.toLong()),
    )

    fun budgetCells(r: BudgetRow): List<XlsxCell?> = listOf(
        r.category?.let(XlsxCell::Text), r.parent?.let(XlsxCell::Text), XlsxCell.Number(r.limit, grouped = true),
        XlsxCell.Text(r.period.name), HoldingsSheets.time(r.startAt), XlsxCell.Number(if (r.rollover) 1 else 0),
    )

    fun parseCategories(rows: List<SheetRow>): List<CategoryRow> = HoldingsSheets.read(rows) { cell ->
        val name = text(cell(NAME)) ?: return@read null
        CategoryRow(
            name = name, parent = text(cell(PARENT)), kind = enumOrNull<CategoryKind>(cell(KIND)) ?: CategoryKind.EXPENSE,
            color = text(cell(COLOR)) ?: DEFAULT_COLOR, icon = text(cell(ICON)) ?: DEFAULT_ICON,
            hidden = long(cell(HIDDEN)) == 1L, order = long(cell(ORDER))?.toInt() ?: 0,
        )
    }

    /** Dòng thiếu hạn mức/kỳ hợp lệ bị bỏ qua. */
    fun parseBudgets(rows: List<SheetRow>, now: Long): List<BudgetRow> = HoldingsSheets.read(rows) { cell ->
        val limit = long(cell(LIMIT))?.takeIf { it > 0 } ?: return@read null
        val period = enumOrNull<BudgetPeriod>(cell(PERIOD)) ?: return@read null
        BudgetRow(
            category = text(cell(CATEGORY)), parent = text(cell(PARENT)), limit = limit, period = period,
            startAt = HoldingsSheets.parseTime(cell(START)) ?: now, rollover = long(cell(ROLLOVER)) == 1L,
        )
    }

    private fun text(raw: String?) = raw?.trim()?.takeIf(String::isNotEmpty)

    const val DEFAULT_COLOR = "#8E8E93"
    const val DEFAULT_ICON = "category"
}
