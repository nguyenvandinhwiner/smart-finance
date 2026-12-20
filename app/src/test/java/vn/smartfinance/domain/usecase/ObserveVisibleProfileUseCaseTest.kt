package vn.smartfinance.domain.usecase

import org.junit.Assert.assertEquals
import org.junit.Test
import vn.smartfinance.domain.usecase.ObserveVisibleProfileUseCase.Companion.SIGNED_OUT_PROFILE_ID

class ObserveVisibleProfileUseCaseTest {
    @Test fun `dang xuat thi an ho so de so lieu ve 0`() {
        assertEquals(SIGNED_OUT_PROFILE_ID, ObserveVisibleProfileUseCase.visibleId(7, signedOut = true))
    }

    @Test fun `dang nhap lai thi hien ho so dang mo`() {
        assertEquals(7L, ObserveVisibleProfileUseCase.visibleId(7, signedOut = false))
    }
}
