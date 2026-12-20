package vn.smartfinance.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import vn.smartfinance.domain.repository.DatabaseBackupRepository.Companion.MIN_PASSWORD_LENGTH
import kotlin.system.exitProcess

const val XLSX_MIME = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
const val ZIP_MIME = "application/zip"

/** Tên hiển thị của tệp người dùng chọn (không đọc nội dung). */
fun Context.displayName(uri: Uri): String? = runCatching {
    contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) cursor.getString(0) else null
    }
}.getOrNull()

/** Khởi động lại tiến trình sau khi khôi phục CSDL (instance Room cũ đã bị đóng). */
fun Context.restartApp() {
    val intent = packageManager.getLaunchIntentForPackage(packageName) ?: return
    startActivity(Intent.makeRestartActivityTask(intent.component))
    exitProcess(0)
}

/**
 * Hỏi mật khẩu mã hoá bản sao lưu. Khi tạo bản sao lưu phải nhập 2 lần.
 * Mật khẩu trả về dạng CharArray để người gọi xoá sau khi dùng.
 */
@Composable
fun BackupPasswordDialog(confirm: Boolean, onDismiss: () -> Unit, onSubmit: (CharArray) -> Unit) {
    var password by rememberSaveable { mutableStateOf("") }
    var repeat by rememberSaveable { mutableStateOf("") }
    val tooShort = password.length < MIN_PASSWORD_LENGTH
    val mismatch = confirm && password != repeat
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (confirm) "Đặt mật khẩu sao lưu" else "Nhập mật khẩu sao lưu") },
        text = {
            Column {
                Text(
                    if (confirm) "Bản sao lưu được mã hoá. Hãy ghi nhớ mật khẩu — mất mật khẩu sẽ không khôi phục được."
                    else "Nhập mật khẩu đã đặt khi tạo bản sao lưu.",
                )
                Spacer(Modifier.height(12.dp))
                PasswordField(password, "Mật khẩu (≥ $MIN_PASSWORD_LENGTH ký tự)") { password = it }
                if (confirm) PasswordField(repeat, "Nhập lại mật khẩu") { repeat = it }
            }
        },
        confirmButton = {
            TextButton(enabled = !tooShort && !mismatch, onClick = { onSubmit(password.toCharArray()) }) { Text("Tiếp tục") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Huỷ") } },
    )
}

@Composable
private fun PasswordField(value: String, label: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
    )
}

@Composable
fun RestartDialog(onRestart: () -> Unit) {
    AlertDialog(
        onDismissRequest = {},
        title = { Text("Khôi phục thành công") },
        text = { Text("Ứng dụng sẽ khởi động lại để dùng dữ liệu vừa khôi phục.") },
        confirmButton = { TextButton(onClick = onRestart) { Text("Khởi động lại") } },
    )
}

@Composable
fun MessageDialog(title: String, message: String, button: String = "Đóng", onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        // Cho phép bôi đen để chép (vd tên gói + SHA-1 trong lỗi đăng nhập Google).
        text = { SelectionContainer { Text(message) } },
        confirmButton = { TextButton(onClick = onDismiss) { Text(button) } },
    )
}
