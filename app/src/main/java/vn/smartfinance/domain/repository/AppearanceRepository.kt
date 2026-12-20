package vn.smartfinance.domain.repository

import kotlinx.coroutines.flow.Flow
import vn.smartfinance.core.common.AppResult

/** Tuỳ chọn hiển thị: giao diện Sáng/Tối (chung mọi hồ sơ, mặc định Tối) và ví hiện ở ô Ví của Tổng quan (theo hồ sơ). */
interface AppearanceRepository {
    fun observeDarkTheme(): Flow<Boolean>
    suspend fun setDarkTheme(dark: Boolean): AppResult<Unit>

    /** null = tất cả ví. */
    fun observeHomeWallet(profileId: Long): Flow<Long?>
    suspend fun setHomeWallet(profileId: Long, accountId: Long?): AppResult<Unit>
}
