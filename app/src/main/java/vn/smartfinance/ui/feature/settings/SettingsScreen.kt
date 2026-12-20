package vn.smartfinance.ui.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import vn.smartfinance.domain.model.AppFeature
import vn.smartfinance.domain.repository.FeatureConfigRepository
import vn.smartfinance.domain.repository.ProfileRepository
import vn.smartfinance.ui.components.BackTopBar
import javax.inject.Inject

/** Cờ tính năng hiển thị ở Cài đặt. DRIVE_SYNC do màn Dữ Liệu quản lý (gắn với việc kết nối Drive). */
private val TOGGLES = listOf(
    AppFeature.DEBT_BOOK to ("Sổ Nợ" to "Mục Sổ Nợ & Cho Vay (tab Cài đặt) và ô Sổ nợ ở tab Ví"),
    AppFeature.INVESTMENT to ("Đầu Tư" to "Chứng khoán, tiết kiệm, vàng, crypto + Tổng Tài Sản Ròng Toàn Diện"),
    AppFeature.FIRE_TRACKER to ("Tự do Tài chính (FIRE)" to "FI Number theo 3 mức rút vốn, dự phóng số năm còn lại"),
    AppFeature.SMART_SUGGESTIONS to ("Gợi ý thông minh (AI)" to "Gợi ý danh mục cha–con và ngân sách theo cách bạn chi tiêu"),
    AppFeature.BANK_NOTIFICATION_SCAN to ("Quét tự động" to "Đọc thông báo ngân hàng/ví, SMS & OCR ảnh biên lai"),
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val profiles: ProfileRepository,
    private val features: FeatureConfigRepository,
) : ViewModel() {
    private val _flags = MutableStateFlow<Map<AppFeature, Boolean>>(emptyMap())
    val flags: StateFlow<Map<AppFeature, Boolean>> = _flags.asStateFlow()
    private var profileId: Long? = null
    private val errors = CoroutineExceptionHandler { _, _ -> }

    init {
        viewModelScope.launch(errors) {
            profiles.observeActiveProfileId().filterNotNull().distinctUntilChanged().collectLatest { id ->
                profileId = id
                features.observeFeatures(id).collect { _flags.value = it }
            }
        }
    }

    fun set(feature: AppFeature, enabled: Boolean) {
        val id = profileId ?: return
        viewModelScope.launch(errors) { features.setEnabled(id, feature, enabled) }
    }
}

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenCategories: () -> Unit,
    onOpenCapture: () -> Unit,
    onOpenAi: () -> Unit,
    onOpenUpdate: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val flags by viewModel.flags.collectAsStateWithLifecycle()
    Scaffold(topBar = { BackTopBar("Tuỳ chỉnh", "Cài đặt", onBack) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())) {
            SectionTitle("Tính năng")
            TOGGLES.forEach { (feature, texts) ->
                val enabled = flags[feature] ?: feature.defaultEnabled
                ListItem(
                    headlineContent = { Text(texts.first) },
                    supportingContent = { Text(texts.second) },
                    trailingContent = { Switch(checked = enabled, onCheckedChange = { viewModel.set(feature, it) }) },
                    modifier = Modifier.clickable { viewModel.set(feature, !enabled) },
                )
            }
            ListItem(
                headlineContent = { Text("Thiết lập Quét tự động") },
                supportingContent = { Text("Cấp quyền đọc thông báo, pin không hạn chế, giờ nhắc, OCR ảnh chụp") },
                trailingContent = { Text("›") },
                modifier = Modifier.clickable(onClick = onOpenCapture),
            )
            HorizontalDivider()
            SectionTitle("Trí tuệ nhân tạo")
            ListItem(
                headlineContent = { Text("Trợ lý AI (Gemini / Claude / Offline)") },
                supportingContent = { Text("Chọn nhà cung cấp, dán API Key, kiểm tra kết nối") },
                trailingContent = { Text("›") },
                modifier = Modifier.clickable(onClick = onOpenAi),
            )
            HorizontalDivider()
            SectionTitle("Phân loại")
            ListItem(
                headlineContent = { Text("Quản lý Danh mục Cha – Con") },
                supportingContent = { Text("Thêm, đổi tên, ẩn/hiện danh mục") },
                trailingContent = { Text("›") },
                modifier = Modifier.clickable(onClick = onOpenCategories),
            )
            HorizontalDivider()
            SectionTitle("Ứng dụng")
            ListItem(
                headlineContent = { Text("Kiểm tra phiên bản mới") },
                supportingContent = { Text("Tải bản cập nhật APK từ GitHub Releases") },
                trailingContent = { Text("›") },
                modifier = Modifier.clickable(onClick = onOpenUpdate),
            )
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp),
    )
}
