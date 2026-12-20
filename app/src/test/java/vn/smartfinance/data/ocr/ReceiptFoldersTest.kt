package vn.smartfinance.data.ocr

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReceiptFoldersTest {
    @Test fun `screenshot folders are scanned`() {
        assertTrue(ReceiptFolders.isCandidate("Screenshots", "Pictures/Screenshots/"))
        assertTrue(ReceiptFolders.isCandidate("Ảnh chụp màn hình", null))
        assertTrue(ReceiptFolders.isCandidate(null, "DCIM/Screenshots/"))
    }

    @Test fun `folders saved by bank and wallet apps are scanned`() {
        assertTrue(ReceiptFolders.isCandidate("MB Bank", "Pictures/MB Bank/"))
        assertTrue(ReceiptFolders.isCandidate("Vietcombank", "Pictures/Vietcombank/"))
        assertTrue(ReceiptFolders.isCandidate("TPBank", null))
        assertTrue(ReceiptFolders.isCandidate("MoMo", "Pictures/MoMo/"))
        assertTrue(ReceiptFolders.isCandidate("Techcombank", "DCIM/Techcombank/"))
    }

    @Test fun `camera and chat folders are skipped`() {
        assertFalse(ReceiptFolders.isCandidate("Camera", "DCIM/Camera/"))
        assertFalse(ReceiptFolders.isCandidate("Zalo", "Pictures/Zalo/"))
        assertFalse(ReceiptFolders.isCandidate("Facebook", "Pictures/Facebook/"))
        assertFalse(ReceiptFolders.isCandidate("Abacus", "Pictures/Abacus/")) // "acb" không khớp giữa từ
        assertFalse(ReceiptFolders.isCandidate(null, null))
    }
}
