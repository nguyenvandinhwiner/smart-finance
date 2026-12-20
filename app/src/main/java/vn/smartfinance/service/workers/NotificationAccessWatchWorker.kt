package vn.smartfinance.service.workers

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import vn.smartfinance.service.NotificationAccessMonitor

/** Kiểm tra quyền Truy cập thông báo khi app không mở (định kỳ 30 phút, hoặc ngay sau khi trình đọc bị ngắt). */
@HiltWorker
class NotificationAccessWatchWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val monitor: NotificationAccessMonitor,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        monitor.check()
        return Result.success()
    }
}
