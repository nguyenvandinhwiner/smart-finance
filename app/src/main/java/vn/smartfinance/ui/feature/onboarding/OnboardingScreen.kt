package vn.smartfinance.ui.feature.onboarding

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import vn.smartfinance.ui.components.BackupPasswordDialog
import vn.smartfinance.ui.components.MessageDialog
import vn.smartfinance.ui.components.RestartDialog
import vn.smartfinance.ui.components.ZIP_MIME
import vn.smartfinance.ui.components.restartApp
import vn.smartfinance.ui.feature.more.AppAccountRow
import vn.smartfinance.ui.components.summary

@Composable
fun OnboardingScreen(onFinished: () -> Unit, viewModel: OnboardingViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var restoreUri by remember { mutableStateOf<String?>(null) }
    val pickBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        restoreUri = uri?.toString()
    }

    LaunchedEffect(state.finished) { if (state.finished) onFinished() }

    Scaffold(bottomBar = { NavigationBar(state, viewModel::back, viewModel::next, viewModel::finish) }) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Cho đăng xuất ngay cả khi chưa thiết lập xong (D99).
            Box(Modifier.padding(top = 8.dp)) { AppAccountRow() }
            Text("Bước ${state.step + 1}/3", style = MaterialTheme.typography.labelLarge)
            LinearProgressIndicator(progress = { (state.step + 1) / 3f }, modifier = Modifier.fillMaxWidth())
            when (state.step) {
                0 -> ProfileStep(state, viewModel::setName, viewModel::setPurpose) { pickBackup.launch(arrayOf(ZIP_MIME, "application/octet-stream")) }
                1 -> CategoryStep(state, viewModel::setCategoryChoice, viewModel::setImportFile)
                else -> StorageStep(state, viewModel)
            }
        }
    }

    restoreUri?.let { uri ->
        BackupPasswordDialog(confirm = false, onDismiss = { restoreUri = null }) { password ->
            restoreUri = null
            viewModel.restore(uri, password)
        }
    }
    OnboardingDialogs(state, viewModel, onRestart = { context.restartApp() })
}

@Composable
private fun OnboardingDialogs(state: OnboardingUiState, viewModel: OnboardingViewModel, onRestart: () -> Unit) {
    when {
        state.restartRequired -> RestartDialog(onRestart)
        state.importReport != null ->
            MessageDialog("Nhập Excel hoàn tất", state.importReport.summary(), "Vào ứng dụng", viewModel::acknowledgeReport)
        state.message != null && state.profileCreated ->
            MessageDialog("Lưu ý", state.message, "Vào ứng dụng", viewModel::acknowledgeReport)
        state.message != null -> MessageDialog("Thông báo", state.message, onDismiss = viewModel::dismissMessage)
    }
}

@Composable
private fun NavigationBar(state: OnboardingUiState, onBack: () -> Unit, onNext: () -> Unit, onFinish: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(20.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (state.step > 0) {
            OutlinedButton(onClick = onBack, enabled = !state.busy, modifier = Modifier.weight(1f)) { Text("Quay lại") }
        }
        val last = state.step == 2
        Button(
            onClick = if (last) onFinish else onNext,
            enabled = state.canContinue && !state.busy && !state.profileCreated,
            modifier = Modifier.weight(1f),
        ) {
            if (state.busy) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            else Text(if (last) "Hoàn tất" else "Tiếp tục")
        }
    }
}
