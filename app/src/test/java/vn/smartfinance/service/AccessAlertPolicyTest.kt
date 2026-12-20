package vn.smartfinance.service

import org.junit.Assert.assertEquals
import org.junit.Test
import vn.smartfinance.service.AccessAlertAction.CLEAR
import vn.smartfinance.service.AccessAlertAction.NONE
import vn.smartfinance.service.AccessAlertAction.SHOW

class AccessAlertPolicyTest {
    private fun decide(access: Boolean, scan: Boolean, alerted: Boolean, running: Boolean = true) =
        AccessAlertPolicy.decide(AccessAlertPolicy.problem(access, running, scan), alerted)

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
        assertEquals(NONE, decide(access = true, scan = false, alerted = false, running = false))
    }

    @Test fun `nothing to do when access is granted and no alert is shown`() {
        assertEquals(NONE, decide(access = true, scan = true, alerted = false))
    }

    @Test fun `access granted but listener stopped by the system is a problem`() {
        assertEquals(AccessProblem.LISTENER_STOPPED, AccessAlertPolicy.problem(hasAccess = true, listenerRunning = false, scanEnabled = true))
        assertEquals(SHOW, decide(access = true, scan = true, alerted = false, running = false))
        assertEquals(CLEAR, decide(access = true, scan = true, alerted = true, running = true))
    }

    @Test fun `missing access wins over a stopped listener`() {
        assertEquals(AccessProblem.NO_ACCESS, AccessAlertPolicy.problem(hasAccess = false, listenerRunning = false, scanEnabled = true))
    }
}
