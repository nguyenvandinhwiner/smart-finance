package vn.smartfinance.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import vn.smartfinance.data.local.entity.SheetSyncEntity

@Dao
interface SheetSyncDao {

    /** Chống trùng tầng 1: trùng `id` ⇒ IGNORE, trả về -1 (thông báo bị đăng lại không vào hàng đợi lần 2). */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(tx: SheetSyncEntity): Long

    @Query(
        "SELECT * FROM sheet_sync_queue WHERE syncStatus IN ('PENDING', 'FAILED') AND retryCount < :maxRetries " +
            "ORDER BY timestamp LIMIT :limit",
    )
    suspend fun getPendingTransactions(limit: Int, maxRetries: Int): List<SheetSyncEntity>

    /** Đã lên Sheet ⇒ xoá nội dung gốc khỏi máy. */
    @Query("UPDATE sheet_sync_queue SET syncStatus = 'SYNCED', rawText = '' WHERE id IN (:ids)")
    suspend fun markAsSynced(ids: List<String>)

    @Query("UPDATE sheet_sync_queue SET syncStatus = 'FAILED', retryCount = retryCount + 1 WHERE id IN (:ids)")
    suspend fun markAsFailed(ids: List<String>)

    /** Người dùng bấm "Đồng bộ ngay": cho các dòng đã hết lượt thử được gửi lại. */
    @Query("UPDATE sheet_sync_queue SET syncStatus = 'PENDING', retryCount = 0 WHERE syncStatus = 'FAILED'")
    suspend fun resetFailed()

    @Query("SELECT * FROM sheet_sync_queue ORDER BY timestamp DESC LIMIT :limit")
    fun getRecentTransactions(limit: Int = 20): Flow<List<SheetSyncEntity>>

    @Query("DELETE FROM sheet_sync_queue WHERE syncStatus = 'SYNCED' AND timestamp < :beforeTimestamp")
    suspend fun deleteOldSynced(beforeTimestamp: Long): Int
}
