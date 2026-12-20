package vn.smartfinance.ui.feature.addtx

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import vn.smartfinance.domain.model.Attachment
import vn.smartfinance.ui.components.AttachmentThumb
import vn.smartfinance.ui.components.AttachmentViewer
import vn.smartfinance.ui.components.ConfirmDialog

/** Ảnh đính kèm (hoá đơn, giấy vay, ảnh chuyển khoản…): chọn từ thư viện, xem lớn, bỏ ảnh. */
@Composable
fun AttachmentSection(state: AddTransactionUiState, viewModel: AddTransactionViewModel) {
    var viewing by remember { mutableStateOf<String?>(null) }
    var confirmRemove by remember { mutableStateOf<Attachment?>(null) }
    val room = AddTransactionViewModel.MAX_IMAGES - state.imageCount
    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(AddTransactionViewModel.MAX_IMAGES),
    ) { uris -> viewModel.addImages(uris.map { it.toString() }) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Ảnh đính kèm (${state.imageCount})", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (state.importingImages) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
        }
        if (state.imageCount > 0) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(state.attachments, key = { "a${it.id}" }) { a ->
                    AttachmentThumb(a.fileName, THUMB, onOpen = { viewing = a.fileName }, onRemove = { confirmRemove = a })
                }
                items(state.pendingImages, key = { "p$it" }) { name ->
                    AttachmentThumb(name, THUMB, onOpen = { viewing = name }, onRemove = { viewModel.removePendingImage(name) })
                }
            }
        }
        OutlinedButton(
            onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            enabled = room > 0 && !state.importingImages,
        ) {
            Icon(Icons.Outlined.AddPhotoAlternate, contentDescription = null)
            Text(if (room > 0) "  Thêm ảnh (hoá đơn, giấy vay…)" else "  Đã đủ ${AddTransactionViewModel.MAX_IMAGES} ảnh")
        }
    }
    viewing?.let { AttachmentViewer(it) { viewing = null } }
    confirmRemove?.let { a ->
        ConfirmDialog(
            title = "Xoá ảnh này?",
            text = "Ảnh sẽ bị xoá khỏi giao dịch và khỏi máy.",
            confirmLabel = "Xoá",
            onConfirm = { viewModel.removeAttachment(a); confirmRemove = null },
            onDismiss = { confirmRemove = null },
        )
    }
}

private val THUMB = 84.dp
