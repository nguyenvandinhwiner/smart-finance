package vn.smartfinance.ui.feature.update

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import vn.smartfinance.domain.update.ReleaseInfo
import vn.smartfinance.domain.update.UpdateCheck
import vn.smartfinance.ui.components.BackTopBar
import vn.smartfinance.ui.components.SectionCard

/** Kiểm tra phiên bản mới trên GitHub Releases và mở link tải APK (D41). */
@Composable
fun UpdateScreen(onBack: () -> Unit, viewModel: UpdateViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(state.message) {
        state.message?.let { Toast.makeText(context, it, Toast.LENGTH_LONG).show(); viewModel.consumeMessage() }
    }
    val open: (String) -> Unit = { url ->
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, "Không có trình duyệt để mở link", Toast.LENGTH_SHORT).show()
        }
    }
    Scaffold(topBar = { BackTopBar("Cập nhật ứng dụng", "Cài Đặt", onBack) }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SectionCard("Phiên bản đang dùng: ${state.currentVersion}") {
                OutlinedTextField(
                    value = state.repo,
                    onValueChange = viewModel::setRepo,
                    label = { Text("Kho GitHub (chủ/tên-kho)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(onClick = viewModel::checkNow, enabled = !state.checking) { Text("Kiểm tra phiên bản mới") }
                if (state.checking) CircularProgressIndicator()
            }
            when (val r = state.result) {
                is UpdateCheck.Available -> ReleaseCard(r.release, open)
                is UpdateCheck.UpToDate -> SectionCard("Bạn đang dùng bản mới nhất") { Text("Bản mới nhất trên GitHub: ${r.latestTag}") }
                UpdateCheck.NotConfigured -> SectionCard("Chưa cấu hình kho") { Text("Nhập tên kho GitHub chứa các bản phát hành APK.") }
                null -> Unit
            }
        }
    }
}

@Composable
private fun ReleaseCard(release: ReleaseInfo, open: (String) -> Unit) {
    SectionCard("Có bản mới: ${release.title}") {
        if (release.notes.isNotBlank()) Text(release.notes, style = MaterialTheme.typography.bodyMedium)
        val apk = release.apkUrl
        if (apk != null) {
            Button(onClick = { open(apk) }) { Text("Tải APK" + (release.apkSizeBytes?.let { " (${it / MEGABYTE} MB)" } ?: "")) }
            Text(
                "Tải xong, mở tệp để cài đè lên bản cũ (dữ liệu được giữ nguyên). Lần đầu Android sẽ hỏi quyền " +
                    "\"Cài ứng dụng không rõ nguồn\" cho trình duyệt.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Text("Bản phát hành này chưa đính kèm tệp .apk.")
        }
        if (release.pageUrl.startsWith("https://github.com/")) {
            OutlinedButton(onClick = { open(release.pageUrl) }) { Text("Xem trên GitHub") }
        }
    }
}

private const val MEGABYTE = 1_048_576L
