package vn.smartfinance.ui.components

import android.accounts.AccountManager
import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import android.content.Context
import vn.smartfinance.core.google.AppSigning
import vn.smartfinance.core.google.DriveConfig

/**
 * Đăng nhập Google để dùng Drive (`drive.file`): luôn mở trình chọn tài khoản của Android trước (chọn tài khoản khác
 * hoặc thêm tài khoản mới), rồi xin quyền Drive cho ĐÚNG tài khoản đó bằng AuthorizationClient. Người dùng đăng nhập
 * tài khoản Google CỦA CHÍNH HỌ. Trả về hàm để gọi khi bấm nút; [onGranted] nhận email đã chọn.
 */
@Composable
fun rememberDriveAuthorization(onGranted: (String) -> Unit, onError: (String) -> Unit): () -> Unit {
    val context = LocalContext.current
    val granted = rememberUpdatedState(onGranted)
    val failed = rememberUpdatedState(onError)
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }

    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        val email = chosen
        when {
            result.resultCode != Activity.RESULT_OK || email == null -> failed.value(DRIVE_CONSENT_CANCELLED)
            else -> runCatching { Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(result.data) }
                .onSuccess { granted.value(email) }
                .onFailure { failed.value(driveAuthErrorMessage(it, context)) }
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val email = result.data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME)
        if (result.resultCode != Activity.RESULT_OK || email == null) return@rememberLauncherForActivityResult
        chosen = email
        Identity.getAuthorizationClient(context).authorize(DriveConfig.authorizationRequest(email))
            .addOnSuccessListener { auth ->
                val pending = auth.pendingIntent
                if (auth.hasResolution() && pending != null) {
                    consent.launch(IntentSenderRequest.Builder(pending.intentSender).build())
                } else {
                    granted.value(email)
                }
            }
            .addOnFailureListener { failed.value(driveAuthErrorMessage(it, context)) }
    }
    return {
        runCatching {
            picker.launch(
                AccountManager.newChooseAccountIntent(null, null, arrayOf(DriveConfig.GOOGLE_ACCOUNT_TYPE), null, null, null, null),
            )
        }.onFailure { failed.value("Máy này không mở được trình chọn tài khoản Google") }
    }
}

private const val DRIVE_CONSENT_CANCELLED = "Chưa cấp được quyền Google Drive. Nếu bạn không bấm Huỷ mà Google báo " +
    "\"Quyền truy cập bị chặn\": trên Google Cloud → Màn hình xin phép OAuth, thêm email này vào \"Người dùng thử nghiệm\" " +
    "(hoặc Phát hành ứng dụng) rồi thử lại."

/** Đổi lỗi của Google thành lời nhắn dễ hiểu; kèm mã lỗi để chẩn đoán (không chứa dữ liệu cá nhân). */
internal fun driveAuthErrorMessage(error: Throwable, context: Context): String = when (val code = (error as? ApiException)?.statusCode) {
    CommonStatusCodes.DEVELOPER_ERROR ->
        "Ứng dụng chưa được đăng ký OAuth với Google (mã lỗi 10). Trên Google Cloud Console → Thông tin xác thực → " +
            "tạo \"ID ứng dụng khách OAuth\" loại Android với:\n• Tên gói: ${context.packageName}\n" +
            "• SHA-1: ${AppSigning.sha1(context) ?: "không đọc được"}\nvà bật Google Drive API cho dự án đó."
    CommonStatusCodes.NETWORK_ERROR -> "Không có kết nối mạng tới Google. Mã lỗi 7"
    CommonStatusCodes.SIGN_IN_REQUIRED -> "Chưa có tài khoản Google trên máy. Mã lỗi 4"
    null -> "Thiết bị chưa sẵn sàng Google Play services"
    else -> "Không đăng nhập được Google (mã lỗi $code)"
}
