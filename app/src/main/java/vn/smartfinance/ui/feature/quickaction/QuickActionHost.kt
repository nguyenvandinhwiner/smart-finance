package vn.smartfinance.ui.feature.quickaction

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import vn.smartfinance.data.ocr.ScreenshotReceiptScanner
import vn.smartfinance.ui.components.rememberSpeechInput
import vn.smartfinance.ui.feature.home.AiEntryPreviewDialog
import vn.smartfinance.ui.feature.home.AiQuickEntryViewModel

/**
 * Nút giữa thanh dưới + mọi hộp thoại đi kèm: Thêm → màn nhập; Quét ảnh → chọn hôm nay/7 ngày → OCR;
 * Ghi âm → nhận dạng giọng nói của hệ thống → AI tách khoản → xem trước rồi lưu (D107).
 */
@Composable
fun QuickActionHost(
    onAdd: () -> Unit,
    modifier: Modifier = Modifier,
    scanViewModel: ReceiptScanViewModel = hiltViewModel(),
    voiceViewModel: AiQuickEntryViewModel = hiltViewModel(),
) {
    var selected by rememberSaveable { mutableStateOf(QuickAction.ADD) }
    val context = LocalContext.current
    val scanState by scanViewModel.state.collectAsStateWithLifecycle()
    val voiceState by voiceViewModel.state.collectAsStateWithLifecycle()
    val listen = rememberSpeechInput("Nói các khoản, vd: ăn phở 45k, đổ xăng 80k", voiceViewModel::onSpeech)
    val askImages = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (scanViewModel.hasImagePermission()) scanViewModel.chooseRange() else scanViewModel.permissionDenied()
    }
    LaunchedEffect(voiceState.message) {
        voiceState.message?.let { Toast.makeText(context, it, Toast.LENGTH_SHORT).show(); voiceViewModel.consumeMessage() }
    }
    QuickActionFab(
        selected = selected,
        onSelect = { selected = it },
        onClick = {
            when (selected) {
                QuickAction.ADD -> onAdd()
                QuickAction.VOICE -> listen()
                QuickAction.SCAN -> if (scanViewModel.hasImagePermission()) {
                    scanViewModel.chooseRange()
                } else {
                    askImages.launch(ScreenshotReceiptScanner.imagePermissions().toTypedArray())
                }
            }
        },
        modifier = modifier,
    )
    ReceiptScanDialogs(scanState, onScan = scanViewModel::scan, onDismiss = scanViewModel::dismiss)
    if (voiceState.previewOpen) AiEntryPreviewDialog(voiceState, voiceViewModel)
}
