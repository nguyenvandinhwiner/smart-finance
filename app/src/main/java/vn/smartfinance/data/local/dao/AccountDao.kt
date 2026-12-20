package vn.smartfinance.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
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

    @Query("SELECT COUNT(*) FROM transactions WHERE profileId = :profileId AND walletId = :accountId")
    suspend fun countTransactions(profileId: Long, accountId: Long): Int

    @Query("UPDATE transactions SET walletId = :toId WHERE profileId = :profileId AND walletId = :fromId")
    suspend fun moveTransactions(profileId: Long, fromId: Long, toId: Long): Int

    @Query("UPDATE recurring SET accountId = :toId WHERE profileId = :profileId AND accountId = :fromId")
    suspend fun moveRecurring(profileId: Long, fromId: Long, toId: Long): Int

    @Query("DELETE FROM transactions WHERE profileId = :profileId AND walletId = :accountId")
    suspend fun deleteTransactions(profileId: Long, accountId: Long): Int

    @Query("DELETE FROM recurring WHERE profileId = :profileId AND accountId = :accountId")
    suspend fun deleteRecurring(profileId: Long, accountId: Long): Int

    @Query("DELETE FROM accounts WHERE id = :accountId AND profileId = :profileId")
    suspend fun delete(profileId: Long, accountId: Long): Int

    /**
     * Xoá ví trong MỘT DB transaction: [moveToId] khác null ⇒ chuyển giao dịch + giao dịch định kỳ sang ví đó;
     * null ⇒ xoá luôn giao dịch của ví (ảnh đính kèm xoá theo CASCADE).
     */
    @Transaction
    suspend fun deleteAccount(profileId: Long, accountId: Long, moveToId: Long?): Int {
        if (moveToId != null) {
            moveTransactions(profileId, accountId, moveToId)
            moveRecurring(profileId, accountId, moveToId)
        } else {
            deleteTransactions(profileId, accountId)
            deleteRecurring(profileId, accountId)
        }
        return delete(profileId, accountId)
    }
}
