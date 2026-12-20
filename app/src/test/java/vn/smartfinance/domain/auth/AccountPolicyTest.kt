package vn.smartfinance.domain.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.smartfinance.core.session.StorageNames
import vn.smartfinance.domain.model.DriveSyncSettings
import vn.smartfinance.domain.model.StorageMode
import vn.smartfinance.domain.usecase.LogoutUseCase

class AccountPolicyTest {
    @Test fun `ten dang nhap khong phan biet hoa thuong va khoang trang`() {
        assertEquals(AccountPolicy.key(" Minh "), AccountPolicy.key("minh"))
    }

    @Test fun `ten dang nhap hop le gom chu co dau so va dau cham`() {
        assertNull(AccountPolicy.usernameError("Minh.Anh_99"))
        assertNull(AccountPolicy.usernameError("Đức"))
    }

    @Test fun `ten dang nhap qua ngan hoac co ky tu la bi tu choi`() {
        assertNotNull(AccountPolicy.usernameError("ab"))
        assertNotNull(AccountPolicy.usernameError("minh anh"))
        assertNotNull(AccountPolicy.usernameError("a/b/c"))
        assertNotNull(AccountPolicy.usernameError("x".repeat(AccountPolicy.MAX_USERNAME + 1)))
    }

    @Test fun `mat khau phai du dai va khop khi nhap lai`() {
        assertNull(AccountPolicy.passwordError("matkhau1", "matkhau1"))
        assertNotNull(AccountPolicy.passwordError("12345"))
        assertNotNull(AccountPolicy.passwordError("      "))
        assertNotNull(AccountPolicy.passwordError("matkhau1", "matkhau2"))
    }

    @Test fun `tai khoan nhan du lieu cu giu ten tep cu, tai khoan khac co tep rieng`() {
        assertEquals("", AccountPolicy.storageSuffix(1, claimsLegacyData = true))
        assertEquals("_u2", AccountPolicy.storageSuffix(2, claimsLegacyData = false))
        assertEquals(StorageNames.LEGACY_DATABASE, StorageNames.forSuffix("").database)
        val other = StorageNames.forSuffix("_u2")
        assertEquals("smart_finance_u2.db", other.database)
        assertEquals("app_prefs_u2", other.preferences)
        assertEquals("secure_store_u2", other.secureStore)
        assertEquals("app_lock_u2", other.appLock)
        assertEquals("attachments_u2", other.attachments)
    }

    @Test fun `chua dang nhap thi khong co tep CSDL va khong trung tep cua tai khoan nao`() {
        val guest = StorageNames.SIGNED_OUT
        assertNull(guest.database)
        val legacy = StorageNames.forSuffix("")
        assertFalse(guest.preferences == legacy.preferences || guest.secureStore == legacy.secureStore || guest.appLock == legacy.appLock)
    }

    @Test fun `thu muc Drive mac dinh tach theo ten tru tai khoan nhan du lieu cu`() {
        assertEquals(DriveSyncSettings.DEFAULT_DRIVE_FOLDER, AccountPolicy.defaultDriveFolder("minh", legacySuffix = true))
        assertEquals("${DriveSyncSettings.DEFAULT_DRIVE_FOLDER}/minh", AccountPolicy.defaultDriveFolder(" minh ", legacySuffix = false))
    }

    @Test fun `chi dong bo truoc khi dang xuat khi da ket noi Drive`() {
        assertTrue(LogoutUseCase.shouldSync(DriveSyncSettings(storageMode = StorageMode.GOOGLE_DRIVE)))
        assertFalse(LogoutUseCase.shouldSync(DriveSyncSettings(storageMode = StorageMode.OFFLINE)))
        assertFalse(LogoutUseCase.shouldSync(DriveSyncSettings(storageMode = StorageMode.GOOGLE_DRIVE, signedOut = true)))
    }
}
