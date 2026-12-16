package vn.smartfinance.data.io

import android.content.Context
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xml.sax.SAXException
import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.data.excel.RecordRowMapper
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Bọc thao tác tệp/Excel/mạng trên Dispatchers.IO và chuyển mọi exception thành [AppResult.Failure].
 * Không đưa nội dung lỗi ra log (có thể chứa dữ liệu tài chính).
 */
internal suspend fun <T> ioCall(block: suspend () -> T): AppResult<T> = withContext(Dispatchers.IO) {
    try {
        AppResult.Success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: RecordRowMapper.MissingColumnsException) {
        AppResult.Failure(AppError.Validation(e.message.orEmpty()))
    } catch (e: SAXException) {
        AppResult.Failure(AppError.Validation("Tệp Excel bị hỏng hoặc sai định dạng"))
    } catch (e: AuthRequiredException) {
        AppResult.Failure(AppError.AuthRequired)
    } catch (e: HttpStatusException) {
        AppResult.Failure(if (e.code == 401) AppError.AuthRequired else AppError.Network(e.code, e))
    } catch (e: java.net.UnknownHostException) {
        AppResult.Failure(AppError.Network(cause = e))
    } catch (e: java.net.SocketTimeoutException) {
        AppResult.Failure(AppError.Network(cause = e))
    } catch (e: java.net.ConnectException) {
        AppResult.Failure(AppError.Network(cause = e))
    } catch (e: IOException) {
        AppResult.Failure(AppError.Storage(e))
    } catch (e: Exception) {
        AppResult.Failure(AppError.Unknown(e))
    }
}

/** Máy chủ trả mã HTTP lỗi (không kèm nội dung phản hồi để tránh lộ dữ liệu). */
class HttpStatusException(val code: Int) : IOException("HTTP $code")

/** Cần người dùng cấp lại quyền (Google Drive). */
class AuthRequiredException : IOException("Cần cấp quyền truy cập")

/** Mở luồng cho URI do người dùng chọn qua Storage Access Framework. */
@Singleton
class DocumentStreams @Inject constructor(@ApplicationContext private val context: Context) {

    fun openInput(uri: String): InputStream =
        context.contentResolver.openInputStream(Uri.parse(uri)) ?: throw IOException("Không mở được tệp")

    /** Chế độ "wt": ghi đè toàn bộ (cắt bớt tệp cũ). */
    fun openOutput(uri: String): OutputStream =
        context.contentResolver.openOutputStream(Uri.parse(uri), "wt") ?: throw IOException("Không ghi được tệp")
}
