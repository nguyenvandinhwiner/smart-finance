package vn.smartfinance.data.sheets

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.core.logging.AppLogger
import vn.smartfinance.data.ai.AiHttp
import vn.smartfinance.data.local.dao.SheetSyncDao
import vn.smartfinance.data.local.entity.SheetSyncEntity
import vn.smartfinance.domain.model.CapturedTransaction
import vn.smartfinance.domain.repository.ProfileRepository
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

enum class SheetSyncRun { NOT_CONFIGURED, DONE, RETRY }

/** Local-first: ghi hàng đợi Room trước, WorkManager đẩy lên Google Sheets sau (D105). Không ném exception. */
@Singleton
class SheetSyncRepository @Inject constructor(
    private val dao: SheetSyncDao,
    private val store: SheetWebhookStore,
    private val profiles: ProfileRepository,
    private val http: AiHttp,
) {
    /** Khoá đồng bộ trong tiến trình: worker và nút "Đồng bộ ngay" không gửi cùng một lô 2 lần. */
    private val syncLock = Mutex()

    fun observeRecent(limit: Int): Flow<List<SheetSyncEntity>> = dao.getRecentTransactions(limit)

    /** true = vừa thêm vào hàng đợi; false = chưa cài Webhook, chưa có hồ sơ, hoặc trùng id (đã xếp hàng trước đó). */
    suspend fun enqueue(captured: CapturedTransaction, origin: NotificationOrigin): Boolean = runCatching {
        if (store.url() == null) return false
        val profileId = profiles.observeActiveProfileId().first() ?: return false
        dao.insertIgnore(SheetRowFactory.create(profileId, captured, origin, ZoneId.systemDefault())) != DUPLICATE_ROW
    }.getOrElse {
        AppLogger.w(TAG, "enqueue failed", it)
        false
    }

    suspend fun retryFailed(): AppResult<Unit> = runCatching { dao.resetFailed() }
        .fold({ AppResult.Success(Unit) }, { AppResult.Failure(AppError.Storage(it)) })

    /** Gửi từng lô [BATCH_SIZE] dòng; một lô lỗi ⇒ đánh dấu FAILED (+1 lượt) và báo worker thử lại theo backoff. */
    suspend fun syncPending(now: Long = System.currentTimeMillis()): SheetSyncRun = syncLock.withLock {
        val url = store.url() ?: return SheetSyncRun.NOT_CONFIGURED
        val token = store.token()
        repeat(MAX_BATCHES_PER_RUN) {
            val batch = dao.getPendingTransactions(BATCH_SIZE, MAX_RETRIES)
            if (batch.isEmpty()) {
                dao.deleteOldSynced(now - RETENTION_MILLIS)
                return SheetSyncRun.DONE
            }
            val ids = batch.map(SheetSyncEntity::id)
            val accepted = when (val r = http.post(url, emptyMap(), SheetWebhookProtocol.encode(token, batch))) {
                is AppResult.Success -> SheetWebhookProtocol.isAccepted(r.data)
                is AppResult.Failure -> false
            }
            if (!accepted) {
                dao.markAsFailed(ids)
                return SheetSyncRun.RETRY
            }
            dao.markAsSynced(ids)
        }
        SheetSyncRun.RETRY // còn dòng chờ sau giới hạn lô ⇒ chạy tiếp ở lần sau
    }

    companion object {
        private const val TAG = "SheetSync"
        private const val DUPLICATE_ROW = -1L
        const val BATCH_SIZE = 50
        const val MAX_RETRIES = 5
        private const val MAX_BATCHES_PER_RUN = 10
        private const val RETENTION_MILLIS = 60L * 24 * 60 * 60 * 1000
    }
}
