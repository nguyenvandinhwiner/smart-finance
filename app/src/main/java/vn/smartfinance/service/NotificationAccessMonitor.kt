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
 * Kiểm tra quyền Truy cập thông báo và bật/gỡ cảnh báo theo [AccessAlertPolicy]. Gọi từ worker định kỳ, khi trình
 * đọc bị ngắt/nối lại và khi mở app. Mọi lỗi bị chặn tại đây (CLAUDE.md §1.1).
 */
@Singleton
class NotificationAccessMonitor @Inject constructor(
    @ApplicationContext private val context: Context,
    private val profiles: ProfileRepository,
    private val features: FeatureConfigRepository,
    private val settings: CaptureSettingsStore,
) {
    private val mutex = Mutex()

    suspend fun check() {
        try {
            mutex.withLock { apply(decide()) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLogger.w(TAG, "access check failed", e)
        }
    }

    private suspend fun decide(): AccessAlertAction = AccessAlertPolicy.decide(
        hasAccess = CapturePermissions.hasNotificationAccess(context),
        scanEnabled = scanEnabled(),
        alerted = settings.accessLostAlerted(),
    )

    private suspend fun apply(action: AccessAlertAction) {
        when (action) {
            AccessAlertAction.SHOW -> if (AccessLossNotifications.show(context)) settings.setAccessLostAlerted(true)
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
