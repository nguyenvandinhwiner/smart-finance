package vn.smartfinance

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import vn.smartfinance.core.logging.AppLogger
import vn.smartfinance.core.session.ActiveSession
import vn.smartfinance.domain.repository.AttachmentRepository
import vn.smartfinance.service.CaptureCoordinator
import vn.smartfinance.service.DriveAutoSync
import vn.smartfinance.service.InvestmentSnapshotRecorder
import vn.smartfinance.service.workers.MarketPriceWorker
import vn.smartfinance.service.workers.SavingMaturityWorker
import java.util.concurrent.TimeUnit
import javax.inject.Inject

@HiltAndroidApp
class SmartFinanceApp : Application(), Configuration.Provider {

    @Inject lateinit var workerFactory: HiltWorkerFactory

    @Inject lateinit var session: ActiveSession

    @Inject lateinit var captureCoordinator: CaptureCoordinator

    @Inject lateinit var attachments: AttachmentRepository

    @Inject lateinit var investmentSnapshots: InvestmentSnapshotRecorder

    @Inject lateinit var driveAutoSync: DriveAutoSync

    private val appScope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, e -> AppLogger.w("App", "startup task failed", e) },
    )

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    override fun onCreate() {
        super.onCreate()
        // Chưa đăng nhập ⇒ không chạy gì trên dữ liệu (CSDL tạm rỗng; dọn ảnh lúc này sẽ xoá nhầm) — D99.
        if (!session.signedIn) return
        captureCoordinator.start()
        scheduleMarketPrices()
        scheduleSavingMaturity()
        appScope.launch { attachments.cleanupOrphans() }
        investmentSnapshots.start(appScope)
        driveAutoSync.start(appScope)
    }

    /** Giá chứng khoán/crypto: mỗi 6 giờ khi có mạng (KEEP ⇒ không đặt lại lịch mỗi lần mở app). Worker tự bỏ qua nếu tắt Đầu Tư. */
    private fun scheduleMarketPrices() {
        val request = PeriodicWorkRequestBuilder<MarketPriceWorker>(PRICE_HOURS, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(this)
            .enqueueUniquePeriodicWork(MarketPriceWorker.UNIQUE_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    /** Kiểm tra sổ tiết kiệm đáo hạn mỗi ngày (không cần mạng, nhẹ: chỉ đọc bảng tài khoản). */
    private fun scheduleSavingMaturity() {
        val request = PeriodicWorkRequestBuilder<SavingMaturityWorker>(SavingMaturityWorker.PERIOD_HOURS, TimeUnit.HOURS).build()
        WorkManager.getInstance(this)
            .enqueueUniquePeriodicWork(SavingMaturityWorker.UNIQUE_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    private companion object {
        const val PRICE_HOURS = 6L
    }
}
