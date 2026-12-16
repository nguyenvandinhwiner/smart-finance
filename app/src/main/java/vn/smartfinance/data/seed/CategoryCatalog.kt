package vn.smartfinance.data.seed

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import vn.smartfinance.domain.model.CategoryKind

/** Cấu trúc của `assets/default_categories.json`. */
@Serializable
data class CategoryCatalog(val version: Int, val sets: List<CategorySetTemplate>) {
    fun set(id: String): CategorySetTemplate? = sets.firstOrNull { it.id == id }
}

@Serializable
data class CategorySetTemplate(
    val id: String,
    val name: String,
    val description: String = "",
    val groups: List<CategoryTemplate>,
)

/** Nhóm cha có `children`; danh mục con không khai `kind` thì kế thừa từ nhóm cha. */
@Serializable
data class CategoryTemplate(
    val name: String,
    val kind: CategoryKind? = null,
    val icon: String,
    val color: String,
    val children: List<CategoryTemplate> = emptyList(),
)

object CategoryCatalogParser {
    private val json = Json { ignoreUnknownKeys = true }

    fun parse(raw: String): CategoryCatalog = json.decodeFromString(CategoryCatalog.serializer(), raw)
}
