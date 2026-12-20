package vn.smartfinance.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import vn.smartfinance.data.local.entity.AttachmentEntity

@Dao
interface AttachmentDao {
    @Query("SELECT * FROM transaction_attachments WHERE profileId = :profileId AND transactionId = :transactionId ORDER BY createdAt, id")
    fun observeFor(profileId: Long, transactionId: Long): Flow<List<AttachmentEntity>>

    /** Id các giao dịch có ảnh — để hiện biểu tượng kẹp giấy trong danh sách. */
    @Query("SELECT DISTINCT transactionId FROM transaction_attachments WHERE profileId = :profileId")
    fun observeTransactionIds(profileId: Long): Flow<List<Long>>

    @Insert
    suspend fun insertAll(attachments: List<AttachmentEntity>): List<Long>

    @Query("DELETE FROM transaction_attachments WHERE id = :attachmentId AND profileId = :profileId")
    suspend fun delete(profileId: Long, attachmentId: Long): Int

    /** Mọi tên tệp còn được tham chiếu (mọi hồ sơ) — để dọn tệp mồ côi. */
    @Query("SELECT fileName FROM transaction_attachments")
    suspend fun allFileNames(): List<String>
}
