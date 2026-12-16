package vn.smartfinance.ui.components

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import vn.smartfinance.core.google.DriveConfig

/**
 * Xin quyền Google Drive (`drive.file`) bằng AuthorizationClient: lần đầu hiện màn chọn tài khoản +
 * đồng ý của Google; các lần sau cấp token im lặng. Người dùng đăng nhập tài khoản Google CỦA CHÍNH HỌ.
 * Trả về hàm để gọi khi bấm nút. [onGranted] nhận email (có thể null nếu Google không trả về).
 */
@Composable
fun rememberDriveAuthorization(onGranted: (String?) -> Unit, onError: (String) -> Unit): () -> Unit {
    val context = LocalContext.current
    val granted = rememberUpdatedState(onGranted)
    val failed = rememberUpdatedState(onError)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        if (result.resultCode != Activity.RESULT_OK) {
            failed.value("Bạn chưa cấp quyền Google Drive")
            return@rememberLauncherForActivityResult
        }
        runCatching { Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(result.data) }
            .onSuccess { granted.value(it.email()) }
            .onFailure { failed.value("Không lấy được quyền Google Drive") }
    }
    return {
        val request = AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(DriveConfig.SCOPE_DRIVE_FILE)))
            .build()
        Identity.getAuthorizationClient(context).authorize(request)
            .addOnSuccessListener { auth ->
                val pending = auth.pendingIntent
                if (auth.hasResolution() && pending != null) {
                    launcher.launch(IntentSenderRequest.Builder(pending.intentSender).build())
                } else {
                    granted.value(auth.email())
                }
            }
            .addOnFailureListener {
                failed.value("Thiết bị chưa sẵn sàng Google Play services hoặc ứng dụng chưa đăng ký OAuth với Google")
            }
    }
}

private fun AuthorizationResult.email(): String? = runCatching { toGoogleSignInAccount()?.email }.getOrNull()
