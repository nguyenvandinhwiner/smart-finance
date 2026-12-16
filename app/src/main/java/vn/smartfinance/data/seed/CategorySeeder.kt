package vn.smartfinance.data.seed

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import vn.smartfinance.data.local.dao.CategoryDao
import vn.smartfinance.data.local.entity.CategoryEntity
import vn.smartfinance.domain.model.CategoryKind
import vn.smartfinance.domain.model.CategorySet
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CategorySeeder @Inject constructor(
    @ApplicationContext private val context: Context,
    private val categoryDao: CategoryDao,
) {
    /** Đọc bộ danh mục mẫu từ assets (chạy trên IO, ném lỗi nếu asset hỏng — caller bọc dbCall). */
    suspend fun loadTemplate(set: CategorySet): CategorySetTemplate = withContext(Dispatchers.IO) {
        val raw = context.assets.open(ASSET_FILE).bufferedReader().use { it.readText() }
        CategoryCatalogParser.parse(raw).set(set.id) ?: error("Thiếu bộ danh mục '${set.id}'")
    }

    /** Ghi cây danh mục 2 cấp cho hồ sơ. Gọi bên trong DB transaction. */
    suspend fun insert(profileId: Long, template: CategorySetTemplate) {
        template.groups.forEachIndexed { index, group ->
            val groupKind = group.kind ?: CategoryKind.EXPENSE
            val parentId = categoryDao.insert(group.toEntity(profileId, null, groupKind, index))
            group.children.forEachIndexed { childIndex, child ->
                categoryDao.insert(child.toEntity(profileId, parentId, child.kind ?: groupKind, childIndex))
            }
        }
    }

    private fun CategoryTemplate.toEntity(profileId: Long, parentId: Long?, kind: CategoryKind, order: Int) =
        CategoryEntity(
            profileId = profileId,
            parentId = parentId,
            name = name,
            kind = kind,
            color = color,
            icon = icon,
            hidden = false,
            sortOrder = order,
        )

    companion object {
        const val ASSET_FILE = "default_categories.json"
    }
}
