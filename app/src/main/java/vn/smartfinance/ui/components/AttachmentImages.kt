package vn.smartfinance.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import vn.smartfinance.core.files.AttachmentFiles
import kotlin.math.max

/** Ảnh đính kèm (tệp trong bộ nhớ app) thu nhỏ về [maxPx], giải mã ngoài luồng giao diện; lỗi ⇒ biểu tượng ảnh hỏng. */
@Composable
fun AttachmentImage(fileName: String, maxPx: Int, modifier: Modifier = Modifier, contentScale: ContentScale = ContentScale.Crop) {
    val context = LocalContext.current
    val bitmap by produceState<ImageBitmap?>(null, fileName, maxPx) {
        value = withContext(Dispatchers.IO) {
            runCatching { AttachmentFiles.file(context, fileName)?.let { decodeSampled(it.path, maxPx) } }.getOrNull()
        }
    }
    Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
        val image = bitmap
        if (image != null) {
            Image(image, contentDescription = "Ảnh đính kèm", contentScale = contentScale, modifier = Modifier.fillMaxSize())
        } else {
            Icon(Icons.Outlined.BrokenImage, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Ô ảnh nhỏ có nút × (nếu [onRemove] khác null); chạm để xem lớn. */
@Composable
fun AttachmentThumb(fileName: String, size: Dp, onOpen: () -> Unit, onRemove: (() -> Unit)?) {
    Box(Modifier.size(size)) {
        AttachmentImage(fileName, THUMB_PX, Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp)).clickable(onClick = onOpen))
        onRemove?.let {
            Box(
                Modifier.align(Alignment.TopEnd).padding(4.dp).size(24.dp).clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.6f)).clickable(onClick = it),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Outlined.Close, contentDescription = "Bỏ ảnh", tint = Color.White, modifier = Modifier.size(16.dp)) }
        }
    }
}

/** Xem ảnh toàn màn hình; chạm bất kỳ đâu hoặc nút × để đóng. */
@Composable
fun AttachmentViewer(fileName: String, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black).clickable(onClick = onDismiss)) {
            AttachmentImage(fileName, FULL_PX, Modifier.fillMaxWidth().align(Alignment.Center), ContentScale.Fit)
            IconButton(onClick = onDismiss, modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)) {
                Icon(Icons.Outlined.Close, contentDescription = "Đóng", tint = Color.White)
            }
        }
    }
}

private fun decodeSampled(path: String, maxPx: Int): ImageBitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    if (bounds.outWidth <= 0) return null
    var sample = 1
    while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxPx) sample *= 2
    val bitmap: Bitmap = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
    return bitmap.asImageBitmap()
}

private const val THUMB_PX = 240
private const val FULL_PX = 2048
