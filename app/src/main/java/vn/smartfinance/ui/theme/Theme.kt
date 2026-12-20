package vn.smartfinance.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * Bản sắc theo mẫu `giao dien/` (D50): nền than xanh đậm, thẻ xám xanh có viền mảnh, xanh lá tươi là màu chính
 * và màu tiền thu; hồng đỏ cho tiền chi, vàng cho cảnh báo. Có bản Sáng/Tối (D52).
 */
private val Ink = Color(0xFF0E1319)
private val InkSurface = Color(0xFF161D26)
private val InkPanel = Color(0xFF1E2631)
private val InkLine = Color(0xFF2A3440)
private val Mist = Color(0xFFF1F4F7)
private val MistDim = Color(0xFF98A2AF)
private val Leaf = Color(0xFF14C45A)
private val LeafDeep = Color(0xFF0E9A47)
private val Brass = Color(0xFFE3BE62)
private val Alarm = Color(0xFFFF6B72)

/** true khi đang dùng giao diện Tối — để các màu riêng (thu/chi/cảnh báo) đổi theo nền. */
val LocalDarkTheme = staticCompositionLocalOf { true }

/** Màu số tiền thu (dương) / chi (âm), dùng chung cho mọi màn; bản Sáng đậm hơn để đọc rõ trên nền trắng. */
val IncomeColor: Color
    @Composable @ReadOnlyComposable get() = if (LocalDarkTheme.current) Color(0xFF22D86C) else Color(0xFF0B8A40)
val ExpenseColor: Color
    @Composable @ReadOnlyComposable get() = if (LocalDarkTheme.current) Color(0xFFFF7A85) else Color(0xFFD63A4E)

/** Cảnh báo (ngân sách chi nhanh hơn tiến độ ngày). */
val WarningColor: Color
    @Composable @ReadOnlyComposable get() = if (LocalDarkTheme.current) Brass else Color(0xFFA77400)

private val DarkColors = darkColorScheme(
    primary = Leaf,
    onPrimary = Color.White,
    // Nút + (FAB) xanh lá tươi như mẫu.
    primaryContainer = Leaf,
    onPrimaryContainer = Color.White,
    secondary = Brass,
    onSecondary = Color(0xFF2A1F00),
    secondaryContainer = InkPanel,
    onSecondaryContainer = Mist,
    tertiary = Color(0xFF22D86C),
    onTertiary = Ink,
    error = Alarm,
    background = Ink,
    onBackground = Mist,
    surface = Ink,
    onSurface = Mist,
    surfaceVariant = InkPanel,
    onSurfaceVariant = MistDim,
    surfaceContainerLowest = Ink,
    surfaceContainerLow = InkSurface,
    surfaceContainer = InkSurface,
    surfaceContainerHigh = InkPanel,
    surfaceContainerHighest = InkPanel,
    outline = InkLine,
    outlineVariant = InkLine,
)

private val LightColors = lightColorScheme(
    primary = LeafDeep,
    onPrimary = Color.White,
    primaryContainer = Leaf,
    onPrimaryContainer = Color.White,
    secondary = Color(0xFF8A6A12),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFEAEFF4),
    onSecondaryContainer = Color(0xFF111820),
    tertiary = Color(0xFF0B8A40),
    error = Color(0xFFC8374F),
    background = Color(0xFFF3F5F8),
    onBackground = Color(0xFF111820),
    surface = Color(0xFFF3F5F8),
    onSurface = Color(0xFF111820),
    surfaceVariant = Color(0xFFE4E9EF),
    onSurfaceVariant = Color(0xFF5B6674),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color(0xFFEAEFF4),
    surfaceContainerHighest = Color(0xFFE4E9EF),
    outline = Color(0xFFD5DCE4),
    outlineVariant = Color(0xFFDDE3EA),
)

/** Chữ số đều cột: số tiền trong danh sách thẳng hàng theo hàng đơn vị. */
private const val TABULAR = "tnum"

private val Base = Typography()

private val AppTypography = Typography(
    displaySmall = Base.displaySmall.copy(fontWeight = FontWeight.Black, letterSpacing = (-1).sp, fontFeatureSettings = TABULAR),
    headlineLarge = Base.headlineLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
    headlineMedium = Base.headlineMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp, fontFeatureSettings = TABULAR),
    headlineSmall = Base.headlineSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.25).sp),
    titleLarge = Base.titleLarge.copy(fontWeight = FontWeight.SemiBold),
    titleMedium = Base.titleMedium.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = TABULAR),
    titleSmall = Base.titleSmall.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = TABULAR),
    bodyLarge = Base.bodyLarge.copy(fontFeatureSettings = TABULAR),
    bodyMedium = Base.bodyMedium.copy(lineHeight = 21.sp, fontFeatureSettings = TABULAR),
    bodySmall = Base.bodySmall.copy(lineHeight = 18.sp, fontFeatureSettings = TABULAR),
    labelLarge = Base.labelLarge.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = TABULAR),
    labelMedium = Base.labelMedium.copy(fontFeatureSettings = TABULAR),
    labelSmall = Base.labelSmall.copy(fontFeatureSettings = TABULAR),
)

/** Số tiền lớn nhất màn hình (thẻ Tài sản ròng, tổng kết tháng). */
val HeroAmountStyle: TextStyle = AppTypography.displaySmall.copy(fontSize = 38.sp, lineHeight = 44.sp)

/** Bo góc theo cấp: chip/ô nhỏ 10, thẻ 18, hộp thoại 24, khối lớn 28. */
private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

/** Dark Mode là mặc định. */
@Composable
fun SmartFinanceTheme(darkTheme: Boolean = true, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalDarkTheme provides darkTheme) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}
