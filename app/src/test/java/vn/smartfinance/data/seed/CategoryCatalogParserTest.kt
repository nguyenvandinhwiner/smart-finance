package vn.smartfinance.data.seed

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.smartfinance.domain.model.CategoryKind
import vn.smartfinance.domain.model.CategorySet
import java.io.File

/** Kiểm tra tệp asset thật mà app sẽ đọc ở màn Onboarding. */
class CategoryCatalogParserTest {

    private val catalog = CategoryCatalogParser.parse(
        File("src/main/assets/${CategorySeeder.ASSET_FILE}").readText(Charsets.UTF_8),
    )

    /** 30 danh mục xuất hiện trong finance_assist_records.xlsx. */
    private val excelCategories = listOf(
        "Bác Sĩ", "Bảo Trì & Sửa Chữa", "Bị Mất", "Bố Mẹ", "Cho Vay", "Cá Nhân", "Công Việc", "Du Lịch",
        "Giải Trí", "Hiếu/ Hỷ", "Hoá Đơn", "Hưởng Thụ", "Học Tập", "Liên Hoan", "Lãi Suất", "Lương",
        "May Mắn", "Phí & Lệ Phí", "Quà Tặng", "Thu Nhập Khác", "Thu Nợ", "Thưởng", "Thời Trang",
        "Tiền Phong Bì", "Từ Thiện", "Ăn Uống", "Đi Chợ & Siêu Thị", "Đi Lại", "Điều Chỉnh Số Dư", "Đồ Tiện Ích",
    )

    @Test
    fun `co du hai bo danh muc co ban va chi tiet`() {
        CategorySet.entries.forEach { assertNotNull("Thiếu bộ ${it.id}", catalog.set(it.id)) }
    }

    @Test
    fun `bo chi tiet phu du 30 danh muc cua tep Excel`() {
        val names = catalog.set(CategorySet.DETAILED.id)!!.allNames()
        val missing = excelCategories.filterNot { it in names }
        assertTrue("Thiếu: $missing", missing.isEmpty())
    }

    @Test
    fun `ten danh muc khong trung trong moi bo`() {
        catalog.sets.forEach { set ->
            val names = set.allNames()
            assertEquals("Trùng tên trong bộ ${set.id}", names.size, names.toSet().size)
        }
    }

    @Test
    fun `nhom cha luon khai bao kind va mau hop le`() {
        catalog.sets.flatMap { it.groups }.forEach { group ->
            assertNotNull("Nhóm ${group.name} thiếu kind", group.kind)
            (listOf(group) + group.children).forEach {
                assertTrue("Màu sai: ${it.name}", it.color.matches(Regex("^#[0-9A-Fa-f]{6}$")))
            }
        }
    }

    @Test
    fun `danh muc no co kind dung`() {
        val children = catalog.set(CategorySet.DETAILED.id)!!.groups.flatMap { it.children }.associateBy { it.name }
        assertEquals(CategoryKind.LEND, children.getValue("Cho Vay").kind)
        assertEquals(CategoryKind.COLLECT_DEBT, children.getValue("Thu Nợ").kind)
        assertEquals(CategoryKind.BORROW, children.getValue("Đi Vay").kind)
        assertEquals(CategoryKind.REPAY_DEBT, children.getValue("Trả Nợ").kind)
    }

    private fun CategorySetTemplate.allNames(): List<String> =
        groups.flatMap { listOf(it.name) + it.children.map { child -> child.name } }
}
