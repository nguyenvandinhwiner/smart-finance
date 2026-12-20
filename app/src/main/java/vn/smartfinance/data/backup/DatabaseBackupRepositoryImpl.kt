package vn.smartfinance.data.backup

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import dagger.hilt.android.qualifiers.ApplicationContext
import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.core.session.ActiveSession
import vn.smartfinance.data.io.DocumentStreams
import vn.smartfinance.data.io.ioCall
import vn.smartfinance.data.local.AppDatabase
import vn.smartfinance.domain.repository.DatabaseBackupRepository
import vn.smartfinance.domain.repository.DatabaseBackupRepository.Companion.MIN_PASSWORD_LENGTH
import java.io.File
import java.io.IOException
import javax.inject.Inject

/**
 * Sao lưu: checkpoint WAL rồi chép nguyên tệp SQLite vào [BackupArchive] (mã hoá bằng mật khẩu).
 * Khôi phục: giải mã ra tệp tạm, kiểm tra header + `user_version`, đóng Room rồi thay tệp DB.
 * Sau khi khôi phục, ứng dụng phải khởi động lại (instance Room cũ đã đóng).
 */
class DatabaseBackupRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: AppDatabase,
    private val streams: DocumentStreams,
    private val session: ActiveSession,
) : DatabaseBackupRepository {

    /** CSDL của tài khoản đang đăng nhập (D99). */
    private fun databaseFile(): File = context.getDatabasePath(session.storage.database ?: throw IOException("Chưa đăng nhập"))

    override suspend fun backup(targetUri: String, password: CharArray): AppResult<Unit> {
        validatePassword(password)?.let { return it }
        return ioCall {
            db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").use { it.moveToFirst() }
            val bytes = databaseFile().readBytes()
            streams.openOutput(targetUri).use {
                BackupArchive.write(it, bytes, password, AppDatabase.VERSION, System.currentTimeMillis())
            }
        }.mapWrongPassword()
    }

    override suspend fun restore(sourceUri: String, password: CharArray): AppResult<Unit> = ioCall {
        val (manifest, bytes) = streams.openInput(sourceUri).use { BackupArchive.read(it, password) }
        if (manifest.schemaVersion > AppDatabase.VERSION) throw IOException(NEWER_VERSION)
        val temp = File(context.cacheDir, "restore.db").apply { writeBytes(bytes) }
        try {
            verifySqlite(temp)
            replaceDatabase(temp)
        } finally {
            temp.delete()
        }
    }.mapWrongPassword()

    private fun verifySqlite(file: File) {
        val header = file.inputStream().use { input -> ByteArray(16).also { input.read(it) } }
        if (String(header, Charsets.US_ASCII) != "SQLite format 3\u0000") throw IOException("Dữ liệu sao lưu không hợp lệ")
        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).use { sqlite ->
            if (sqlite.version > AppDatabase.VERSION) throw IOException(NEWER_VERSION)
            sqlite.rawQuery("SELECT COUNT(*) FROM profiles", null).use { it.moveToFirst() }
        }
    }

    private fun replaceDatabase(source: File) {
        val target = databaseFile()
        // Chép sẵn cạnh tệp đích trước khi đóng DB để bước thay thế chỉ còn đổi tên (gần như nguyên tử).
        val staged = source.copyTo(File(target.path + ".restoring"), overwrite = true)
        db.close()
        listOf("-wal", "-shm", "-journal").forEach { File(target.path + it).delete() }
        if (!staged.renameTo(target)) {
            staged.copyTo(target, overwrite = true)
            staged.delete()
        }
    }

    private fun validatePassword(password: CharArray): AppResult<Unit>? =
        if (password.size < MIN_PASSWORD_LENGTH) {
            AppResult.Failure(AppError.Validation("Mật khẩu tối thiểu $MIN_PASSWORD_LENGTH ký tự"))
        } else {
            null
        }

    private fun <T> AppResult<T>.mapWrongPassword(): AppResult<T> {
        val error = (this as? AppResult.Failure)?.error
        if (error is AppError.Storage && error.cause is WrongPasswordException) {
            return AppResult.Failure(AppError.Validation(error.cause.message.orEmpty()))
        }
        if (error is AppError.Storage && error.cause.message == NEWER_VERSION) {
            return AppResult.Failure(AppError.Validation(NEWER_VERSION))
        }
        return this
    }

    companion object {
        private const val NEWER_VERSION = "Bản sao lưu từ phiên bản ứng dụng mới hơn — hãy cập nhật ứng dụng"
    }
}
