package vn.smartfinance.core.google

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import java.security.MessageDigest

/**
 * SHA-1 chứng chỉ ký của bản APK đang chạy — đúng giá trị cần khai ở OAuth client Android trên Google Cloud.
 * Chứng chỉ ký là thông tin công khai (ai có APK cũng đọc được), không phải bí mật.
 */
object AppSigning {
    fun sha1(context: Context): String? = runCatching {
        val pm = context.packageManager
        val name = context.packageName
        val cert = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val info = pm.getPackageInfo(name, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo ?: return null
            (if (info.hasMultipleSigners()) info.apkContentsSigners else info.signingCertificateHistory).firstOrNull()
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(name, PackageManager.GET_SIGNATURES).signatures?.firstOrNull()
        } ?: return null
        MessageDigest.getInstance("SHA-1").digest(cert.toByteArray()).joinToString(":") { "%02X".format(it) }
    }.getOrNull()
}
