package vn.smartfinance.data.ocr

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.tasks.await
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.data.io.ioCall
import vn.smartfinance.domain.model.CapturedTransaction
import javax.inject.Inject
import javax.inject.Singleton

/** Ảnh có thể là biên lai trong MediaStore. */
data class ScreenshotRef(val uri: Uri, val addedAtSeconds: Long)

/**
 * Tìm ảnh chụp màn hình mới (MediaStore) và đọc chữ bằng ML Kit Text Recognition (on-device, miễn phí).
 * Văn bản OCR chỉ nằm trong bộ nhớ, không lưu và không log.
 */
@Singleton
class ScreenshotReceiptScanner @Inject constructor(@ApplicationContext private val context: Context) {

    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    private val parser = ReceiptTextParser()

    fun hasImagePermission(): Boolean = hasImagePermission(context)

    /**
     * Ảnh biên lai tiềm năng ([ReceiptFolders]: ảnh chụp màn hình + thư mục app ngân hàng/ví) được thêm SAU mốc
     * [afterSeconds]. [newestFirst]: quét tay lấy ảnh mới nhất trước khi chạm [limit]; lịch tự động đi từ cũ tới mới.
     */
    suspend fun receiptImages(afterSeconds: Long, limit: Int, newestFirst: Boolean = false): AppResult<List<ScreenshotRef>> = ioCall {
        val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val found = mutableListOf<ScreenshotRef>()
        context.contentResolver.query(
            collection, projection(), "${MediaStore.Images.Media.DATE_ADDED} > ?", arrayOf(afterSeconds.toString()),
            "${MediaStore.Images.Media.DATE_ADDED} ${if (newestFirst) "DESC" else "ASC"}",
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val addedCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
            val bucketCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
            val pathCol = cursor.getColumnIndex(RELATIVE_PATH)
            while (cursor.moveToNext() && found.size < limit) {
                val path = if (pathCol >= 0) cursor.getString(pathCol) else null
                if (!ReceiptFolders.isCandidate(cursor.getString(bucketCol), path)) continue
                found += ScreenshotRef(ContentUris.withAppendedId(collection, cursor.getLong(idCol)), cursor.getLong(addedCol))
            }
        }
        found
    }

    private fun projection(): Array<String> = listOfNotNull(
        MediaStore.Images.Media._ID, MediaStore.Images.Media.DATE_ADDED, MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
        RELATIVE_PATH.takeIf { Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q },
    ).toTypedArray()

    /** Android 14+: người dùng chỉ cho xem "ảnh đã chọn" ⇒ ảnh chụp mới không thấy được. */
    fun hasLimitedImageAccess(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_IMAGES) != PackageManager.PERMISSION_GRANTED &&
        hasImagePermission()

    /** Mốc DATE_ADDED mới nhất hiện có (để lần bật đầu tiên không quét lại toàn bộ thư viện ảnh). */
    suspend fun latestAddedSeconds(): AppResult<Long> = ioCall {
        context.contentResolver.query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.Images.Media.DATE_ADDED),
            null, null, "${MediaStore.Images.Media.DATE_ADDED} DESC",
        )?.use { if (it.moveToFirst()) it.getLong(0) else 0L } ?: 0L
    }

    /** OCR một ảnh rồi trích giao dịch; Success(null) nếu ảnh không phải biên lai. */
    suspend fun scan(ref: ScreenshotRef): AppResult<CapturedTransaction?> = ioCall {
        val text = recognizer.process(InputImage.fromFilePath(context, ref.uri)).await().text
        // Dấu vân tay = ảnh ⇒ quét lại cùng ảnh (tay sau tự động) bị chặn ở DB bằng dedupHash (D107).
        parser.parse(text, fallbackTime = ref.addedAtSeconds * MILLIS)?.copy(fingerprint = "image:${ref.uri.lastPathSegment}")
    }

    companion object {
        private const val RELATIVE_PATH = "relative_path" // MediaStore.MediaColumns.RELATIVE_PATH (API 29+)
        private const val MILLIS = 1000L

        fun hasImagePermission(context: Context): Boolean = imagePermissions().any {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }

        fun imagePermissions(): List<String> = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE ->
                listOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> listOf(Manifest.permission.READ_MEDIA_IMAGES)
            else -> listOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }
}
