package vn.smartfinance.ui.components

import kotlin.math.atan2
import kotlin.math.hypot

/** Tìm lát biểu đồ tròn bị chạm. Lát bắt đầu ở 12 giờ, đi theo chiều kim đồng hồ, độ rộng theo [percents] (tổng ≈ 100). */
object PieHitTest {
    /**
     * Chỉ số lát tại điểm ([x], [y]) trong khung [width]×[height], hoặc null khi chạm ra ngoài vòng hay vào lỗ giữa.
     * [innerRatio] = bán kính lỗ / bán kính ngoài (0 = bánh tròn đặc).
     */
    fun sliceAt(x: Float, y: Float, width: Float, height: Float, percents: List<Double>, innerRatio: Float): Int? {
        val outer = minOf(width, height) / 2
        val dx = x - width / 2
        val dy = y - height / 2
        val distance = hypot(dx, dy)
        if (percents.isEmpty() || outer <= 0f || distance > outer || distance < outer * innerRatio) return null
        val fromTop = (Math.toDegrees(atan2(dy, dx).toDouble()) + FULL_TURN + QUARTER_TURN) % FULL_TURN
        val total = percents.sum().takeIf { it > 0 } ?: return null
        var end = 0.0
        percents.forEachIndexed { i, p ->
            end += p / total * FULL_TURN
            if (fromTop < end) return i
        }
        return percents.lastIndex
    }

    private const val FULL_TURN = 360.0
    private const val QUARTER_TURN = 90.0
}
