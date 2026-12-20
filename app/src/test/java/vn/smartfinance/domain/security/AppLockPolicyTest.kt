package vn.smartfinance.domain.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.smartfinance.core.security.PinHasher

class AppLockPolicyTest {

    @Test fun `pin must be 4 to 8 digits`() {
        assertTrue(AppLockPolicy.isValidPin("1234"))
        assertTrue(AppLockPolicy.isValidPin("12345678"))
        assertFalse(AppLockPolicy.isValidPin("123"))
        assertFalse(AppLockPolicy.isValidPin("123456789"))
        assertFalse(AppLockPolicy.isValidPin("12a4"))
        assertFalse(AppLockPolicy.isValidPin("１２３４")) // chữ số toàn chiều rộng
    }

    @Test fun `lockout starts at fifth failure and doubles up to fifteen minutes`() {
        assertEquals(0L, AppLockPolicy.lockoutMillis(4))
        assertEquals(30_000L, AppLockPolicy.lockoutMillis(5))
        assertEquals(60_000L, AppLockPolicy.lockoutMillis(6))
        assertEquals(15 * 60_000L, AppLockPolicy.lockoutMillis(40))
        assertEquals(1, AppLockPolicy.attemptsLeft(4))
        assertEquals(0, AppLockPolicy.attemptsLeft(9))
    }

    @Test fun `relock after timeout or when clock moves backwards`() {
        assertFalse(AppLockPolicy.shouldRelock(enabled = true, backgroundAt = 1_000, now = 30_999, timeoutMillis = 30_000))
        assertTrue(AppLockPolicy.shouldRelock(enabled = true, backgroundAt = 1_000, now = 31_000, timeoutMillis = 30_000))
        assertTrue(AppLockPolicy.shouldRelock(enabled = true, backgroundAt = 1_000, now = 500, timeoutMillis = 30_000))
        assertTrue(AppLockPolicy.shouldRelock(enabled = true, backgroundAt = 1_000, now = 1_000, timeoutMillis = 0))
        assertFalse(AppLockPolicy.shouldRelock(enabled = false, backgroundAt = 1_000, now = 99_000, timeoutMillis = 0))
        assertFalse(AppLockPolicy.shouldRelock(enabled = true, backgroundAt = null, now = 99_000, timeoutMillis = 0))
    }

    @Test fun `fingerprint only offered when pin on, user opted in and device ready`() {
        val on = AppLockState(enabled = true, biometricEnabled = true)
        assertTrue(AppLockPolicy.canUseBiometric(on, deviceReady = true))
        assertFalse(AppLockPolicy.canUseBiometric(on, deviceReady = false))
        assertFalse(AppLockPolicy.canUseBiometric(on.copy(enabled = false), deviceReady = true))
        assertFalse(AppLockPolicy.canUseBiometric(on.copy(biometricEnabled = false), deviceReady = true))
    }

    @Test fun `pin hash verifies only the same pin and uses fresh salt`() {
        val stored = PinHasher.hash("2468")
        assertTrue(PinHasher.verify("2468", stored))
        assertFalse(PinHasher.verify("2469", stored))
        assertTrue(stored != PinHasher.hash("2468"))
        assertFalse(PinHasher.verify("2468", "hỏng"))
        assertFalse(PinHasher.verify("2468", "v1:%%%:%%%"))
    }
}
