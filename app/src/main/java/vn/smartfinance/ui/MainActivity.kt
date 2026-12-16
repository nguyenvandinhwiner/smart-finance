package vn.smartfinance.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import dagger.hilt.android.AndroidEntryPoint
import vn.smartfinance.service.CaptureNotifications
import vn.smartfinance.ui.navigation.AppRoot
import vn.smartfinance.ui.theme.SmartFinanceTheme

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    /** true khi mở từ thông báo nhắc ghi chú; điều hướng xong thì đặt lại false. */
    private val openReview = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) consumeOpenRequest(intent)
        setContent {
            SmartFinanceTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    AppRoot(openReview = openReview.value, onReviewOpened = { openReview.value = false })
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        consumeOpenRequest(intent)
    }

    private fun consumeOpenRequest(intent: Intent?) {
        if (intent?.getStringExtra(CaptureNotifications.EXTRA_OPEN) == CaptureNotifications.OPEN_REVIEW) {
            openReview.value = true
            intent.removeExtra(CaptureNotifications.EXTRA_OPEN)
        }
    }
}
