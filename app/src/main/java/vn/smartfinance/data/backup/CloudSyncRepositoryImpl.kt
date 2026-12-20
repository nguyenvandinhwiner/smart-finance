package vn.smartfinance.data.backup

import android.content.Context
import com.google.android.gms.auth.api.identity.Identity
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.tasks.await
import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.core.google.DriveConfig
import vn.smartfinance.data.excel.ExcelExporter
import vn.smartfinance.data.excel.ExcelImporter
import vn.smartfinance.data.io.AuthRequiredException
import vn.smartfinance.data.io.ioCall
import vn.smartfinance.data.preferences.AppSettingsStore
import vn.smartfinance.domain.model.DriveSyncSettings
import vn.smartfinance.domain.model.ImportReport
import vn.smartfinance.domain.model.StorageMode
import vn.smartfinance.domain.model.SyncReport
import vn.smartfinance.domain.repository.CloudSyncRepository
import java.io.ByteArrayOutputStream
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** Lấy access token Drive im lặng cho tài khoản đã chọn; chưa cấp quyền ⇒ [AuthRequiredException]. */
@Singleton
class DriveAuthorizer @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: AppSettingsStore,
) {
    /** [email] = tài khoản vừa chọn khi kết nối; mặc định dùng tài khoản đã lưu. */
    suspend fun accessToken(email: String? = null): String {
        val request = DriveConfig.authorizationRequest(email ?: settings.driveSettings.first().accountEmail)
        val result = Identity.getAuthorizationClient(context).authorize(request).await()
        if (result.hasResolution()) throw AuthRequiredException()
        return result.accessToken ?: throw AuthRequiredException()
    }
}

class CloudSyncRepositoryImpl @Inject constructor(
    private val settings: AppSettingsStore,
    private val authorizer: DriveAuthorizer,
    private val drive: DriveRestClient,
    private val exporter: ExcelExporter,
    private val importer: ExcelImporter,
) : CloudSyncRepository {

    override fun observeSettings(): Flow<DriveSyncSettings> = settings.driveSettings

    override suspend fun setStorageMode(mode: StorageMode): AppResult<Unit> = ioCall { settings.setStorageMode(mode); Unit }

    override suspend fun setFolderPath(path: String): AppResult<Unit> {
        val segments = splitPath(path)
        if (segments.isEmpty()) return AppResult.Failure(AppError.Validation("Đường dẫn thư mục trống"))
        return ioCall { settings.setFolderPath(segments.joinToString("/")); Unit }
    }

    override suspend fun connect(accountEmail: String?): AppResult<Unit> = ioCall {
        val token = authorizer.accessToken(accountEmail)
        resolveFolder(token)
        settings.setAccount(accountEmail)
        settings.setStorageMode(StorageMode.GOOGLE_DRIVE)
        Unit
    }

    /** Đăng xuất khỏi app: quên tài khoản đã chọn, về chế độ chỉ lưu trên máy (dữ liệu trên máy giữ nguyên). */
    override suspend fun disconnect(): AppResult<Unit> = ioCall { settings.clearDrive(); Unit }

    /** Xuất Excel → tải lên tên tạm → xoay vòng: bản cũ thành `_backup`, xoá backup cũ hơn. */
    override suspend fun syncNow(profileId: Long): AppResult<SyncReport> = ioCall {
        val token = authorizer.accessToken()
        val folderId = resolveFolder(token)
        val buffer = ByteArrayOutputStream()
        val exported = exporter.export(profileId, buffer)
        val uploadedId = drive.upload(token, folderId, DriveRotation.UPLOADING, buffer.toByteArray())
        val ops = DriveRotation.plan(drive.listFiles(token, folderId), uploadedId)
        ops.forEach { op ->
            when (op) {
                is DriveRotation.Op.Rename -> drive.rename(token, op.fileId, op.newName)
                is DriveRotation.Op.Delete -> drive.delete(token, op.fileId)
            }
        }
        settings.setLastSyncAt(System.currentTimeMillis())
        SyncReport(exportedRows = exported, deletedOldBackups = ops.count { it is DriveRotation.Op.Delete })
    }

    override suspend fun importFromDrive(profileId: Long): AppResult<ImportReport> = ioCall {
        val token = authorizer.accessToken()
        val folderId = resolveFolder(token)
        val current = drive.listFiles(token, folderId)
            .filter { it.name == DriveRotation.CURRENT }
            .maxByOrNull { it.modifiedTime.orEmpty() }
            ?: throw IOException("Chưa có tệp ${DriveRotation.CURRENT} trong thư mục Drive")
        importer.import(profileId, drive.download(token, current.id).inputStream())
    }

    /** Tìm hoặc tạo lần lượt từng cấp thư mục (mặc định `Tai chinh va dau tu/tai chinh ca nhan`). */
    private suspend fun resolveFolder(token: String): String {
        val path = settings.driveSettings.first().folderPath
        return splitPath(path).fold(DriveRestClient.ROOT) { parent, name ->
            drive.findFolder(token, name, parent) ?: drive.createFolder(token, name, parent)
        }
    }

    private fun splitPath(path: String) = path.split('/').map { it.trim() }.filter { it.isNotEmpty() }
}
