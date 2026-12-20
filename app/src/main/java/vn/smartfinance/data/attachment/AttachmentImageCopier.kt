package vn.smartfinance.data.attachment

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import java.io.File
import kotlin.math.max

/** Đọc ảnh người dùng chọn, thu nhỏ cạnh dài ≤ [MAX_SIDE] px, lưu JPEG vào [target]. Lỗi ⇒ ném exception cho tầng gọi bọc. */
internal object AttachmentImageCopier {
    private const val MAX_SIDE = 1600
    private const val QUALITY = 85

    fun copy(context: Context, source: Uri, target: File) {
        val bitmap = decode(context, source)
        try {
            target.parentFile?.mkdirs()
            target.outputStream().use { out -> check(bitmap.compress(Bitmap.CompressFormat.JPEG, QUALITY, out)) { "compress" } }
        } finally {
            bitmap.recycle()
        }
    }

    /** Android 9+: ImageDecoder tự xoay theo EXIF; Android 8: BitmapFactory với hệ số thu nhỏ. */
    private fun decode(context: Context, source: Uri): Bitmap =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, source)) { decoder, info, _ ->
                val scale = MAX_SIDE.toFloat() / max(info.size.width, info.size.height)
                if (scale < 1f) decoder.setTargetSize((info.size.width * scale).toInt(), (info.size.height * scale).toInt())
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(source)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_SIDE) sample *= 2
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            context.contentResolver.openInputStream(source)?.use { BitmapFactory.decodeStream(it, null, options) }
                ?: error("decode")
        }
}
