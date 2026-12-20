package vn.smartfinance.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.data.io.ioCall
import vn.smartfinance.domain.model.CaptureSettings
import vn.smartfinance.domain.repository.CaptureSettingsRepository
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** Cài đặt Quét tự động + mốc ảnh chụp màn hình đã quét (DataStore). */
@Singleton
class CaptureSettingsStore @Inject constructor(private val dataStore: DataStore<Preferences>) : CaptureSettingsRepository {

    private val prefs = dataStore.data.catch { if (it is IOException) emit(emptyPreferences()) else throw it }

    override fun observe(): Flow<CaptureSettings> = prefs.map { p ->
        CaptureSettings(
            reminderHour = p[REMINDER_HOUR] ?: CaptureSettings.DEFAULT_REMINDER_HOUR,
            reminderMinute = p[REMINDER_MINUTE] ?: CaptureSettings.DEFAULT_REMINDER_MINUTE,
            screenshotOcrEnabled = p[OCR_ENABLED] ?: false,
            screenshotScanHour = p[SCAN_HOUR] ?: CaptureSettings.DEFAULT_SCREENSHOT_HOUR,
            screenshotScanMinute = p[SCAN_MINUTE] ?: CaptureSettings.DEFAULT_SCREENSHOT_MINUTE,
            remoteRulesUrl = p[RULES_URL],
        )
    }

    override suspend fun setReminderTime(hour: Int, minute: Int): AppResult<Unit> {
        if (!validTime(hour, minute)) return invalidTime()
        return edit { it[REMINDER_HOUR] = hour; it[REMINDER_MINUTE] = minute }
    }

    override suspend fun setScreenshotScanTime(hour: Int, minute: Int): AppResult<Unit> {
        if (!validTime(hour, minute)) return invalidTime()
        return edit { it[SCAN_HOUR] = hour; it[SCAN_MINUTE] = minute }
    }

    private fun validTime(hour: Int, minute: Int) = hour in 0..23 && minute in 0..59

    private fun invalidTime(): AppResult<Unit> = AppResult.Failure(AppError.Validation("Giờ không hợp lệ"))

    override suspend fun setScreenshotOcrEnabled(enabled: Boolean) = edit { it[OCR_ENABLED] = enabled }

    override suspend fun setRemoteRulesUrl(url: String?) = edit {
        val clean = url?.trim()?.takeIf(String::isNotEmpty)
        if (clean == null) it.remove(RULES_URL) else it[RULES_URL] = clean
    }

    /** Mốc DATE_ADDED (giây) của ảnh mới nhất đã xét; null = chưa quét lần nào. */
    suspend fun lastScreenshotSeconds(): Long? = prefs.first()[LAST_SCREENSHOT]

    suspend fun setLastScreenshotSeconds(seconds: Long) = edit { it[LAST_SCREENSHOT] = seconds }

    /** Đã cảnh báo lần mất quyền Truy cập thông báo hiện tại chưa (D106). */
    suspend fun accessLostAlerted(): Boolean = prefs.first()[ACCESS_LOST_ALERTED] ?: false

    suspend fun setAccessLostAlerted(alerted: Boolean) = edit { it[ACCESS_LOST_ALERTED] = alerted }

    private suspend fun edit(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit): AppResult<Unit> =
        ioCall { dataStore.edit(block); Unit }

    private companion object {
        val REMINDER_HOUR = intPreferencesKey("capture_reminder_hour")
        val REMINDER_MINUTE = intPreferencesKey("capture_reminder_minute")
        val OCR_ENABLED = booleanPreferencesKey("capture_screenshot_ocr")
        val SCAN_HOUR = intPreferencesKey("capture_screenshot_scan_hour")
        val SCAN_MINUTE = intPreferencesKey("capture_screenshot_scan_minute")
        val RULES_URL = stringPreferencesKey("capture_remote_rules_url")
        val LAST_SCREENSHOT = longPreferencesKey("capture_last_screenshot_sec")
        val ACCESS_LOST_ALERTED = booleanPreferencesKey("capture_access_lost_alerted")
    }
}
