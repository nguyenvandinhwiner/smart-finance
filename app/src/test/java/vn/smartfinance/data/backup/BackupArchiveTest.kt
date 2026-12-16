package vn.smartfinance.data.backup

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream

class BackupArchiveTest {
    private val database = "SQLite format 3\u0000 dữ liệu giả lập số dư 12.345.000".toByteArray()
    private val password = "mat-khau-manh"

    private fun archive(): ByteArray = ByteArrayOutputStream().also {
        BackupArchive.write(it, database, password.toCharArray(), schemaVersion = 1, now = 42L)
    }.toByteArray()

    @Test
    fun `sao luu roi khoi phuc dung mat khau tra lai nguyen du lieu`() {
        val (manifest, restored) = BackupArchive.read(ByteArrayInputStream(archive()), password.toCharArray())
        assertArrayEquals(database, restored)
        assertEquals(1, manifest.schemaVersion)
        assertEquals(42L, manifest.createdAt)
    }

    @Test(expected = WrongPasswordException::class)
    fun `sai mat khau bi tu choi`() {
        BackupArchive.read(ByteArrayInputStream(archive()), "sai-mat-khau".toCharArray())
    }

    @Test
    fun `tep zip khong chua du lieu goc dang ro`() {
        val entries = ZipInputStream(ByteArrayInputStream(archive())).use { zip ->
            generateSequence { zip.nextEntry }.associate { it.name to zip.readBytes() }
        }
        assertEquals(setOf("manifest.json", "database.enc"), entries.keys)
        val payload = String(entries.getValue("database.enc"), Charsets.ISO_8859_1)
        assertFalse(payload.contains("SQLite format 3"))
    }

    @Test(expected = WrongPasswordException::class)
    fun `du lieu bi sua bi phat hien`() {
        val bytes = archive()
        val tampered = ByteArrayOutputStream()
        val zipIn = ZipInputStream(ByteArrayInputStream(bytes))
        java.util.zip.ZipOutputStream(tampered).use { out ->
            generateSequence { zipIn.nextEntry }.forEach { entry ->
                val data = zipIn.readBytes()
                if (entry.name == "database.enc") data[0] = (data[0].toInt() xor 1).toByte()
                out.putNextEntry(java.util.zip.ZipEntry(entry.name)); out.write(data); out.closeEntry()
            }
        }
        BackupArchive.read(ByteArrayInputStream(tampered.toByteArray()), password.toCharArray())
    }
}
