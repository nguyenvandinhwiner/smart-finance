package vn.smartfinance.service.workers

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.core.logging.AppLogger
import vn.smartfinance.domain.market.RefreshMarketPricesUseCase
import vn.smartfinance.domain.model.AppFeature
import vn.smartfinance.domain.repository.FeatureConfigRepository
import vn.smartfinance.domain.repository.ProfileRepository
import vn.smartfinance.domain.usecase.ObservePortfolioUseCase
import vn.smartfinance.domain.usecase.RecordInvestmentSnapshotUseCase
import java.time.ZoneId

/** Cập nhật giá Chứng khoán / Crypto của hồ sơ đang dùng (định kỳ, chỉ khi có mạng và bật Đầu Tư). */
@HiltWorker
class MarketPriceWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val profiles: ProfileRepository,
    private val features: FeatureConfigRepository,
    private val refresh: RefreshMarketPricesUseCase,
    private val portfolio: ObservePortfolioUseCase,
    private val snapshot: RecordInvestmentSnapshotUseCase,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = try {
        val profileId = profiles.observeActiveProfileId().first()
        if (profileId == null || features.observeFeatures(profileId).first()[AppFeature.INVESTMENT] != true) {
            Result.success()
        } else {
            val r = refresh(profileId, System.currentTimeMillis())
            // Chốt giá trị đầu tư của tháng hiện tại kể cả khi app không mở (ví dụ ngày cuối tháng) — D87.
            val zone = ZoneId.systemDefault()
            snapshot(profileId, portfolio(profileId, zone).first(), zone, System.currentTimeMillis())
            val network = r is AppResult.Failure && r.error is AppError.Network
            if (network && runAttemptCount < MAX_RETRIES) Result.retry() else Result.success()
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        AppLogger.w(TAG, "price refresh failed", e)
        Result.success()
    }

    companion object {
        private const val TAG = "MarketPriceWorker"
        private const val MAX_RETRIES = 3
        const val UNIQUE_NAME = "market_price_refresh"
    }
}
