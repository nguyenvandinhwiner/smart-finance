package vn.smartfinance.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import vn.smartfinance.data.local.entity.InvestmentSnapshotEntity

@Dao
interface InvestmentSnapshotDao {
    @Query("SELECT * FROM investment_snapshots WHERE profileId = :profileId ORDER BY month")
    fun observeByProfile(profileId: Long): Flow<List<InvestmentSnapshotEntity>>

    @Upsert
    suspend fun upsert(snapshot: InvestmentSnapshotEntity)
}
