package vn.smartfinance.ui.feature.onboarding

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import vn.smartfinance.domain.model.ProfilePurpose
import vn.smartfinance.domain.model.StorageMode
import vn.smartfinance.ui.components.XLSX_MIME
import vn.smartfinance.ui.components.displayName
import vn.smartfinance.ui.components.rememberDriveAuthorization

@Composable
internal fun ProfileStep(
    state: OnboardingUiState,
    onName: (String) -> Unit,
    onPurpose: (ProfilePurpose) -> Unit,
    onRestore: () -> Unit,
) {
    StepTitle("Tạo hồ sơ đầu tiên", "Mỗi hồ sơ có ví, danh mục và giao dịch riêng. Bạn có thể thêm hồ sơ khác sau.")
    OutlinedTextField(
        value = state.profileName,
        onValueChange = onName,
        label = { Text("Tên hồ sơ") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    Text("Mục đích sử dụng", style = MaterialTheme.typography.titleSmall)
    ProfilePurpose.entries.forEach { purpose ->
        ChoiceCard(purpose.defaultName(), purpose.description(), state.purpose == purpose) { onPurpose(purpose) }
    }
    TextButton(onClick = onRestore, enabled = !state.busy) { Text("Đã có bản sao lưu (.zip)? Khôi phục từ máy cũ") }
}

@Composable
internal fun CategoryStep(
    state: OnboardingUiState,
    onChoice: (CategoryChoice) -> Unit,
    onImportFile: (String, String?) -> Unit,
) {
    val context = LocalContext.current
    val pickExcel = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onImportFile(uri.toString(), context.displayName(uri))
    }
    StepTitle("Chọn bộ danh mục", "Danh mục dùng để phân loại thu chi. Bạn có thể sửa, ẩn hoặc thêm bất cứ lúc nào.")
    ChoiceCard("Cơ bản", "Ít danh mục, dễ bắt đầu.", state.categoryChoice == CategoryChoice.BASIC) {
        onChoice(CategoryChoice.BASIC)
    }
    ChoiceCard("Chi tiết 2 cấp", "Nhóm cha – danh mục con, theo dõi sát từng khoản.", state.categoryChoice == CategoryChoice.DETAILED) {
        onChoice(CategoryChoice.DETAILED)
    }
    ChoiceCard(
        title = "Nhập từ file Excel có sẵn",
        subtitle = state.importFileName?.let { "Đã chọn: $it" }
            ?: "Tệp finance_assist_records.xlsx (11 cột chuẩn). Ví và danh mục được tạo tự động.",
        selected = state.categoryChoice == CategoryChoice.IMPORT_EXCEL,
    ) { pickExcel.launch(arrayOf(XLSX_MIME)) }
}

@Composable
internal fun StorageStep(state: OnboardingUiState, viewModel: OnboardingViewModel) {
    val authorize = rememberDriveAuthorization(viewModel::onDriveAuthorized, viewModel::onDriveAuthFailed)
    StepTitle("Chọn chế độ lưu trữ", "Dữ liệu luôn nằm trên máy. Google Drive chỉ dùng để sao lưu tệp Excel.")
    ChoiceCard("Chỉ lưu Offline trên máy", "Riêng tư tuyệt đối, không cần mạng.", state.storageMode == StorageMode.OFFLINE) {
        viewModel.setStorageMode(StorageMode.OFFLINE)
    }
    ChoiceCard(
        title = "Kết nối Google Drive cá nhân",
        subtitle = "Đăng nhập tài khoản Google của bạn; ứng dụng chỉ truy cập thư mục do nó tạo ra.",
        selected = state.storageMode == StorageMode.GOOGLE_DRIVE,
    ) { viewModel.setStorageMode(StorageMode.GOOGLE_DRIVE) }
    if (state.storageMode == StorageMode.GOOGLE_DRIVE) {
        OutlinedTextField(
            value = state.folderPath,
            onValueChange = viewModel::setFolderPath,
            label = { Text("Thư mục lưu trên Drive") },
            supportingText = { Text("Dùng \"/\" để tạo thư mục con. Thư mục sẽ được tạo nếu chưa có.") },
            enabled = !state.driveConnected,
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        if (state.driveConnected) {
            Text("✓ Đã kết nối ${state.driveEmail.orEmpty()}", color = MaterialTheme.colorScheme.primary)
        } else {
            Button(onClick = authorize, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) { Text("Kết nối Google Drive") }
        }
    }
}

@Composable
private fun StepTitle(title: String, subtitle: String) {
    Column {
        Text(title, style = MaterialTheme.typography.headlineSmall)
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun ChoiceCard(title: String, subtitle: String, selected: Boolean, onClick: () -> Unit) {
    val colors = if (selected) {
        CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    } else {
        CardDefaults.cardColors()
    }
    Card(
        colors = colors,
        modifier = Modifier.fillMaxWidth().selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = selected, onClick = null)
            Column(Modifier.padding(start = 8.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
