package vn.smartfinance.data.backup

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.add
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import vn.smartfinance.data.io.HttpStatusException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Gọi trực tiếp Google Drive REST v3 bằng OkHttp (nhẹ hơn nhiều so với thư viện google-api-client).
 * Hàm blocking — chỉ gọi từ Dispatchers.IO. Lỗi HTTP ⇒ [HttpStatusException] (không đọc nội dung lỗi).
 * Không log request/response (chứa token và dữ liệu tài chính).
 */
@Singleton
class DriveRestClient @Inject constructor() {
    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()
    private val json = Json { ignoreUnknownKeys = true }

    @Serializable
    private data class FileList(val files: List<DriveFile> = emptyList())

    fun findFolder(token: String, name: String, parentId: String): String? = query(
        token,
        "mimeType='$FOLDER_MIME' and name='${escape(name)}' and '${escape(parentId)}' in parents and trashed=false",
    ).firstOrNull()?.id

    fun createFolder(token: String, name: String, parentId: String): String {
        val body = buildJsonObject {
            put("name", name)
            put("mimeType", FOLDER_MIME)
            putJsonArray("parents") { add(parentId) }
        }.toString().toRequestBody(JSON_MIME)
        return execute(token, Request.Builder().url(filesUrl().build()).post(body)).toDriveFile().id
    }

    fun listFiles(token: String, folderId: String): List<DriveFile> =
        query(token, "'${escape(folderId)}' in parents and mimeType!='$FOLDER_MIME' and trashed=false")

    fun upload(token: String, folderId: String, name: String, bytes: ByteArray): String {
        val metadata = buildJsonObject {
            put("name", name)
            putJsonArray("parents") { add(folderId) }
        }.toString().toRequestBody(JSON_MIME)
        val body = MultipartBody.Builder().setType("multipart/related".toMediaType())
            .addPart(metadata)
            .addPart(bytes.toRequestBody(XLSX_MIME.toMediaType()))
            .build()
        val url = "$UPLOAD_BASE/files".toHttpUrl().newBuilder()
            .addQueryParameter("uploadType", "multipart")
            .addQueryParameter("fields", FILE_FIELDS)
            .build()
        return execute(token, Request.Builder().url(url).post(body)).toDriveFile().id
    }

    fun rename(token: String, fileId: String, newName: String) {
        val body = buildJsonObject { put("name", newName) }.toString().toRequestBody(JSON_MIME)
        execute(token, Request.Builder().url(fileUrl(fileId)).patch(body))
    }

    fun delete(token: String, fileId: String) {
        execute(token, Request.Builder().url(fileUrl(fileId)).delete())
    }

    fun download(token: String, fileId: String): ByteArray {
        val url = fileUrl(fileId).newBuilder().addQueryParameter("alt", "media").build()
        return send(token, Request.Builder().url(url).get()) { it }
    }

    private fun query(token: String, q: String): List<DriveFile> {
        val url = filesUrl()
            .addQueryParameter("q", q)
            .addQueryParameter("spaces", "drive")
            .addQueryParameter("pageSize", "100")
            .addQueryParameter("fields", "files($FILE_FIELDS)")
            .build()
        val text = execute(token, Request.Builder().url(url).get())
        return json.decodeFromString(FileList.serializer(), text).files
    }

    private fun execute(token: String, builder: Request.Builder): String =
        send(token, builder) { String(it, Charsets.UTF_8) }

    private fun <T> send(token: String, builder: Request.Builder, read: (ByteArray) -> T): T {
        val request = builder.header("Authorization", "Bearer $token").build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw HttpStatusException(response.code)
            return read(response.body?.bytes() ?: ByteArray(0))
        }
    }

    private fun String.toDriveFile(): DriveFile = json.decodeFromString(DriveFile.serializer(), this)

    private fun filesUrl(): HttpUrl.Builder = "$API_BASE/files".toHttpUrl().newBuilder()

    private fun fileUrl(fileId: String): HttpUrl =
        "$API_BASE/files".toHttpUrl().newBuilder().addPathSegment(fileId).addQueryParameter("fields", FILE_FIELDS).build()

    /** Escape cho chuỗi trong truy vấn `q` của Drive. */
    private fun escape(value: String) = value.replace("\\", "\\\\").replace("'", "\\'")

    companion object {
        const val ROOT = "root"
        private const val API_BASE = "https://www.googleapis.com/drive/v3"
        private const val UPLOAD_BASE = "https://www.googleapis.com/upload/drive/v3"
        private const val FILE_FIELDS = "id,name,modifiedTime"
        private const val FOLDER_MIME = "application/vnd.google-apps.folder"
        private const val XLSX_MIME = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        private val JSON_MIME = "application/json; charset=UTF-8".toMediaType()
    }
}
