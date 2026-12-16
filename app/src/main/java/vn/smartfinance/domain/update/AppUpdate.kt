package vn.smartfinance.domain.update

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.core.common.map
import javax.inject.Inject

/** Bản phát hành mới nhất trên GitHub Releases; [apkUrl] null khi bản đó không đính kèm tệp .apk. */
data class ReleaseInfo(
    val tag: String,
    val title: String,
    val notes: String,
    val apkUrl: String?,
    val apkSizeBytes: Long?,
    val pageUrl: String,
)

sealed interface UpdateCheck {
    data object NotConfigured : UpdateCheck
    data class UpToDate(val latestTag: String) : UpdateCheck
    data class Available(val release: ReleaseInfo) : UpdateCheck
}

interface UpdateRepository {
    /** Kho GitHub "chủ/tên-kho" chứa bản phát hành; rỗng = chưa cấu hình. */
    fun observeRepo(): Flow<String>
    suspend fun setRepo(repo: String): AppResult<Unit>
    suspend fun latestRelease(repo: String): AppResult<ReleaseInfo>
}

/** So sánh phiên bản dạng "v1.2.3" / "1.2" / "1.3.0-beta1"; bản có hậu tố (beta, rc…) cũ hơn bản chính thức cùng số. */
object AppVersion {
    fun compare(a: String, b: String): Int {
        val (na, sa) = parse(a)
        val (nb, sb) = parse(b)
        for (i in 0 until maxOf(na.size, nb.size)) {
            val diff = na.getOrElse(i) { 0 }.compareTo(nb.getOrElse(i) { 0 })
            if (diff != 0) return diff
        }
        return when {
            sa == sb -> 0
            sa.isEmpty() -> 1
            sb.isEmpty() -> -1
            else -> sa.compareTo(sb)
        }
    }

    fun isNewer(candidate: String, current: String): Boolean = compare(candidate, current) > 0

    private fun parse(version: String): Pair<List<Int>, String> {
        val core = version.trim().removePrefix("v").removePrefix("V")
        val numbers = core.takeWhile { it.isDigit() || it == '.' }
        val suffix = core.drop(numbers.length).trimStart('-', '+', '.').lowercase()
        return numbers.split('.').mapNotNull { it.toIntOrNull() } to suffix
    }
}

class CheckForUpdateUseCase @Inject constructor(private val updates: UpdateRepository) {
    suspend operator fun invoke(currentVersion: String): AppResult<UpdateCheck> {
        val repo = updates.observeRepo().first()
        if (repo.isBlank()) return AppResult.Success(UpdateCheck.NotConfigured)
        return updates.latestRelease(repo).map { release ->
            if (AppVersion.isNewer(release.tag, currentVersion)) UpdateCheck.Available(release) else UpdateCheck.UpToDate(release.tag)
        }
    }

    companion object {
        private val REPO = Regex("""[A-Za-z0-9](?:[A-Za-z0-9-]{0,38})/[A-Za-z0-9._-]{1,100}""")

        fun validateRepo(repo: String): AppResult<String> {
            val value = repo.trim().removePrefix("https://github.com/").trimEnd('/')
            return if (value.isEmpty() || REPO.matches(value)) AppResult.Success(value)
            else AppResult.Failure(AppError.Validation("Nhập dạng chủ-sở-hữu/tên-kho, vd: tenban/smart-finance"))
        }
    }
}
