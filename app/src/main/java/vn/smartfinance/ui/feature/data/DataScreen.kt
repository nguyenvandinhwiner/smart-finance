package vn.smartfinance.ui.feature.data

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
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
import vn.smartfinance.ui.components.XLSX_MIME
import vn.smartfinance.ui.components.ZIP_MIME
import vn.smartfinance.ui.components.restartApp
import java.time.LocalDate

/** Thao tác chờ mật khẩu: tạo hoặc khôi phục bản sao lưu ở [uri]. */
private data class PendingBackup(val uri: String, val restore: Boolean)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DataScreen(onBack: () -> Unit, viewModel: DataViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var pending by remember { mutableStateOf<PendingBackup?>(null) }

    val importExcel = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { viewModel.importExcel(it.toString()) }
    }
    val exportExcel = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(XLSX_MIME)) { uri ->
        uri?.let { viewModel.exportExcel(it.toString()) }
    }
    val createBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ZIP_MIME)) { uri ->
        uri?.let { pending = PendingBackup(it.toString(), restore = false) }
    }
    val openBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { pending = PendingBackup(it.toString(), restore = true) }
    }
    val actions = DataActions(
        importExcel = { importExcel.launch(arrayOf(XLSX_MIME)) },
        exportExcel = { exportExcel.launch("finance_assist_records.xlsx") },
        createBackup = { createBackup.launch("smartfinance_backup_${LocalDate.now()}.zip") },
        restoreBackup = { openBackup.launch(arrayOf(ZIP_MIME, "application/octet-stream")) },
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Dữ Liệu") },
                navigationIcon = { TextButton(onClick = onBack) { Text("‹ Khác") } },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            state.busy?.let { label ->
                Text(label, style = MaterialTheme.typography.bodyMedium)
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            ExcelSection(state, actions)
            DriveSection(state, viewModel)
            BackupSection(state, actions)
        }
    }

    pending?.let { p ->
        BackupPasswordDialog(confirm = !p.restore, onDismiss = { pending = null }) { password ->
            pending = null
            if (p.restore) viewModel.restoreDatabase(p.uri, password) else viewModel.backupDatabase(p.uri, password)
        }
    }
    when {
        state.restartRequired -> RestartDialog { context.restartApp() }
        state.message != null -> MessageDialog("Dữ Liệu", state.message.orEmpty(), onDismiss = viewModel::dismissMessage)
    }
}

internal class DataActions(
    val importExcel: () -> Unit,
    val exportExcel: () -> Unit,
    val createBackup: () -> Unit,
    val restoreBackup: () -> Unit,
)

@Composable
internal fun SectionCard(title: String, subtitle: String, content: @Composable ColumnScope.() -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            content()
        }
    }
}
