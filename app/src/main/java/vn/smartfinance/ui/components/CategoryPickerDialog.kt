package vn.smartfinance.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import vn.smartfinance.domain.model.Category
import vn.smartfinance.domain.model.CategoryKind

/** Một dòng trong cây danh mục 2 cấp đã làm phẳng để hiển thị. */
data class CategoryNode(val category: Category, val isChild: Boolean, val selectable: Boolean)

/**
 * Làm phẳng cây Cha → Con, giữ nhóm cha nếu chính nó hoặc một con hợp [accepts].
 * Danh mục ẩn bị bỏ qua trừ khi đang được chọn (để sửa giao dịch cũ vẫn thấy).
 */
fun flattenCategories(categories: List<Category>, accepts: (CategoryKind) -> Boolean, keepId: Long? = null): List<CategoryNode> {
    val visible = categories.filter { !it.hidden || it.id == keepId }
    val children = visible.filter { it.parentId != null }.groupBy { it.parentId }
    return visible.filter { it.parentId == null }.sortedBy { it.sortOrder }.flatMap { parent ->
        val kids = children[parent.id].orEmpty().filter { accepts(it.kind) }.sortedBy { it.sortOrder }
        if (!accepts(parent.kind) && kids.isEmpty()) {
            emptyList()
        } else {
            listOf(CategoryNode(parent, isChild = false, selectable = accepts(parent.kind))) +
                kids.map { CategoryNode(it, isChild = true, selectable = true) }
        }
    }
}

@Composable
fun CategoryPickerDialog(
    categories: List<Category>,
    selectedId: Long?,
    onPick: (Long?) -> Unit,
    onDismiss: () -> Unit,
    allowAll: Boolean = false,
    accepts: (CategoryKind) -> Boolean = { true },
) {
    val nodes = flattenCategories(categories, accepts, keepId = selectedId)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Chọn danh mục") },
        text = {
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 460.dp)) {
                if (allowAll) {
                    item { PickerRow("Tất cả danh mục", null, null, null, selectedId == null, isChild = false) { onPick(null); onDismiss() } }
                }
                items(nodes, key = { it.category.id }) { node ->
                    val c = node.category
                    PickerRow(c.name, c.icon, c.color, c.kind, c.id == selectedId, node.isChild, enabled = node.selectable) {
                        onPick(c.id); onDismiss()
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Đóng") } },
    )
}

@Composable
private fun PickerRow(
    name: String,
    icon: String?,
    color: String?,
    kind: CategoryKind?,
    selected: Boolean,
    isChild: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val highlight = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f) else androidx.compose.ui.graphics.Color.Transparent
    Row(
        modifier = Modifier.fillMaxWidth().background(highlight)
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(start = if (isChild) 32.dp else 4.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CategoryBadge(icon, name, color, size = if (isChild) 28.dp else 32.dp)
        Spacer(Modifier.width(10.dp))
        Text(
            name,
            modifier = Modifier.weight(1f),
            fontWeight = if (isChild) FontWeight.Normal else FontWeight.SemiBold,
            color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (kind != null && !isChild) Text(kind.label(), style = MaterialTheme.typography.labelSmall)
    }
}
