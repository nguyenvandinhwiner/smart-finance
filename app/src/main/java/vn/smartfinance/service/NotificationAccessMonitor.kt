package vn.smartfinance.service

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import vn.smartfinance.core.logging.AppLogger
import vn.smartfinance.data.preferences.CaptureSettingsStore
import vn.smartfinance.domain.model.AppFeature
import vn.smartfinance.domain.repository.FeatureConfigRepository
import vn.smartfinance.domain.repository.ProfileRepository
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Kiểm tra quyền Truy cập thông báo + trình đọc có đang chạy, rồi bật/gỡ cảnh báo theo [AccessAlertPolicy]. Gọi từ worker định kỳ, khi trình
 * đọc bị ngắt/nối lại và khi mở app. Mọi lỗi bị chặn tại đây (CLAUDE.md §1.1).
 */
@Singleton
class NotificationAccessMonitor @Inject constructor(
    @ApplicationContext private val context: Context,
    private val profiles: ProfileRepository,
    private val features: FeatureConfigRepository,
    private val settings: CaptureSettingsStore,
    private val reconnector: ListenerReconnector,
) {
    private val mutex = Mutex()

    suspend fun check() {
        try {
            mutex.withLock { apply(problem()) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLogger.w(TAG, "access check failed", e)
        }
    }

    /** Có quyền mà trình đọc không chạy ⇒ thử gọi lại trước (D110), vẫn không được mới cảnh báo. */
    private suspend fun problem(): AccessProblem {
        val hasAccess = CapturePermissions.hasNotificationAccess(context)
        val scanEnabled = scanEnabled()
        val running = !(hasAccess && scanEnabled) || reconnector.ensureRunning()
        return AccessAlertPolicy.problem(hasAccess, running, scanEnabled)
    }

    private suspend fun apply(problem: AccessProblem) {
        when (AccessAlertPolicy.decide(problem, settings.accessLostAlerted())) {
            AccessAlertAction.SHOW -> if (AccessLossNotifications.show(context, problem)) settings.setAccessLostAlerted(true)
            AccessAlertAction.CLEAR -> {
                AccessLossNotifications.cancel(context)
                settings.setAccessLostAlerted(false)
            }
            AccessAlertAction.NONE -> Unit
        }
    }

    private suspend fun scanEnabled(): Boolean {
        val profileId = profiles.observeActiveProfileId().first() ?: return false
        return features.observeFeatures(profileId).first()[AppFeature.BANK_NOTIFICATION_SCAN] == true
    }

    private companion object {
        const val TAG = "AccessMonitor"
    }
}
