package vn.smartfinance.ui

import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import android.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import vn.smartfinance.domain.repository.AppearanceRepository
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import vn.smartfinance.core.session.ActiveSession
import vn.smartfinance.domain.security.AppLockRepository
import vn.smartfinance.ui.feature.auth.AuthScreen
import vn.smartfinance.service.CaptureNotifications
import vn.smartfinance.ui.feature.lock.LockScreen
import vn.smartfinance.ui.navigation.AppRoot
import vn.smartfinance.ui.theme.SmartFinanceTheme
import javax.inject.Inject

/** FragmentActivity (vẫn là ComponentActivity) vì BiometricPrompt cần FragmentManager. */
@AndroidEntryPoint
class MainActivity : FragmentActivity() {
    @Inject lateinit var appLock: AppLockRepository
    @Inject lateinit var appearance: AppearanceRepository
    @Inject lateinit var session: ActiveSession

    /** true khi mở từ thông báo nhắc ghi chú; điều hướng xong thì đặt lại false. */
    private val openReview = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) consumeOpenRequest(intent)
        hideRecentsPreviewWhenLocked()
        setContent {
            val darkFlow = remember { appearance.observeDarkTheme() }
            val dark by darkFlow.collectAsStateWithLifecycle(initialValue = true)
            // Chữ/icon thanh trạng thái theo nền: Tối ⇒ chữ sáng, Sáng ⇒ chữ tối.
            LaunchedEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            SmartFinanceTheme(darkTheme = dark) {
                // Chưa đăng nhập ⇒ chỉ có màn Đăng nhập/Đăng ký, không mở được phần nào của app (D99).
                if (session.signedIn) SignedInContent() else Surface(Modifier.fillMaxSize()) { AuthScreen() }
            }
        }
    }

    @Composable
    private fun SignedInContent() {
        val lock by appLock.state.collectAsStateWithLifecycle()
        Surface(modifier = Modifier.fillMaxSize()) {
            // App vẫn được giữ trong cây giao diện (không mất màn đang mở) nhưng bị ẩn khỏi trình đọc màn hình khi khoá.
            Box(if (lock.locked) Modifier.fillMaxSize().clearAndSetSemantics {} else Modifier.fillMaxSize()) {
                AppRoot(openReview = openReview.value, onReviewOpened = { openReview.value = false })
            }
            if (lock.locked) LockScreen()
        }
    }

    override fun onStart() {
        super.onStart()
        appLock.onForeground(System.currentTimeMillis())
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) appLock.onBackground(System.currentTimeMillis())
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        consumeOpenRequest(intent)
    }

    /** Android 13+: che ảnh xem trước trong danh sách app gần đây khi đã bật khoá (vẫn cho chụp màn hình). */
    private fun hideRecentsPreviewWhenLocked() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.CREATED) {
                appLock.state.map { it.enabled }.distinctUntilChanged().collect { setRecentsScreenshotEnabled(!it) }
            }
        }
    }

    private fun consumeOpenRequest(intent: Intent?) {
        if (intent?.getStringExtra(CaptureNotifications.EXTRA_OPEN) == CaptureNotifications.OPEN_REVIEW) {
            openReview.value = true
            intent.removeExtra(CaptureNotifications.EXTRA_OPEN)
        }
    }
}
