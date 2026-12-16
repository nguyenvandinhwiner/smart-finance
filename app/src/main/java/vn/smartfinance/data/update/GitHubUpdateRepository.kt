package vn.smartfinance.data.update

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import vn.smartfinance.BuildConfig
import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.core.common.flatMap
import vn.smartfinance.data.ai.AiHttp
import vn.smartfinance.domain.update.CheckForUpdateUseCase
import vn.smartfinance.domain.update.ReleaseInfo
import vn.smartfinance.domain.update.UpdateRepository
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * GitHub Releases API (công khai, không cần token): `GET /repos/{chủ}/{kho}/releases/latest`.
 * Kho mặc định lấy từ `smartfinance.updateRepo` trong gradle.properties (BuildConfig), người dùng đổi được.
 * Chỉ chấp nhận link tải APK nằm trên github.com (HTTPS).
 */
@Singleton
class GitHubUpdateRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
    private val http: AiHttp,
) : UpdateRepository {

    override fun observeRepo(): Flow<String> = dataStore.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { it[REPO_KEY] ?: BuildConfig.UPDATE_REPO }

    override suspend fun setRepo(repo: String): AppResult<Unit> =
        CheckForUpdateUseCase.validateRepo(repo).flatMap { value ->
            try {
                // Ô trống ⇒ xoá giá trị đã lưu để quay về kho mặc định của bản build.
                dataStore.edit { if (value.isEmpty()) it.remove(REPO_KEY) else it[REPO_KEY] = value }
                AppResult.Success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                AppResult.Failure(AppError.Storage(e))
            }
        }

    override suspend fun latestRelease(repo: String): AppResult<ReleaseInfo> =
        http.get("$API/repos/$repo/releases/latest", HEADERS).flatMap(::parse)

    private companion object {
        const val API = "https://api.github.com"
        val REPO_KEY = stringPreferencesKey("update_github_repo")
        val HEADERS = mapOf("Accept" to "application/vnd.github+json", "User-Agent" to "SmartFinance-Android")
        val JSON = Json { ignoreUnknownKeys = true }
        const val MAX_NOTES = 2_000

        fun parse(body: String): AppResult<ReleaseInfo> = try {
            val dto = JSON.decodeFromString<ReleaseDto>(body)
            val apk = dto.assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) && it.url.startsWith("https://github.com/") }
            AppResult.Success(
                ReleaseInfo(dto.tag, dto.name.ifBlank { dto.tag }, dto.body.take(MAX_NOTES), apk?.url, apk?.size, dto.htmlUrl),
            )
        } catch (e: IllegalArgumentException) {
            AppResult.Failure(AppError.Validation("Không đọc được thông tin bản phát hành"))
        }
    }

    @Serializable
    private data class ReleaseDto(
        @SerialName("tag_name") val tag: String,
        val name: String = "",
        val body: String = "",
        @SerialName("html_url") val htmlUrl: String = "",
        val assets: List<AssetDto> = emptyList(),
    )

    @Serializable
    private data class AssetDto(
        val name: String,
        @SerialName("browser_download_url") val url: String,
        val size: Long = 0,
    )
}
