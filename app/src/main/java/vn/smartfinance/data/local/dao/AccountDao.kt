package vn.smartfinance.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import vn.smartfinance.data.local.entity.AccountEntity

@Dao
interface AccountDao {
    @Query("SELECT * FROM accounts WHERE profileId = :profileId ORDER BY sortOrder, name")
    fun observeByProfile(profileId: Long): Flow<List<AccountEntity>>

    @Query("SELECT * FROM accounts WHERE profileId = :profileId ORDER BY sortOrder, name")
    suspend fun getByProfile(profileId: Long): List<AccountEntity>

    @Insert
    suspend fun insert(account: AccountEntity): Long

    @Insert
    suspend fun insertAll(accounts: List<AccountEntity>): List<Long>

    @Update
    suspend fun update(account: AccountEntity): Int

    @Query("UPDATE accounts SET archived = :archived WHERE id = :accountId AND profileId = :profileId")
    suspend fun setArchived(profileId: Long, accountId: Long, archived: Boolean): Int
}
