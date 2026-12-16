package vn.smartfinance.ui.feature.update

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import vn.smartfinance.BuildConfig
import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.domain.update.CheckForUpdateUseCase
import vn.smartfinance.domain.update.UpdateCheck
import vn.smartfinance.domain.update.UpdateRepository
import vn.smartfinance.ui.components.toMessage
import javax.inject.Inject

data class UpdateUiState(
    val currentVersion: String = BuildConfig.VERSION_NAME,
    val repo: String = "",
    val checking: Boolean = false,
    val result: UpdateCheck? = null,
    val message: String? = null,
)

@HiltViewModel
class UpdateViewModel @Inject constructor(
    private val updates: UpdateRepository,
    private val check: CheckForUpdateUseCase,
) : ViewModel() {
    private val _state = MutableStateFlow(UpdateUiState())
    val state: StateFlow<UpdateUiState> = _state.asStateFlow()
    private val errors = CoroutineExceptionHandler { _, _ -> _state.update { it.copy(checking = false, message = "Không kiểm tra được phiên bản") } }

    init {
        viewModelScope.launch(errors) { _state.update { it.copy(repo = updates.observeRepo().first()) } }
    }

    fun setRepo(text: String) = _state.update { it.copy(repo = text.take(MAX_REPO), result = null) }

    fun checkNow() {
        if (_state.value.checking) return
        _state.update { it.copy(checking = true, result = null) }
        viewModelScope.launch(errors) {
            val saved = updates.setRepo(_state.value.repo)
            if (saved is AppResult.Failure) return@launch _state.update { it.copy(checking = false, message = saved.error.toMessage()) }
            _state.update { it.copy(repo = updates.observeRepo().first()) }
            when (val r = check(BuildConfig.VERSION_NAME)) {
                is AppResult.Success -> _state.update { it.copy(checking = false, result = r.data) }
                is AppResult.Failure -> _state.update { it.copy(checking = false, message = message(r.error)) }
            }
        }
    }

    fun consumeMessage() = _state.update { it.copy(message = null) }

    private fun message(error: AppError) = when {
        error is AppError.Network && error.code == NOT_FOUND -> "Kho chưa có bản phát hành nào (hoặc sai tên kho / kho riêng tư)"
        error is AppError.Network && error.code == RATE_LIMITED -> "GitHub tạm giới hạn lượt kiểm tra, thử lại sau ít phút"
        else -> error.toMessage()
    }

    private companion object {
        const val MAX_REPO = 140
        const val NOT_FOUND = 404
        const val RATE_LIMITED = 403
    }
}
