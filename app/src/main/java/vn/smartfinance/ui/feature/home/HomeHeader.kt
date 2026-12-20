package vn.smartfinance.ui.feature.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Handshake
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import vn.smartfinance.core.common.Money
import vn.smartfinance.ui.components.initials
import vn.smartfinance.ui.theme.ExpenseColor
import vn.smartfinance.ui.theme.HeroAmountStyle
import vn.smartfinance.ui.theme.IncomeColor
import kotlin.math.abs

/** Ảnh chữ + "Xin chào, <tên> 👋" + lời chào theo giờ; công tắc Sáng/Tối và chuông (giao dịch chờ ghi chú). */
@Composable
fun DashboardHeader(dashboard: HomeDashboardState, pendingCount: Int, onToggleTheme: () -> Unit, onBell: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(52.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
            Text(initials(dashboard.profileName), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimary)
        }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(
                if (dashboard.profileName.isBlank()) "Xin chào 👋" else "Xin chào, ${dashboard.profileName} 👋",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(dashboard.greeting, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        ThemeSwitch(dashboard.darkTheme, onToggleTheme)
        IconButton(onClick = onBell) {
            Box {
                Icon(Icons.Outlined.Notifications, contentDescription = if (pendingCount > 0) "$pendingCount giao dịch chờ ghi chú" else "Thông báo")
                if (pendingCount > 0) {
                    Box(Modifier.align(Alignment.TopEnd).size(9.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
                }
            }
        }
    }
}

/** Công tắc hai biểu tượng: mặt trời (Sáng) | mặt trăng (Tối); biểu tượng đang dùng nằm trong vòng tròn sáng. */
@Composable
private fun ThemeSwitch(dark: Boolean, onToggle: () -> Unit) {
    Surface(
        shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.clip(CircleShape).clickable(role = Role.Switch, onClick = onToggle)
            .semantics { contentDescription = if (dark) "Đang dùng giao diện Tối, chạm để chuyển Sáng" else "Đang dùng giao diện Sáng, chạm để chuyển Tối" },
    ) {
        Row(Modifier.padding(4.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            ThemeIcon(Icons.Outlined.LightMode, active = !dark)
            ThemeIcon(Icons.Outlined.DarkMode, active = dark)
        }
    }
}

@Composable
private fun ThemeIcon(icon: ImageVector, active: Boolean) {
    val bg = if (active) MaterialTheme.colorScheme.background else Color.Transparent
    val tint = if (active) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
    Box(Modifier.size(34.dp).clip(CircleShape).background(bg), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
    }
}

/** Thẻ "TỔNG TÀI SẢN" viền xanh: mọi nguồn tiền kể cả đầu tư, % thay đổi tháng này, các ô Ví / Tiết Kiệm / Đầu tư / Sổ Nợ. */
@Composable
fun NetWorthOverviewCard(state: HomeUiState, dashboard: HomeDashboardState, actions: HomeActions, onPickWallet: () -> Unit) {
    Card(
        onClick = actions.openNetWorth,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            CardLabel("TỔNG TÀI SẢN")
            Text(Money.format(dashboard.totalAssets), style = HeroAmountStyle, maxLines = 1)
            dashboard.change?.let { ChangeChip(it.delta, it.percent) }
            val stats = buildList<@Composable (Modifier) -> Unit> {
                add {
                    MiniStat(Icons.Outlined.AccountBalanceWallet, state.selectedWallet?.name ?: "Ví", state.walletAmount, null, it,
                        actions.openWallets, onTitleClick = onPickWallet)
                }
                add { MiniStat(Icons.Outlined.Savings, "Tiết Kiệm", state.netWorth.savings, null, it, actions.openSavings) }
                if (dashboard.invested > 0) {
                    add { MiniStat(Icons.AutoMirrored.Outlined.TrendingUp, "Đầu tư", dashboard.invested, null, it, actions.openInvest) }
                }
                if (state.debtEnabled) {
                    add { MiniStat(Icons.Outlined.Handshake, "Sổ Nợ", state.debt.receivable, state.debt.payable, it, actions.openDebtBook) }
                }
            }
            // 4 ô thì chia 2 hàng cho đủ chỗ số tiền.
            stats.chunked(if (stats.size == 4) 2 else 3).forEach { row ->
                Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { stat -> stat(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
fun CardLabel(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** "+12,4% tháng này" (xanh) hoặc "−3,1% tháng này" (đỏ); đầu tháng chưa có tài sản ⇒ ghi số tiền thay đổi. */
@Composable
private fun ChangeChip(delta: Long, percent: Double?) {
    val color = if (delta >= 0) IncomeColor else ExpenseColor
    val sign = if (delta >= 0) "+" else "−"
    val text = percent?.let { "$sign${Money.percent(abs(it))} tháng này" } ?: "$sign${Money.compact(abs(delta))} tháng này"
    Surface(shape = MaterialTheme.shapes.small, color = color.copy(alpha = 0.14f)) {
        Text(text, color = color, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
    }
}

/** Ô nhỏ: icon + tên, số gọn (334,6tr) và số đầy đủ; Sổ Nợ còn phải trả thì dòng dưới ghi phần nợ (đỏ). */
@Composable
private fun MiniStat(
    icon: ImageVector,
    title: String,
    amount: Long,
    payable: Long?,
    modifier: Modifier,
    onClick: () -> Unit,
    onTitleClick: (() -> Unit)? = null,
) {
    Surface(
        modifier.clip(MaterialTheme.shapes.small).clickable(onClick = onClick),
        shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val titleModifier = onTitleClick?.let { Modifier.clip(MaterialTheme.shapes.extraSmall).clickable(onClick = it) } ?: Modifier
            Row(titleModifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                Text(title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (onTitleClick != null) {
                    Icon(Icons.Filled.ArrowDropDown, contentDescription = "Chọn ví hiển thị", tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp))
                }
            }
            Text(Money.compact(amount), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), maxLines = 1)
            if (payable != null && payable > 0) {
                Text("Nợ ${Money.compact(payable)}", style = MaterialTheme.typography.bodySmall, color = ExpenseColor, maxLines = 1)
            } else {
                Text(Money.format(amount), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
    }
}
