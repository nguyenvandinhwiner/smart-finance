package vn.smartfinance.ui.feature.debt

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.smartfinance.ui.components.initials

class PersonAvatarTest {

    @Test fun `chu cai dau toi da 2 tu`() {
        assertEquals("AT", initials(" A   Toàn "))
        assertEquals("NV", initials("nguyễn văn an"))
        assertEquals("T", initials("Toan"))
        assertEquals("?", initials("  "))
    }

    @Test fun `nhan dien don vi to chuc`() {
        assertTrue(isOrganization("Phòng Kỹ thuật"))
        assertTrue(isOrganization("Ban tác chiến"))
        assertTrue(isOrganization("Cty ABC"))
        assertFalse(isOrganization("Bảo Anh"))
        assertFalse(isOrganization("A Toàn"))
    }
}
