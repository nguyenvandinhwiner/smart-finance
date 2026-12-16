package vn.smartfinance.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import vn.smartfinance.domain.usecase.ResolveStartUseCase
import vn.smartfinance.domain.usecase.StartDestination
import vn.smartfinance.ui.feature.onboarding.OnboardingScreen
import javax.inject.Inject

sealed interface RootState {
    data object Loading : RootState
    data object Onboarding : RootState
    data object Main : RootState
}

/** Quyết định điểm vào MỘT lần lúc mở app; Onboarding tự báo hoàn tất để hiện báo cáo nhập trước. */
@HiltViewModel
class RootViewModel @Inject constructor(private val resolveStart: ResolveStartUseCase) : ViewModel() {
    private val _state = MutableStateFlow<RootState>(RootState.Loading)
    val state: StateFlow<RootState> = _state.asStateFlow()

    init {
        // Lỗi đọc DB lúc khởi động ⇒ vẫn cho vào Onboarding thay vì crash.
        val handler = CoroutineExceptionHandler { _, _ -> _state.value = RootState.Onboarding }
        viewModelScope.launch(handler) {
            _state.value = when (resolveStart()) {
                StartDestination.Onboarding -> RootState.Onboarding
                is StartDestination.Main -> RootState.Main
            }
        }
    }

    fun onOnboardingFinished() {
        _state.value = RootState.Main
    }
}

@Composable
fun AppRoot(openReview: Boolean = false, onReviewOpened: () -> Unit = {}, viewModel: RootViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    when (state) {
        RootState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        RootState.Onboarding -> OnboardingScreen(onFinished = viewModel::onOnboardingFinished)
        RootState.Main -> MainNavigation(openReview, onReviewOpened)
    }
}
