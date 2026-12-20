package vn.smartfinance.service

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import vn.smartfinance.core.logging.AppLogger
import vn.smartfinance.domain.repository.ProfileRepository
import vn.smartfinance.domain.usecase.ObservePortfolioUseCase
import vn.smartfinance.domain.usecase.RecordInvestmentSnapshotUseCase
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Khi app đang chạy: mỗi lần danh mục đầu tư hoặc giá đổi (mua/bán/sửa, cập nhật giá) thì ghi đè số chốt của tháng hiện tại (D87).
 * Chỉ ghi khi tổng giá trị/vốn đổi ⇒ vài lần ghi nhỏ mỗi ngày, không tốn pin.
 */
@Singleton
class InvestmentSnapshotRecorder @Inject constructor(
    private val profiles: ProfileRepository,
    private val portfolio: ObservePortfolioUseCase,
    private val record: RecordInvestmentSnapshotUseCase,
) {
    @OptIn(FlowPreview::class)
    fun start(scope: CoroutineScope) {
        scope.launch {
            profiles.observeActiveProfileId().filterNotNull().distinctUntilChanged().collectLatest { profileId ->
                val zone = ZoneId.systemDefault()
                portfolio(profileId, zone)
                    .map { it to (it.invested to it.costBasis) }
                    .distinctUntilChanged { a, b -> a.second == b.second }
                    .debounce(DEBOUNCE_MS)
                    .collect { (summary, _) ->
                        runCatching { record(profileId, summary, zone, System.currentTimeMillis()) }
                            .onFailure { AppLogger.w(TAG, "snapshot failed", it) }
                    }
            }
        }
    }

    private companion object {
        const val TAG = "InvestSnapshot"
        const val DEBOUNCE_MS = 2_000L
    }
}
