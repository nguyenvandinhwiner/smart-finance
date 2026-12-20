package vn.smartfinance.ui.feature.quickaction

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import vn.smartfinance.service.ReceiptScanReport

/** Hộp thoại theo trạng thái quét: chọn khoảng → tiến độ → kết quả / lỗi. */
@Composable
fun ReceiptScanDialogs(state: ReceiptScanState, onScan: (ScanRange) -> Unit, onDismiss: () -> Unit) {
    when (state) {
        ReceiptScanState.Idle -> Unit
        ReceiptScanState.ChoosingRange -> RangeDialog(onScan, onDismiss)
        is ReceiptScanState.Running -> ProgressDialog(state)
        is ReceiptScanState.Finished -> ResultDialog(state, onDismiss)
        is ReceiptScanState.Error -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Quét ảnh biên lai") },
            text = { Text(state.message) },
            confirmButton = { TextButton(onClick = onDismiss) { Text("Đóng") } },
        )
    }
}

@Composable
private fun RangeDialog(onScan: (ScanRange) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Quét ảnh biên lai") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Đọc ảnh chụp màn hình và ảnh app ngân hàng/ví đã lưu để bổ sung giao dịch. " +
                        "Khoản đã ghi từ thông báo sẽ được bỏ qua.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                ScanRange.entries.forEach { range ->
                    OutlinedButton(onClick = { onScan(range) }, modifier = Modifier.fillMaxWidth()) { Text(range.label) }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Huỷ") } },
    )
}

@Composable
private fun ProgressDialog(state: ReceiptScanState.Running) {
    AlertDialog(
        onDismissRequest = {},
        title = { Text("Đang quét ảnh · ${state.range.label}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (state.total == 0) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text("Đang tìm ảnh…")
                } else {
                    LinearProgressIndicator(progress = { state.done.toFloat() / state.total }, modifier = Modifier.fillMaxWidth())
                    Text("Đã đọc ${state.done}/${state.total} ảnh")
                }
            }
        },
        confirmButton = {},
    )
}

@Composable
private fun ResultDialog(state: ReceiptScanState.Finished, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(resultTitle(state.report)) },
        text = { Text(resultLines(state.range, state.report).joinToString("\n")) },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Xong") } },
    )
}

private fun resultTitle(report: ReceiptScanReport): String =
    if (report.saved > 0) "Đã thêm ${report.saved} giao dịch" else "Không có giao dịch mới"

/** Chỉ số đếm; dòng nhắc quyền "ảnh đã chọn" khi Android 14 chỉ cho xem một phần thư viện. */
internal fun resultLines(range: ScanRange, report: ReceiptScanReport): List<String> = buildList {
    if (report.images == 0) {
        add("Không thấy ảnh chụp màn hình/biên lai nào trong ${range.label.lowercase()}.")
    } else {
        add("Đã đọc ${report.images} ảnh (${range.label.lowercase()}).")
        if (report.duplicates > 0) add("• ${report.duplicates} khoản đã có (từ thông báo hoặc lần quét trước) — bỏ qua.")
        if (report.notReceipts > 0) add("• ${report.notReceipts} ảnh không phải biên lai.")
        if (report.failed > 0) add("• ${report.failed} ảnh không đọc được.")
    }
    if (report.reachedLimit) add("Nhiều ảnh quá: chỉ quét ${report.images} ảnh mới nhất trong khoảng này.")
    if (report.limitedAccess) add("App chỉ được xem ảnh bạn đã chọn. Vào Cài đặt ▸ Quyền ▸ Ảnh ▸ \"Cho phép tất cả\" để quét đủ.")
}
