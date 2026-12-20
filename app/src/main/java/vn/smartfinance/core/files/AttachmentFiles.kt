package vn.smartfinance.core.files

import android.content.Context
import vn.smartfinance.core.session.SessionStorage
import java.io.File

/**
 * Nơi lưu ảnh đính kèm: bộ nhớ riêng của app (không sao lưu tự động, xem data_extraction_rules.xml),
 * mỗi tài khoản đăng nhập một thư mục (D99).
 */
object AttachmentFiles {
    fun dir(context: Context): File = File(context.filesDir, SessionStorage.current(context).storage.attachments)

    /** Chỉ nhận tên tệp do app tạo (không có "/" hay ".."), tránh đọc/xoá ngoài thư mục ảnh. */
    fun file(context: Context, fileName: String): File? =
        fileName.takeIf { SAFE_NAME.matches(it) }?.let { File(dir(context), it) }

    private val SAFE_NAME = Regex("""[A-Za-z0-9_-]{1,64}\.jpg""")
}
