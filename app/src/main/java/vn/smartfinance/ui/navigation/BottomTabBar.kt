package vn.smartfinance.ui.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

data class Tab(val route: String, val label: String, val icon: ImageVector)

/**
 * Thanh tab dưới theo mẫu `giao dien/`: [left] bên trái, nút + tròn xanh lá nhô lên ở giữa, [right] bên phải.
 * Bên ít tab hơn được chèn chỗ trống (sát nút +) để các tab không bị lệch khi một tính năng bị tắt.
 * Tab đang chọn: chữ + icon sáng; tab khác: xám. Phần nhô của nút + nằm trong vùng của thanh để bấm được trọn.
 */
@Composable
fun BottomTabBar(left: List<Tab>, right: List<Tab>, selectedRoute: String?, onSelect: (String) -> Unit, onAdd: () -> Unit) {
    val slots = maxOf(left.size, right.size)
    Box(Modifier.fillMaxWidth()) {
        Surface(Modifier.fillMaxWidth().padding(top = OVERHANG), color = MaterialTheme.colorScheme.surfaceContainerLow) {
            Column(Modifier.windowInsetsPadding(WindowInsets.navigationBars)) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(Modifier.height(BAR_HEIGHT), verticalAlignment = Alignment.CenterVertically) {
                    left.forEach { TabItem(it, it.route == selectedRoute, onSelect) }
                    repeat(slots - left.size) { Spacer(Modifier.weight(1f)) }
                    Spacer(Modifier.weight(1f))
                    repeat(slots - right.size) { Spacer(Modifier.weight(1f)) }
                    right.forEach { TabItem(it, it.route == selectedRoute, onSelect) }
                }
            }
        }
        FloatingActionButton(
            onClick = onAdd,
            shape = CircleShape,
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 0.dp),
            modifier = Modifier.align(Alignment.TopCenter).size(FAB_SIZE)
                .shadow(16.dp, CircleShape, ambientColor = MaterialTheme.colorScheme.primary, spotColor = MaterialTheme.colorScheme.primary),
        ) { Icon(Icons.Filled.Add, contentDescription = "Thêm giao dịch", modifier = Modifier.size(34.dp)) }
    }
}

@Composable
private fun RowScope.TabItem(tab: Tab, selected: Boolean, onSelect: (String) -> Unit) {
    val color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        Modifier.weight(1f).selectable(selected, role = Role.Tab) { onSelect(tab.route) }.padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(tab.icon, contentDescription = null, tint = color, modifier = Modifier.size(28.dp))
        Text(tab.label, color = color, style = MaterialTheme.typography.labelMedium, maxLines = 1)
    }
}

private val OVERHANG = 22.dp
private val BAR_HEIGHT = 68.dp
private val FAB_SIZE = 64.dp
