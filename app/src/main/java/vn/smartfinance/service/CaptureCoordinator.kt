package vn.smartfinance.service

import androidx.work.ExistingWorkPolicy
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import vn.smartfinance.core.common.getOrNull
import vn.smartfinance.core.logging.AppLogger
import vn.smartfinance.data.bank.BankParserRegistry
import vn.smartfinance.data.ocr.ScreenshotReceiptScanner
import vn.smartfinance.data.preferences.CaptureSettingsStore
import vn.smartfinance.domain.model.AppFeature
import vn.smartfinance.domain.model.CaptureSettings
import vn.smartfinance.domain.repository.FeatureConfigRepository
import vn.smartfinance.domain.repository.ProfileRepository
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Đồng bộ lịch chạy ngầm với cờ "Quét tự động" của hồ sơ đang dùng và cài đặt (CLAUDE.md: tính năng tắt
 * thì không đăng ký worker). Gọi [start] một lần ở Application; [refresh] khi người dùng vừa cấp quyền.
 */
@Singleton
class CaptureCoordinator @Inject constructor(
    private val profiles: ProfileRepository,
    private val features: FeatureConfigRepository,
    private val settings: CaptureSettingsStore,
    private val scheduler: CaptureScheduler,
    private val registry: BankParserRegistry,
    private val scanner: ScreenshotReceiptScanner,
) {
    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.Default + CoroutineExceptionHandler { _, e -> AppLogger.w(TAG, "coordinator failed", e) },
    )

    @Volatile private var last: Pair<Boolean, CaptureSettings>? = null

    fun start() {
        scope.launch { registry.reload() }
        scope.launch {
            profiles.observeActiveProfileId().distinctUntilChanged().collectLatest { profileId ->
                val enabled = if (profileId == null) flowOf(false) else {
                    features.observeFeatures(profileId).map { it[AppFeature.BANK_NOTIFICATION_SCAN] == true }
                }
                combine(enabled, settings.observe()) { on, s -> on to s }.distinctUntilChanged().collect { apply(it) }
            }
        }
    }

    fun refresh() {
        last?.let { state -> scope.launch { apply(state) } }
    }

    private suspend fun apply(state: Pair<Boolean, CaptureSettings>) {
        last = state
        val (enabled, s) = state
        if (!enabled) {
            scheduler.cancelAll()
            return
        }
        scheduler.scheduleReminder(s.reminderHour, s.reminderMinute)
        if (s.screenshotOcrEnabled && scanner.hasImagePermission()) {
            // Lần bật đầu tiên: chỉ xét ảnh chụp SAU thời điểm này, không quét lại cả thư viện ảnh.
            if (settings.lastScreenshotSeconds() == null) {
                scanner.latestAddedSeconds().getOrNull()?.let { settings.setLastScreenshotSeconds(it) }
            }
            scheduler.armScreenshotWatcher(ExistingWorkPolicy.KEEP)
        } else {
            scheduler.cancelScreenshotWatcher()
        }
        if (s.remoteRulesUrl != null) scheduler.scheduleRulesSync() else scheduler.cancelRulesSync()
    }

    private companion object {
        const val TAG = "CaptureCoordinator"
    }
}
