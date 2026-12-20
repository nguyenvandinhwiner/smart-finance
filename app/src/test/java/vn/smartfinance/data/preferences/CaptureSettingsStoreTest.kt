package vn.smartfinance.data.preferences

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.domain.model.CaptureSettings

class CaptureSettingsStoreTest {
    @get:Rule val folder = TemporaryFolder()

    private lateinit var scope: CoroutineScope
    private lateinit var store: CaptureSettingsStore

    @Before
    fun setUp() {
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val dataStore = PreferenceDataStoreFactory.create(scope = scope) { folder.newFile("capture.preferences_pb").also { it.delete() } }
        store = CaptureSettingsStore(dataStore)
    }

    @After
    fun tearDown() = scope.cancel()

    @Test
    fun `gio quet anh mac dinh truoc gio nhac`() = runBlocking {
        val s = store.observe().first()
        assertEquals(CaptureSettings.DEFAULT_SCREENSHOT_HOUR, s.screenshotScanHour)
        assertEquals(CaptureSettings.DEFAULT_SCREENSHOT_MINUTE, s.screenshotScanMinute)
        assertTrue(s.screenshotScanHour * 60 + s.screenshotScanMinute < s.reminderHour * 60 + s.reminderMinute)
    }

    @Test
    fun `luu gio quet anh hop le`() = runBlocking {
        assertTrue(store.setScreenshotScanTime(7, 45) is AppResult.Success)
        val s = store.observe().first()
        assertEquals(7, s.screenshotScanHour)
        assertEquals(45, s.screenshotScanMinute)
    }

    @Test
    fun `tu choi gio quet khong hop le va giu gio cu`() = runBlocking {
        assertTrue(store.setScreenshotScanTime(24, 0) is AppResult.Failure)
        assertTrue(store.setScreenshotScanTime(10, 60) is AppResult.Failure)
        assertEquals(CaptureSettings.DEFAULT_SCREENSHOT_HOUR, store.observe().first().screenshotScanHour)
    }
}
