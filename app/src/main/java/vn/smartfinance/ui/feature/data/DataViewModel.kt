package vn.smartfinance.ui.feature.data

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.domain.model.AppFeature
import vn.smartfinance.domain.model.DriveSyncSettings
import vn.smartfinance.domain.model.ImportReport
import vn.smartfinance.domain.repository.CloudSyncRepository
import vn.smartfinance.domain.repository.DatabaseBackupRepository
import vn.smartfinance.domain.repository.ExcelRepository
import vn.smartfinance.domain.repository.FeatureConfigRepository
import vn.smartfinance.domain.repository.ProfileRepository
import vn.smartfinance.ui.components.summary
import vn.smartfinance.ui.components.toMessage
import javax.inject.Inject

data class DataUiState(
    val profileId: Long? = null,
    val drive: DriveSyncSettings = DriveSyncSettings(),
    val folderInput: String = DriveSyncSettings.DEFAULT_DRIVE_FOLDER,
    /** Mô tả thao tác đang chạy; null = rảnh. */
    val busy: String? = null,
    val message: String? = null,
    val restartRequired: Boolean = false,
)

/**
 * Màn Khác → Dữ Liệu. Các thao tác ở đây chỉ chuyển tiếp 1 lời gọi repository (không có nghiệp vụ),
 * nên ViewModel gọi thẳng interface domain thay vì tạo UseCase rỗng (xem quyết định D9).
 */
@HiltViewModel
class DataViewModel @Inject constructor(
    private val profiles: ProfileRepository,
    private val excel: ExcelRepository,
    private val cloud: CloudSyncRepository,
    private val backup: DatabaseBackupRepository,
    private val features: FeatureConfigRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(DataUiState())
    val state: StateFlow<DataUiState> = _state.asStateFlow()

    private val errors = CoroutineExceptionHandler { _, _ ->
        _state.update { it.copy(busy = null, message = "Đã xảy ra lỗi không mong muốn") }
    }

    init {
        viewModelScope.launch(errors) {
            _state.update { it.copy(folderInput = cloud.observeSettings().first().folderPath) }
            combine(profiles.observeActiveProfileId(), cloud.observeSettings(), ::Pair).collect { (id, drive) ->
                _state.update { it.copy(profileId = id, drive = drive) }
            }
        }
    }

    fun dismissMessage() = _state.update { it.copy(message = null) }
    fun setFolderInput(path: String) = _state.update { it.copy(folderInput = path) }

    fun importExcel(uri: String) = withProfile("Đang nhập Excel…") { id -> excel.importXlsx(id, uri).reportMessage() }

    fun exportExcel(uri: String) = withProfile("Đang xuất Excel…") { id ->
        excel.exportXlsx(id, uri).message { "Đã xuất $it giao dịch ra Excel." }
    }

    fun saveFolder() = run("Đang lưu thư mục…") {
        cloud.setFolderPath(_state.value.folderInput).message { "Đã lưu thư mục. Lần đồng bộ sau sẽ dùng thư mục này." }
    }

    fun onDriveAuthorized(email: String?) = run("Đang kết nối Google Drive…") {
        val saved = cloud.setFolderPath(_state.value.folderInput)
        val result = if (saved is AppResult.Failure) saved else cloud.connect(email)
        _state.value.profileId?.let { if (result is AppResult.Success) features.setEnabled(it, AppFeature.DRIVE_SYNC, true) }
        result.message { "Đã kết nối Google Drive." }
    }

    fun onDriveAuthFailed(message: String) = _state.update { it.copy(message = message) }

    fun disconnect() = run("Đang ngắt kết nối…") {
        val result = cloud.disconnect()
        _state.value.profileId?.let { if (result is AppResult.Success) features.setEnabled(it, AppFeature.DRIVE_SYNC, false) }
        result.message { "Đã chuyển về chế độ chỉ lưu trên máy." }
    }

    fun syncNow() = withProfile("Đang đồng bộ lên Google Drive…") { id ->
        cloud.syncNow(id).message { "Đã tải lên ${it.exportedRows} giao dịch; giữ 1 bản backup gần nhất (xoá ${it.deletedOldBackups} tệp cũ)." }
    }

    fun importFromDrive() = withProfile("Đang tải tệp từ Google Drive…") { id -> cloud.importFromDrive(id).reportMessage() }

    fun backupDatabase(uri: String, password: CharArray) = run("Đang sao lưu…") {
        backup.backup(uri, password).also { password.fill(' ') }.message { "Đã tạo bản sao lưu mã hoá." }
    }

    fun restoreDatabase(uri: String, password: CharArray) = run("Đang khôi phục…") {
        val result = backup.restore(uri, password).also { password.fill(' ') }
        if (result is AppResult.Success) _state.update { it.copy(restartRequired = true) }
        (result as? AppResult.Failure)?.error?.toMessage()
    }

    private fun withProfile(label: String, block: suspend (Long) -> String?) = run(label) {
        val id = _state.value.profileId ?: return@run "Chưa chọn hồ sơ"
        block(id)
    }

    /** Chạy một thao tác tại một thời điểm; kết quả là thông điệp hiển thị cho người dùng. */
    private fun run(label: String, block: suspend () -> String?) {
        if (_state.value.busy != null) return
        _state.update { it.copy(busy = label) }
        viewModelScope.launch(errors) {
            val message = block()
            _state.update { it.copy(busy = null, message = message) }
        }
    }

    private fun AppResult<ImportReport>.reportMessage(): String = message { it.summary() }

    private inline fun <T> AppResult<T>.message(success: (T) -> String): String = when (this) {
        is AppResult.Success -> success(data)
        is AppResult.Failure -> error.toMessage()
    }
}
