package vn.smartfinance.domain.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.smartfinance.core.common.AppResult

class AppVersionTest {
    @Test fun `compares numeric parts with optional v prefix`() {
        assertTrue(AppVersion.isNewer("v1.0.1", "1.0.0"))
        assertTrue(AppVersion.isNewer("1.10.0", "1.9.9"))
        assertFalse(AppVersion.isNewer("v1.0", "1.0.0"))
        assertFalse(AppVersion.isNewer("0.9.0", "1.0.0"))
    }

    @Test fun `pre-release is older than the final release`() {
        assertFalse(AppVersion.isNewer("1.1.0-beta1", "1.1.0"))
        assertTrue(AppVersion.isNewer("1.1.0", "1.1.0-beta1"))
        assertTrue(AppVersion.isNewer("1.1.0-beta2", "1.1.0-beta1"))
    }

    @Test fun `repository name accepts owner slash repo or a github url`() {
        assertEquals(AppResult.Success("ten/smart-finance"), CheckForUpdateUseCase.validateRepo(" https://github.com/ten/smart-finance/ "))
        assertEquals(AppResult.Success(""), CheckForUpdateUseCase.validateRepo(""))
        assertTrue(CheckForUpdateUseCase.validateRepo("ten/../x y") is AppResult.Failure)
        assertTrue(CheckForUpdateUseCase.validateRepo("https://evil.com/a/b") is AppResult.Failure)
    }
}
