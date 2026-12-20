package vn.smartfinance.data.attachment

import android.content.Context
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.core.files.AttachmentFiles
import vn.smartfinance.core.logging.AppLogger
import vn.smartfinance.data.local.dao.AttachmentDao
import vn.smartfinance.data.local.dbCall
import vn.smartfinance.data.local.entity.AttachmentEntity
import vn.smartfinance.data.local.toUnitResult
import vn.smartfinance.domain.model.Attachment
import vn.smartfinance.domain.repository.AttachmentRepository
import java.util.UUID
import javax.inject.Inject

class AttachmentRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dao: AttachmentDao,
) : AttachmentRepository {

    override fun observe(profileId: Long, transactionId: Long): Flow<List<Attachment>> =
        dao.observeFor(profileId, transactionId).map { list -> list.map { Attachment(it.id, it.transactionId, it.fileName) } }

    override fun observeTransactionIds(profileId: Long): Flow<Set<Long>> = dao.observeTransactionIds(profileId).map { it.toSet() }

    override suspend fun importImage(sourceUri: String): AppResult<String> = withContext(Dispatchers.IO) {
        val name = "${UUID.randomUUID().toString().replace("-", "")}.jpg"
        val target = AttachmentFiles.file(context, name) ?: return@withContext AppResult.Failure(AppError.Validation("Tên tệp không hợp lệ"))
        try {
            AttachmentImageCopier.copy(context, Uri.parse(sourceUri), target)
            AppResult.Success(name)
        } catch (e: CancellationException) {
            target.delete()
            throw e
        } catch (e: Exception) {
            target.delete()
            AppLogger.w(TAG, "import_failed")
            AppResult.Failure(AppError.Validation("Không đọc được ảnh này"))
        } catch (e: OutOfMemoryError) {
            target.delete()
            AppResult.Failure(AppError.Validation("Ảnh quá lớn"))
        }
    }

    override suspend fun attach(profileId: Long, transactionId: Long, fileNames: List<String>): AppResult<Unit> {
        if (fileNames.isEmpty()) return AppResult.Success(Unit)
        val now = System.currentTimeMillis()
        val rows = fileNames.mapIndexed { i, name -> AttachmentEntity(profileId = profileId, transactionId = transactionId, fileName = name, createdAt = now + i) }
        return when (val r = dbCall { dao.insertAll(rows) }) {
            is AppResult.Success -> AppResult.Success(Unit)
            is AppResult.Failure -> r
        }
    }

    override suspend fun delete(profileId: Long, attachment: Attachment): AppResult<Unit> {
        val result = dbCall { dao.delete(profileId, attachment.id) }.toUnitResult()
        if (result is AppResult.Success) discard(listOf(attachment.fileName))
        return result
    }

    override suspend fun discard(fileNames: List<String>) = withContext(Dispatchers.IO) {
        fileNames.forEach { name -> runCatching { AttachmentFiles.file(context, name)?.delete() } }
    }

    override suspend fun cleanupOrphans(): AppResult<Int> = withContext(Dispatchers.IO) {
        when (val used = dbCall { dao.allFileNames().toSet() }) {
            is AppResult.Failure -> used
            is AppResult.Success -> {
                val cutoff = System.currentTimeMillis() - STAGING_GRACE_MS
                val orphans = AttachmentFiles.dir(context).listFiles().orEmpty()
                    .filter { it.isFile && it.name !in used.data && it.lastModified() < cutoff }
                AppResult.Success(orphans.count { runCatching { it.delete() }.getOrDefault(false) })
            }
        }
    }

    private companion object {
        const val TAG = "Attachments"
        /** Ảnh vừa chọn nhưng chưa lưu giao dịch: giữ 1 ngày để không xoá nhầm khi màn nhập còn mở. */
        const val STAGING_GRACE_MS = 24L * 60 * 60 * 1000
    }
}
