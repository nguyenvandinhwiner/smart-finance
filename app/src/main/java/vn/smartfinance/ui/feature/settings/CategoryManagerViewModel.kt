package vn.smartfinance.ui.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.domain.model.Category
import vn.smartfinance.domain.model.CategoryKind
import vn.smartfinance.domain.repository.CategoryRepository
import vn.smartfinance.domain.repository.ProfileRepository
import vn.smartfinance.ui.components.toMessage
import javax.inject.Inject

data class CategoryGroup(val parent: Category, val children: List<Category>)

data class CategoryManagerUiState(val groups: List<CategoryGroup> = emptyList(), val message: String? = null)

/** Hộp thêm/sửa: [editing] = null là thêm mới; [parent] = null là nhóm cha. */
data class CategoryEdit(val editing: Category?, val parent: Category?)

@HiltViewModel
class CategoryManagerViewModel @Inject constructor(
    private val profiles: ProfileRepository,
    private val categories: CategoryRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(CategoryManagerUiState())
    val state: StateFlow<CategoryManagerUiState> = _state.asStateFlow()
    private var profileId: Long? = null
    private var all: List<Category> = emptyList()
    private val errors = CoroutineExceptionHandler { _, _ -> _state.update { it.copy(message = "Đã xảy ra lỗi không mong muốn") } }

    init {
        viewModelScope.launch(errors) {
            profiles.observeActiveProfileId().filterNotNull().distinctUntilChanged().collectLatest { id ->
                profileId = id
                categories.observeCategories(id, includeHidden = true).collect { list ->
                    all = list
                    _state.update { it.copy(groups = group(list)) }
                }
            }
        }
    }

    fun dismissMessage() = _state.update { it.copy(message = null) }

    fun setHidden(category: Category, hidden: Boolean) {
        val id = profileId ?: return
        viewModelScope.launch(errors) { categories.setHidden(id, category.id, hidden) }
    }

    /** Loại danh mục chỉ chọn khi tạo mới: đổi loại về sau làm sai lệch báo cáo/sổ nợ của giao dịch cũ. */
    fun save(edit: CategoryEdit, name: String, kind: CategoryKind) {
        val id = profileId ?: return
        val trimmed = name.trim()
        val siblings = all.filter { it.parentId == edit.parent?.id && it.id != edit.editing?.id }
        val error = when {
            trimmed.isEmpty() -> "Hãy nhập tên danh mục"
            trimmed.length > MAX_NAME -> "Tên quá dài"
            siblings.any { it.name.equals(trimmed, ignoreCase = true) } -> "Đã có danh mục \"$trimmed\" ở cùng cấp"
            else -> null
        }
        if (error != null) return _state.update { it.copy(message = error) }
        val category = edit.editing?.copy(name = trimmed) ?: Category(
            profileId = id,
            parentId = edit.parent?.id,
            name = trimmed,
            kind = kind,
            color = edit.parent?.color ?: DEFAULT_COLOR,
            icon = edit.parent?.icon ?: DEFAULT_ICON,
            sortOrder = siblings.size,
        )
        viewModelScope.launch(errors) {
            val result = categories.save(category)
            if (result is AppResult.Failure) _state.update { it.copy(message = result.error.toMessage()) }
        }
    }

    private fun group(list: List<Category>): List<CategoryGroup> {
        val children = list.filter { it.parentId != null }.groupBy { it.parentId }
        return list.filter { it.parentId == null }.sortedBy { it.sortOrder }
            .map { parent -> CategoryGroup(parent, children[parent.id].orEmpty().sortedBy { it.sortOrder }) }
    }

    private companion object {
        const val MAX_NAME = 40
        const val DEFAULT_COLOR = "#95A5A6"
        const val DEFAULT_ICON = "more_horiz"
    }
}
