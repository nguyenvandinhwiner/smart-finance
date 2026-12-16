package vn.smartfinance.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Emerald = Color(0xFF2BB673)
private val EmeraldDark = Color(0xFF1E8A56)
private val Amber = Color(0xFFF5A623)
private val Rose = Color(0xFFE5484D)

/** Màu số tiền thu (dương) / chi (âm), dùng chung cho mọi màn. */
val IncomeColor = Color(0xFF3DD68C)
val ExpenseColor = Color(0xFFFF6B6B)

/** Cảnh báo (ngân sách chi nhanh hơn tiến độ ngày). */
val WarningColor = Color(0xFFF5A623)

private val DarkColors = darkColorScheme(
    primary = Emerald,
    onPrimary = Color.White, // mặc định Material của nền tối là tím đậm ⇒ chữ trên nút xanh khó đọc
    secondary = Amber,
    error = Rose,
    background = Color(0xFF0F1115),
    surface = Color(0xFF171A20),
    surfaceVariant = Color(0xFF222630),
)

private val LightColors = lightColorScheme(
    primary = EmeraldDark,
    onPrimary = Color.White,
    secondary = Amber,
    error = Rose,
)

/** Dark Mode là mặc định; chế độ sáng sẽ bật được trong Cài đặt (Bước 3). */
@Composable
fun SmartFinanceTheme(darkTheme: Boolean = true, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (darkTheme) DarkColors else LightColors, content = content)
}
