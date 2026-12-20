package vn.smartfinance.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Room v4: ảnh đính kèm của một giao dịch (hoá đơn, giấy vay…). Ảnh nằm trong bộ nhớ riêng của app
 * (`files/attachments/<fileName>`); bảng chỉ giữ tên tệp. Xoá giao dịch ⇒ dòng ảnh xoá theo (CASCADE),
 * tệp mồ côi được dọn khi mở app.
 */
@Entity(
    tableName = "transaction_attachments",
    foreignKeys = [
        ForeignKey(entity = ProfileEntity::class, parentColumns = ["id"], childColumns = ["profileId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = TransactionEntity::class, parentColumns = ["id"], childColumns = ["transactionId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("profileId"), Index("transactionId")],
)
data class AttachmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val transactionId: Long,
    val fileName: String,
    val createdAt: Long,
)
