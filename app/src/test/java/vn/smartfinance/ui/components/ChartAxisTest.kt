package vn.smartfinance.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class ChartAxisTest {
    @Test fun `vach tron so phu dinh gia tri lon nhat`() {
        assertEquals(listOf(0L, 5_000_000, 10_000_000, 15_000_000, 20_000_000), ChartAxis.niceTicks(17_300_000))
        assertEquals(listOf(0L, 250_000, 500_000, 750_000, 1_000_000), ChartAxis.niceTicks(900_000))
        assertEquals(listOf(0L, 1_000_000), ChartAxis.niceTicks(1_000_000, count = 1))
        assertEquals(listOf(0L, 1L), ChartAxis.niceTicks(0))
    }
}
