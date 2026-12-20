package vn.smartfinance.service

import org.junit.Assert.assertEquals
import org.junit.Test
import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.domain.usecase.CaptureOutcome

class CaptureDiagnosticsTest {
    @Test fun `giu toi da 10 su kien, moi nhat truoc`() {
        val d = CaptureDiagnostics()
        repeat(12) { d.record("pkg$it", CaptureEventKind.SAVED, it.toLong()) }
        val events = d.state.value.events
        assertEquals(CaptureDiagnostics.MAX_EVENTS, events.size)
        assertEquals("pkg11", events.first().packageName)
        assertEquals("pkg2", events.last().packageName)
    }

    @Test fun `doi ket qua ghi giao dich sang loai su kien`() {
        assertEquals(CaptureEventKind.SAVED, CaptureDiagnostics.kindOf(AppResult.Success(CaptureOutcome.Saved(1, pendingNote = false))))
        assertEquals(CaptureEventKind.PENDING_NOTE, CaptureDiagnostics.kindOf(AppResult.Success(CaptureOutcome.Saved(1, pendingNote = true))))
        assertEquals(CaptureEventKind.DISABLED, CaptureDiagnostics.kindOf(AppResult.Success(CaptureOutcome.Disabled)))
        assertEquals(CaptureEventKind.DUPLICATE, CaptureDiagnostics.kindOf(AppResult.Success(CaptureOutcome.Duplicate)))
        assertEquals(CaptureEventKind.FAILED, CaptureDiagnostics.kindOf(AppResult.Failure(AppError.Validation("x"))))
    }
}
