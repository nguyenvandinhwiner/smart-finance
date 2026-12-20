package vn.smartfinance.ui.feature.lock

import android.content.Context
import android.os.Build
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

/** Tình trạng vân tay của máy, để màn Bảo mật giải thích vì sao chưa bật được. */
enum class BiometricStatus { READY, NOT_ENROLLED, UNAVAILABLE }

/**
 * Chỉ dùng từ Android 9: dưới đó thư viện vẽ hộp thoại vân tay bằng AppCompat, cần theme AppCompat mà app không dùng
 * (cửa sổ dùng theme Material của hệ thống, giao diện do Compose vẽ).
 */
fun biometricStatus(context: Context): BiometricStatus {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return BiometricStatus.UNAVAILABLE
    return when (BiometricManager.from(context).canAuthenticate(BIOMETRIC_STRONG)) {
        BiometricManager.BIOMETRIC_SUCCESS -> BiometricStatus.READY
        BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> BiometricStatus.NOT_ENROLLED
        else -> BiometricStatus.UNAVAILABLE
    }
}

/**
 * Hiện hộp thoại vân tay của hệ thống (chỉ sinh trắc học loại mạnh — D48). Huỷ hoặc bấm "Dùng mã PIN" không báo lỗi;
 * lỗi khác (bị khoá tạm vì quét sai nhiều lần…) trả câu tiếng Việt qua [onError]. Không ném exception ra ngoài.
 */
fun FragmentActivity.showBiometricPrompt(title: String, onSuccess: () -> Unit, onError: (String) -> Unit) {
    val callback = object : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()

        override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
            biometricErrorMessage(errorCode)?.let(onError)
        }
    }
    val info = BiometricPrompt.PromptInfo.Builder()
        .setTitle(title)
        .setNegativeButtonText("Dùng mã PIN")
        .setAllowedAuthenticators(BIOMETRIC_STRONG)
        .setConfirmationRequired(false)
        .build()
    runCatching { BiometricPrompt(this, ContextCompat.getMainExecutor(this), callback).authenticate(info) }
        .onFailure { onError("Không mở được vân tay. Hãy dùng mã PIN") }
}

/** null = người dùng tự huỷ, không cần báo. */
internal fun biometricErrorMessage(errorCode: Int): String? = when (errorCode) {
    BiometricPrompt.ERROR_NEGATIVE_BUTTON, BiometricPrompt.ERROR_USER_CANCELED, BiometricPrompt.ERROR_CANCELED -> null
    BiometricPrompt.ERROR_LOCKOUT -> "Quét sai nhiều lần, vân tay tạm khoá. Hãy dùng mã PIN"
    BiometricPrompt.ERROR_LOCKOUT_PERMANENT -> "Vân tay đã bị khoá. Mở khoá màn hình điện thoại rồi thử lại, hoặc dùng mã PIN"
    BiometricPrompt.ERROR_NO_BIOMETRICS -> "Máy chưa đăng ký vân tay nào"
    else -> "Không nhận được vân tay. Hãy dùng mã PIN"
}
