package vn.smartfinance.domain.finance

import org.junit.Assert.assertEquals
import org.junit.Test

class BudgetUsageTest {

    @Test
    fun `mau theo ty le da dung`() {
        assertEquals(BudgetUsageLevel.NORMAL, BudgetUsage.level(0.0))
        assertEquals(BudgetUsageLevel.NORMAL, BudgetUsage.level(0.71))
        assertEquals(BudgetUsageLevel.NEAR_LIMIT, BudgetUsage.level(0.8))
        assertEquals(BudgetUsageLevel.NEAR_LIMIT, BudgetUsage.level(1.0))
        assertEquals(BudgetUsageLevel.OVER, BudgetUsage.level(1.01))
    }
}
