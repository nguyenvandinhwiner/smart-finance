package vn.smartfinance.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import vn.smartfinance.data.local.entity.AiProviderConfigEntity
import vn.smartfinance.data.local.entity.AppFeatureConfigEntity
import vn.smartfinance.data.local.entity.BudgetEntity
import vn.smartfinance.data.local.entity.RecurringEntity

@Dao
interface BudgetDao {
    @Query("SELECT * FROM budgets WHERE profileId = :profileId ORDER BY startAt DESC")
    fun observeByProfile(profileId: Long): Flow<List<BudgetEntity>>

    @Query("SELECT * FROM budgets WHERE profileId = :profileId ORDER BY startAt DESC")
    suspend fun getByProfile(profileId: Long): List<BudgetEntity>

    @Insert
    suspend fun insert(budget: BudgetEntity): Long

    @Update
    suspend fun update(budget: BudgetEntity): Int

    @Query("DELETE FROM budgets WHERE id = :budgetId AND profileId = :profileId")
    suspend fun delete(profileId: Long, budgetId: Long): Int
}

@Dao
interface RecurringDao {
    @Query("SELECT * FROM recurring WHERE profileId = :profileId ORDER BY nextRunAt")
    fun observeByProfile(profileId: Long): Flow<List<RecurringEntity>>

    @Insert
    suspend fun insert(recurring: RecurringEntity): Long

    @Update
    suspend fun update(recurring: RecurringEntity): Int

    @Query("DELETE FROM recurring WHERE id = :recurringId AND profileId = :profileId")
    suspend fun delete(profileId: Long, recurringId: Long): Int
}

@Dao
interface FeatureConfigDao {
    /** Bỏ qua cờ đã gỡ khỏi [vn.smartfinance.domain.model.AppFeature] (`AI_CHAT` D94, `SPENDING_ADVISOR` D100): Room ném lỗi với giá trị enum lạ. */
    @Query("SELECT * FROM app_feature_config WHERE profileId = :profileId AND feature NOT IN ('AI_CHAT', 'SPENDING_ADVISOR')")
    fun observeByProfile(profileId: Long): Flow<List<AppFeatureConfigEntity>>

    @Upsert
    suspend fun upsert(config: AppFeatureConfigEntity)
}

@Dao
interface AiProviderConfigDao {
    @Query("SELECT * FROM ai_provider_config WHERE profileId = :profileId ORDER BY priority")
    fun observeByProfile(profileId: Long): Flow<List<AiProviderConfigEntity>>

    @Upsert
    suspend fun upsert(config: AiProviderConfigEntity)
}
