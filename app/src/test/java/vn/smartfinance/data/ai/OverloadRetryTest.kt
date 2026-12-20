package vn.smartfinance.data.ai

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.domain.ai.AiProviderSettings
import vn.smartfinance.domain.ai.AiTask

class OverloadRetryTest {
    @Test fun `503 thu lai roi chuyen sang model nhanh`() = runTest {
        val calls = mutableListOf<String>()
        val result = OverloadRetry.run(listOf("smart", "fast"), waitMillis = 0) { model ->
            calls += model
            if (model == "smart") AppResult.Failure(AppError.Network(503)) else AppResult.Success("ok")
        }
        assertEquals(AppResult.Success("ok"), result)
        assertEquals(listOf("smart", "smart", "fast"), calls)
    }

    @Test fun `loi khac qua tai tra ve ngay khong thu lai`() = runTest {
        var calls = 0
        val result = OverloadRetry.run(listOf("smart", "fast"), waitMillis = 0) { calls++; AppResult.Failure(AppError.Network(429)) }
        assertEquals(AppResult.Failure(AppError.Network(429)), result)
        assertEquals(1, calls)
    }

    @Test fun `tat ca deu qua tai thi tra loi cuoi`() = runTest {
        var calls = 0
        val result = OverloadRetry.run(listOf("a"), waitMillis = 0) { calls++; AppResult.Failure(AppError.Network(529)) }
        assertEquals(AppResult.Failure(AppError.Network(529)), result)
        assertEquals(OverloadRetry.ATTEMPTS_PER_MODEL, calls)
    }

    @Test fun `phan tich lui ve model nhanh, phan loai chi dung model nhanh`() {
        val settings = AiProviderSettings(fastModel = "fast", smartModel = "smart")
        assertEquals(listOf("smart", "fast"), settings.modelsFor(AiTask.ANALYZE))
        assertEquals(listOf("fast"), settings.modelsFor(AiTask.CLASSIFY))
    }
}
