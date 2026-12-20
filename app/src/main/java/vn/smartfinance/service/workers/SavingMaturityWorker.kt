package vn.smartfinance.service.workers

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import vn.smartfinance.core.logging.AppLogger
import vn.smartfinance.domain.finance.SavingMaturity
import vn.smartfinance.domain.repository.AccountRepository
import vn.smartfinance.domain.repository.ProfileRepository
import vn.smartfinance.service.SavingNotifications
import java.util.concurrent.TimeUnit

/** Mỗi ngày một lần: sổ nào đáo hạn trong 24 giờ qua thì báo (mỗi lần đáo hạn báo khoảng một lần, không cần lưu trạng thái). */
@HiltWorker
class SavingMaturityWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val profiles: ProfileRepository,
    private val accounts: AccountRepository,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        try {
            val profileId = profiles.observeActiveProfileId().first() ?: return Result.success()
            val due = SavingMaturity.maturedWithin(accounts.observeAccounts(profileId).first(), System.currentTimeMillis(), WINDOW)
            SavingNotifications.showMatured(applicationContext, due.map { it.name })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLogger.w(TAG, "maturity check failed", e)
        }
        return Result.success()
    }

    companion object {
        private const val TAG = "SavingMaturity"
        const val UNIQUE_NAME = "saving_maturity_check"
        const val PERIOD_HOURS = 24L
        private val WINDOW = TimeUnit.HOURS.toMillis(PERIOD_HOURS)
    }
}
