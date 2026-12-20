package vn.smartfinance.service

import androidx.work.ExistingWorkPolicy
import androidx.work.WorkInfo.State
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.smartfinance.domain.model.DriveSyncSettings
import vn.smartfinance.domain.model.StorageMode

class DriveSyncQueueTest {
    @Test fun `waiting sync keeps its timer so new transactions join it`() {
        assertNull(DriveSyncQueue.policy(listOf(State.ENQUEUED)))
        assertNull(DriveSyncQueue.policy(listOf(State.RUNNING, State.BLOCKED)))
    }

    @Test fun `running upload gets one more sync after it`() {
        assertEquals(ExistingWorkPolicy.APPEND_OR_REPLACE, DriveSyncQueue.policy(listOf(State.RUNNING)))
    }

    @Test fun `nothing waiting schedules a new sync`() {
        assertEquals(ExistingWorkPolicy.REPLACE, DriveSyncQueue.policy(emptyList()))
        assertEquals(ExistingWorkPolicy.REPLACE, DriveSyncQueue.policy(listOf(State.SUCCEEDED, State.FAILED, State.CANCELLED)))
    }

    @Test fun `auto sync only when connected to Drive and signed in`() {
        assertTrue(DriveSyncSettings(storageMode = StorageMode.GOOGLE_DRIVE).autoSyncEnabled)
        assertFalse(DriveSyncSettings(storageMode = StorageMode.OFFLINE).autoSyncEnabled)
        assertFalse(DriveSyncSettings(storageMode = StorageMode.GOOGLE_DRIVE, signedOut = true).autoSyncEnabled)
    }
}
