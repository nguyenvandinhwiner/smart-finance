package vn.smartfinance.ui.components

/** Vạch chia trục tung "tròn số" (1, 2, 2,5, 5 × 10ⁿ) cho biểu đồ tiền. Kotlin thuần để kiểm thử. */
object ChartAxis {
    private val STEPS = longArrayOf(1, 2, 25, 5)
    private const val TEN = 10L

    /** Vạch từ 0 tới giá trị ≥ [max], tối đa [count] khoảng; vạch cuối là đỉnh thang đo. */
    fun niceTicks(max: Long, count: Int = 4): List<Long> {
        if (max <= 0) return listOf(0L, 1L)
        val raw = (max + count - 1) / count
        var magnitude = 1L
        while (magnitude * TEN <= raw) magnitude *= TEN
        val step = STEPS.map { if (it == 25L) magnitude * it / TEN else magnitude * it }
            .plus(magnitude * TEN)
            .first { it >= raw }
        val top = (max + step - 1) / step
        return (0..top).map { it * step }
    }
}
