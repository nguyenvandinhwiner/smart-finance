package vn.smartfinance.service

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import vn.smartfinance.core.logging.AppLogger
import vn.smartfinance.domain.repository.BudgetRepository
import vn.smartfinance.domain.repository.CategoryRepository
import vn.smartfinance.domain.repository.CloudSyncRepository
import vn.smartfinance.domain.repository.ProfileRepository
import vn.smartfinance.domain.repository.TransactionRepository
import vn.smartfinance.service.workers.DriveSyncWorker
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Tự đồng bộ Google Drive 15 phút sau khi có giao dịch mới (D109) hoặc đổi danh mục/ngân sách (D113). Theo dõi "dấu" bảng giao dịch của hồ sơ đang dùng
 * (mọi đường ghi: tay, thông báo, ảnh, AI, nhập file) trong tiến trình app — kể cả khi chỉ trình đọc thông báo đang chạy.
 * Các giao dịch trong 15 phút đó đi chung MỘT lượt tải lên; lượt chạy trong WorkManager nên còn sống khi app bị tắt.
 */
@Singleton
class DriveAutoSync @Inject constructor(
    @ApplicationContext private val context: Context,
    private val profiles: ProfileRepository,
    private val transactions: TransactionRepository,
    private val cloud: CloudSyncRepository,
    private val categories: CategoryRepository,
    private val budgets: BudgetRepository,
) {
    fun start(scope: CoroutineScope) {
        scope.launch {
            profiles.observeActiveProfileId().filterNotNull().distinctUntilChanged().collectLatest { profileId ->
                // Danh mục (cả con) và ngân sách cũng nằm trong tệp sao lưu (D113) ⇒ đổi chúng cũng hẹn lượt đồng bộ.
                combine(
                    transactions.observeStamp(profileId),
                    categories.observeCategories(profileId, includeHidden = true),
                    budgets.observeBudgets(profileId),
                ) { stamp, tree, plan -> Triple(stamp, tree, plan) }.distinctUntilChanged().drop(1).collect {
                    runCatching { if (cloud.observeSettings().first().autoSyncEnabled) schedule() }
                        .onFailure { AppLogger.w(TAG, "auto sync schedule failed", it) }
                }
            }
        }
    }

    /** Gọi trên luồng nền (đọc trạng thái WorkManager đồng bộ). */
    private fun schedule() {
        val workManager = WorkManager.getInstance(context)
        val states = workManager.getWorkInfosForUniqueWork(UNIQUE_NAME).get().map { it.state }
        val policy = DriveSyncQueue.policy(states) ?: return
        val request = OneTimeWorkRequestBuilder<DriveSyncWorker>()
            .setInitialDelay(DELAY_MINUTES, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_MINUTES, TimeUnit.MINUTES)
            .build()
        workManager.enqueueUniqueWork(UNIQUE_NAME, policy, request)
    }

    companion object {
        const val UNIQUE_NAME = "drive_auto_sync"
        const val DELAY_MINUTES = 15L
        private const val BACKOFF_MINUTES = 1L
        private const val TAG = "DriveAutoSync"
    }
}

/** Cách xếp lượt tự đồng bộ khi có giao dịch mới (D109). */
internal object DriveSyncQueue {
    /**
     * - Đã có lượt đang chờ ⇒ null (giữ nguyên hẹn giờ, giao dịch mới đi cùng lượt đó — tối đa 15 phút là lên Drive).
     * - Lượt đang tải lên ⇒ nối thêm một lượt sau nó (bản đang tải có thể chưa có giao dịch vừa ghi).
     * - Không có / đã xong ⇒ hẹn lượt mới.
     */
    fun policy(states: List<WorkInfo.State>): ExistingWorkPolicy? = when {
        states.any { it == WorkInfo.State.ENQUEUED || it == WorkInfo.State.BLOCKED } -> null
        states.any { it == WorkInfo.State.RUNNING } -> ExistingWorkPolicy.APPEND_OR_REPLACE
        else -> ExistingWorkPolicy.REPLACE
    }
}
