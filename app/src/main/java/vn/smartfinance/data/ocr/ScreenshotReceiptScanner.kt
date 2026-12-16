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

/** Ảnh chụp màn hình mới trong MediaStore. */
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

    /** Ảnh trong thư mục Screenshots được thêm SAU mốc [afterSeconds], cũ trước, tối đa [limit] ảnh. */
    suspend fun newScreenshots(afterSeconds: Long, limit: Int): AppResult<List<ScreenshotRef>> = ioCall {
        val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(MediaStore.Images.Media._ID, MediaStore.Images.Media.DATE_ADDED, MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
        val found = mutableListOf<ScreenshotRef>()
        context.contentResolver.query(
            collection, projection, "${MediaStore.Images.Media.DATE_ADDED} > ?", arrayOf(afterSeconds.toString()),
            "${MediaStore.Images.Media.DATE_ADDED} ASC",
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val addedCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
            val bucketCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
            while (cursor.moveToNext() && found.size < limit) {
                if (cursor.getString(bucketCol)?.contains(SCREENSHOT_BUCKET, ignoreCase = true) != true) continue
                found += ScreenshotRef(ContentUris.withAppendedId(collection, cursor.getLong(idCol)), cursor.getLong(addedCol))
            }
        }
        found
    }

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
        parser.parse(text, fallbackTime = ref.addedAtSeconds * MILLIS)
    }

    companion object {
        private const val SCREENSHOT_BUCKET = "screenshot"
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
