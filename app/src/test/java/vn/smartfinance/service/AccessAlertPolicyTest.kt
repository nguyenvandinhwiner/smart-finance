package vn.smartfinance.service

import org.junit.Assert.assertEquals
import org.junit.Test
import vn.smartfinance.service.AccessAlertAction.CLEAR
import vn.smartfinance.service.AccessAlertAction.NONE
import vn.smartfinance.service.AccessAlertAction.SHOW

class AccessAlertPolicyTest {
    private fun decide(access: Boolean, scan: Boolean, alerted: Boolean) = AccessAlertPolicy.decide(access, scan, alerted)

    @Test fun `lost access while scan is on shows the alert once`() {
        assertEquals(SHOW, decide(access = false, scan = true, alerted = false))
        assertEquals(NONE, decide(access = false, scan = true, alerted = true))
    }

    @Test fun `access back clears a shown alert`() {
        assertEquals(CLEAR, decide(access = true, scan = true, alerted = true))
        assertEquals(CLEAR, decide(access = true, scan = false, alerted = true))
    }

    @Test fun `turning scan off clears the alert and never warns`() {
        assertEquals(CLEAR, decide(access = false, scan = false, alerted = true))
        assertEquals(NONE, decide(access = false, scan = false, alerted = false))
    }

    @Test fun `nothing to do when access is granted and no alert is shown`() {
        assertEquals(NONE, decide(access = true, scan = true, alerted = false))
    }
}
