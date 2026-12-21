package vn.smartfinance.data.excel

import vn.smartfinance.data.excel.PlanSheets.BudgetRow
import vn.smartfinance.data.excel.PlanSheets.CategoryRow
import vn.smartfinance.data.local.dao.BudgetDao
import vn.smartfinance.data.local.dao.CategoryDao
import vn.smartfinance.data.local.entity.BudgetEntity
import vn.smartfinance.data.local.entity.CategoryEntity

/**
 * Ghi sheet "Danh Mục"/"Ngân Sách" vào DB (gọi BÊN TRONG transaction của [ExcelImporter], trước khi gắn giao dịch
 * vào danh mục) để giao dịch tìm thấy đúng danh mục con. Chỉ thêm/sửa, không bao giờ xoá danh mục đang có.
 * Danh mục từng bị nhập phẳng thành nhóm cha (bản sao lưu cũ thiếu cây) được chuyển lại về dưới nhóm cha đúng.
 */
internal class PlanRestorer(private val categories: CategoryDao, private val budgets: BudgetDao) {

    class Result(val categories: Int, val budgets: Int)

    suspend fun restore(profileId: Long, categoryRows: List<CategoryRow>, budgetRows: List<BudgetRow>): Result {
        val tree = Tree(categories.getByProfile(profileId))
        val sheetGroups = categoryRows.filter { it.parent == null }.map { key(it.name) }.toSet()
        val restored = categoryRows.sortedBy { it.parent != null }.count { restoreCategory(profileId, tree, it, sheetGroups) }
        return Result(restored, restoreBudgets(profileId, tree, budgetRows))
    }

    private suspend fun restoreCategory(profileId: Long, tree: Tree, row: CategoryRow, sheetGroups: Set<String>): Boolean {
        if (row.parent == null) {
            tree.group(row.name)?.let { sync(tree, it, row); return false }
            tree.add(insert(row.toEntity(profileId, parentId = null)))
            return true
        }
        val parent = tree.group(row.parent) ?: insert(
            row.copy(name = row.parent, order = tree.groupCount()).toEntity(profileId, parentId = null),
        ).also(tree::add)
        tree.child(parent.id, row.name)?.let { sync(tree, it, row); return false }
        val flattened = tree.group(row.name)?.takeIf { key(row.name) !in sheetGroups && !tree.hasChildren(it.id) }
        if (flattened != null) {
            val moved = flattened.copy(parentId = parent.id, kind = row.kind, color = row.color, icon = row.icon,
                hidden = row.hidden, sortOrder = row.order)
            categories.update(moved)
            tree.replace(moved)
        } else {
            tree.add(insert(row.toEntity(profileId, parent.id)))
        }
        return true
    }

    /** Danh mục đã có: chỉ khôi phục ẩn/hiện và thứ tự; giữ loại để không làm sai báo cáo của giao dịch cũ. */
    private suspend fun sync(tree: Tree, current: CategoryEntity, row: CategoryRow) {
        if (current.hidden == row.hidden && current.sortOrder == row.order) return
        val updated = current.copy(hidden = row.hidden, sortOrder = row.order)
        categories.update(updated)
        tree.replace(updated)
    }

    /** Cùng danh mục + cùng kỳ ⇒ cập nhật hạn mức; chưa có ⇒ thêm. Danh mục không tìm thấy ⇒ bỏ qua. */
    private suspend fun restoreBudgets(profileId: Long, tree: Tree, rows: List<BudgetRow>): Int {
        val existing = budgets.getByProfile(profileId).toMutableList()
        return rows.count { row ->
            val categoryId = row.category?.let { name -> tree.find(row.parent, name)?.id ?: return@count false }
            val current = existing.firstOrNull { it.categoryId == categoryId && it.period == row.period }
            when {
                current == null -> {
                    val entity = BudgetEntity(profileId = profileId, categoryId = categoryId, limitAmount = row.limit,
                        period = row.period, startAt = row.startAt, rollover = row.rollover)
                    existing.add(entity.copy(id = budgets.insert(entity)))
                    true
                }
                current.limitAmount == row.limit && current.rollover == row.rollover -> false
                else -> budgets.update(current.copy(limitAmount = row.limit, rollover = row.rollover)) > 0
            }
        }
    }

    private suspend fun insert(entity: CategoryEntity) = entity.copy(id = categories.insert(entity))

    private fun CategoryRow.toEntity(profileId: Long, parentId: Long?) = CategoryEntity(
        profileId = profileId, parentId = parentId, name = name, kind = kind, color = color, icon = icon,
        hidden = hidden, sortOrder = order,
    )

    /** Bản sao cây danh mục trong bộ nhớ, cập nhật theo từng lần ghi. */
    private class Tree(initial: List<CategoryEntity>) {
        private val all = initial.toMutableList()

        fun group(name: String) = all.firstOrNull { it.parentId == null && key(it.name) == key(name) }
        fun child(parentId: Long, name: String) = all.firstOrNull { it.parentId == parentId && key(it.name) == key(name) }
        fun find(parent: String?, name: String) = if (parent == null) group(name) else group(parent)?.let { child(it.id, name) }
        fun hasChildren(id: Long) = all.any { it.parentId == id }
        fun groupCount() = all.count { it.parentId == null }
        fun add(entity: CategoryEntity) { all.add(entity) }
        fun replace(entity: CategoryEntity) { all[all.indexOfFirst { it.id == entity.id }] = entity }
    }

    private companion object {
        fun key(name: String) = ExcelImporter.key(name)
    }
}
