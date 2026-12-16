package vn.smartfinance.ui.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import vn.smartfinance.domain.model.Category
import vn.smartfinance.domain.model.CategoryKind
import vn.smartfinance.ui.components.BackTopBar
import vn.smartfinance.ui.components.CategoryBadge
import vn.smartfinance.ui.components.MessageDialog
import vn.smartfinance.ui.components.label

@Composable
fun CategoryManagerScreen(onBack: () -> Unit, viewModel: CategoryManagerViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var edit by remember { mutableStateOf<CategoryEdit?>(null) }

    Scaffold(
        topBar = {
            BackTopBar("Danh Mục", "Cài đặt", onBack) {
                TextButton(onClick = { edit = CategoryEdit(editing = null, parent = null) }) { Text("+ Nhóm cha") }
            }
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding)) {
            state.groups.forEach { group ->
                item(key = group.parent.id) {
                    CategoryRow(group.parent, isChild = false, onEdit = { edit = CategoryEdit(group.parent, null) }, viewModel)
                }
                items(group.children, key = { it.id }) { child ->
                    CategoryRow(child, isChild = true, onEdit = { edit = CategoryEdit(child, group.parent) }, viewModel)
                }
                item(key = "add-${group.parent.id}") {
                    TextButton(
                        onClick = { edit = CategoryEdit(editing = null, parent = group.parent) },
                        modifier = Modifier.padding(start = 56.dp),
                    ) { Text("+ Thêm danh mục con vào ${group.parent.name}") }
                    HorizontalDivider()
                }
            }
        }
    }
    edit?.let { current ->
        CategoryEditDialog(current, onSave = { name, kind -> viewModel.save(current, name, kind) }, onDismiss = { edit = null })
    }
    state.message?.let { MessageDialog("Danh mục", it, onDismiss = viewModel::dismissMessage) }
}

@Composable
private fun CategoryRow(category: Category, isChild: Boolean, onEdit: () -> Unit, viewModel: CategoryManagerViewModel) {
    ListItem(
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(onClick = onEdit).padding(start = if (isChild) 32.dp else 0.dp),
        leadingContent = { CategoryBadge(category.icon, category.name, category.color, size = if (isChild) 32.dp else 40.dp) },
        headlineContent = {
            Text(
                category.name,
                color = if (category.hidden) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            )
        },
        supportingContent = { Text(category.kind.label() + if (category.hidden) " · đang ẩn" else "") },
        trailingContent = {
            Switch(checked = !category.hidden, onCheckedChange = { visible -> viewModel.setHidden(category, !visible) })
        },
    )
}

@Composable
private fun CategoryEditDialog(edit: CategoryEdit, onSave: (String, CategoryKind) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(edit.editing?.name.orEmpty()) }
    var kind by remember { mutableStateOf(edit.editing?.kind ?: edit.parent?.kind ?: CategoryKind.EXPENSE) }
    val title = when {
        edit.editing != null -> "Đổi tên danh mục"
        edit.parent != null -> "Thêm vào ${edit.parent.name}"
        else -> "Thêm nhóm cha"
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Tên") }, singleLine = true)
                if (edit.editing == null) {
                    Text("Loại", style = MaterialTheme.typography.labelMedium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(CategoryKind.entries) { option ->
                            FilterChip(selected = kind == option, onClick = { kind = option }, label = { Text(option.label()) })
                        }
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Loại: ${kind.label()} (không đổi được để giữ đúng báo cáo cũ)", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(name, kind); onDismiss() }) { Text("Lưu") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Huỷ") } },
    )
}
