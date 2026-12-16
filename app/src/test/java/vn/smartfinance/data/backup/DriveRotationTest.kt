package vn.smartfinance.data.backup

import org.junit.Assert.assertEquals
import org.junit.Test
import vn.smartfinance.data.backup.DriveRotation.BACKUP
import vn.smartfinance.data.backup.DriveRotation.CURRENT
import vn.smartfinance.data.backup.DriveRotation.Op
import vn.smartfinance.data.backup.DriveRotation.UPLOADING

class DriveRotationTest {
    private val uploaded = DriveFile("new", UPLOADING, "2026-12-16T10:00:00Z")

    /** Áp kế hoạch lên danh sách tệp để kiểm tra trạng thái cuối cùng. */
    private fun apply(files: List<DriveFile>): List<DriveFile> {
        val state = files.associateBy { it.id }.toMutableMap()
        DriveRotation.plan(files, uploaded.id).forEach { op ->
            when (op) {
                is Op.Rename -> state[op.fileId] = state.getValue(op.fileId).copy(name = op.newName)
                is Op.Delete -> state.remove(op.fileId)
            }
        }
        return state.values.sortedBy { it.id }
    }

    @Test
    fun `lan dau dong bo chi doi ten ban moi`() {
        assertEquals(listOf(Op.Rename("new", CURRENT)), DriveRotation.plan(listOf(uploaded), "new"))
    }

    @Test
    fun `ban hien tai thanh backup, backup cu hon bi xoa`() {
        val files = listOf(
            uploaded,
            DriveFile("cur", CURRENT, "2026-12-15T10:00:00Z"),
            DriveFile("old1", BACKUP, "2026-12-14T10:00:00Z"),
            DriveFile("old2", BACKUP, "2026-12-13T10:00:00Z"),
        )
        assertEquals(
            listOf(DriveFile("cur", BACKUP, "2026-12-15T10:00:00Z"), DriveFile("new", CURRENT, uploaded.modifiedTime)),
            apply(files),
        )
    }

    @Test
    fun `don dep ban hien tai trung lap va tep tam con sot`() {
        val files = listOf(
            uploaded,
            DriveFile("curOld", CURRENT, "2026-12-10T10:00:00Z"),
            DriveFile("curNew", CURRENT, "2026-12-15T10:00:00Z"),
            DriveFile("stale", UPLOADING, "2026-12-01T10:00:00Z"),
            DriveFile("other", "ghi chu.txt", "2026-12-01T10:00:00Z"),
        )
        val result = apply(files)
        assertEquals(listOf("curNew" to BACKUP, "new" to CURRENT, "other" to "ghi chu.txt"), result.map { it.id to it.name })
    }

    @Test
    fun `khong co ban hien tai thi giu backup moi nhat`() {
        val files = listOf(
            uploaded,
            DriveFile("b1", BACKUP, "2026-12-14T10:00:00Z"),
            DriveFile("b2", BACKUP, "2026-12-12T10:00:00Z"),
        )
        assertEquals(listOf("b1" to BACKUP, "new" to CURRENT), apply(files).map { it.id to it.name })
    }
}
