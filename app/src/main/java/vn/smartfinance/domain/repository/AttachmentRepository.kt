package vn.smartfinance.domain.repository

import kotlinx.coroutines.flow.Flow
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.domain.model.Attachment

interface AttachmentRepository {
    fun observe(profileId: Long, transactionId: Long): Flow<List<Attachment>>
    /** Id các giao dịch có ít nhất một ảnh. */
    fun observeTransactionIds(profileId: Long): Flow<Set<Long>>
    /** Chép + thu nhỏ ảnh người dùng chọn ([sourceUri] = content://…) vào bộ nhớ app; trả tên tệp chưa gắn. */
    suspend fun importImage(sourceUri: String): AppResult<String>
    suspend fun attach(profileId: Long, transactionId: Long, fileNames: List<String>): AppResult<Unit>
    suspend fun delete(profileId: Long, attachment: Attachment): AppResult<Unit>
    /** Xoá tệp đã chép nhưng chưa gắn vào giao dịch (người dùng huỷ). */
    suspend fun discard(fileNames: List<String>)
    /** Xoá tệp không còn dòng nào tham chiếu (giao dịch đã xoá); trả số tệp đã xoá. */
    suspend fun cleanupOrphans(): AppResult<Int>
}
