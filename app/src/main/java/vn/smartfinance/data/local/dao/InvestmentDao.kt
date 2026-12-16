package vn.smartfinance.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import vn.smartfinance.data.local.entity.InvestmentEntity

@Dao
interface InvestmentDao {
    @Query("SELECT * FROM investments WHERE profileId = :profileId ORDER BY assetClass, name")
    fun observeByProfile(profileId: Long): Flow<List<InvestmentEntity>>

    @Insert
    suspend fun insert(investment: InvestmentEntity): Long

    @Update
    suspend fun update(investment: InvestmentEntity): Int

    @Query("DELETE FROM investments WHERE id = :investmentId AND profileId = :profileId")
    suspend fun delete(profileId: Long, investmentId: Long): Int
}
