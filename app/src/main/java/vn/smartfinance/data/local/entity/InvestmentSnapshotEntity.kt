package vn.smartfinance.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey

/**
 * Room v5 (AutoMigration 4→5): giá trị danh mục đầu tư chốt theo tháng (D87). Chỉ ghi đè dòng của tháng hiện tại;
 * qua tháng mới thì dòng tháng cũ giữ nguyên = giá trị lần ghi cuối cùng trong tháng đó.
 * [month] = năm × 100 + tháng (202612).
 */
@Entity(
    tableName = "investment_snapshots",
    primaryKeys = ["profileId", "month"],
    foreignKeys = [
        ForeignKey(entity = ProfileEntity::class, parentColumns = ["id"], childColumns = ["profileId"], onDelete = ForeignKey.CASCADE),
    ],
)
data class InvestmentSnapshotEntity(
    val profileId: Long,
    val month: Int,
    /** Tổng giá trị theo giá thị trường (đồng). */
    val value: Long,
    /** Tổng vốn (đồng). */
    val costBasis: Long,
    val capturedAt: Long,
)
