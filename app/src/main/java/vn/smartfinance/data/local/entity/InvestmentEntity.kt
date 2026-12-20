package vn.smartfinance.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import vn.smartfinance.domain.model.AssetClass

/** Room v2 (AutoMigration 1→2): danh mục đầu tư (Bước 7); v3 (AutoMigration 2→3) thêm [symbol], [priceAt]. */
@Entity(
    tableName = "investments",
    foreignKeys = [
        ForeignKey(entity = ProfileEntity::class, parentColumns = ["id"], childColumns = ["profileId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("profileId")],
)
data class InvestmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val assetClass: AssetClass,
    val name: String,
    val quantityMicros: Long,
    val unitPrice: Long,
    val costBasis: Long,
    val interestRateBps: Int,
    val startAt: Long,
    val termMonths: Int,
    val note: String?,
    val updatedAt: Long,
    val symbol: String? = null,
    val priceAt: Long? = null,
)
