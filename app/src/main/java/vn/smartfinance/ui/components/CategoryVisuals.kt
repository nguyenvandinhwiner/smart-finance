package vn.smartfinance.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import vn.smartfinance.domain.model.CategoryKind

/**
 * Tên icon trong `default_categories.json` (theo Material Symbols) → emoji, để không phải kéo
 * thư viện material-icons-extended (~30 MB) chỉ cho icon danh mục.
 */
private val ICONS = mapOf(
    "home" to "🏠", "restaurant" to "🍜", "directions_car" to "🛵", "receipt_long" to "🧾",
    "shopping_bag" to "🛍️", "celebration" to "🎉", "movie" to "🎬", "flight" to "✈️",
    "family_restroom" to "👨‍👩‍👧", "redeem" to "🎁", "card_giftcard" to "🎁", "volunteer_activism" to "🤲",
    "payments" to "💵", "work" to "💼", "add_card" to "💳", "handshake" to "🤝",
    "call_made" to "↗️", "call_received" to "↙️", "more_horiz" to "⋯", "tune" to "⚖️",
    "account_balance" to "🏦", "build" to "🔧", "casino" to "🍀", "checkroom" to "👕",
    "emoji_events" to "🏆", "favorite" to "❤️", "kitchen" to "🧺", "local_bar" to "🍻",
    "local_grocery_store" to "🛒", "local_hospital" to "🏥", "mail" to "✉️", "medical_services" to "💊",
    "menu_book" to "📚", "person" to "🙂", "report" to "⚠️", "savings" to "🐷", "school" to "🎓",
    "swap_horiz" to "🔁",
)

fun categoryEmoji(icon: String?, name: String): String =
    ICONS[icon] ?: name.trim().firstOrNull()?.uppercase() ?: "?"

/** "#RRGGBB" → Color; sai định dạng ⇒ màu xám trung tính thay vì crash. */
fun parseHexColor(hex: String?, fallback: Color = Color(0xFF7F8C8D)): Color =
    hex?.removePrefix("#")?.takeIf { it.length == 6 }?.toLongOrNull(16)?.let { Color(0xFF000000 or it) } ?: fallback

@Composable
fun CategoryBadge(icon: String?, name: String, color: String?, size: Dp = 40.dp) {
    val tint = parseHexColor(color)
    Box(
        modifier = Modifier.size(size).background(tint.copy(alpha = 0.22f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(categoryEmoji(icon, name), fontSize = (size.value * 0.45f).sp, color = tint)
    }
}

fun CategoryKind.label(): String = when (this) {
    CategoryKind.EXPENSE -> "Chi tiêu"
    CategoryKind.INCOME -> "Thu nhập"
    CategoryKind.LEND -> "Cho vay"
    CategoryKind.COLLECT_DEBT -> "Thu nợ"
    CategoryKind.BORROW -> "Đi vay"
    CategoryKind.REPAY_DEBT -> "Trả nợ"
    CategoryKind.ADJUSTMENT -> "Điều chỉnh"
}
