package vn.smartfinance.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import vn.smartfinance.domain.model.TransactionSource
import vn.smartfinance.data.excel.RecordRow
import vn.smartfinance.data.local.entity.TransactionEntity
import vn.smartfinance.domain.finance.AccountBalance
import vn.smartfinance.domain.finance.DedupKey
import vn.smartfinance.domain.finance.DebtFlow
import vn.smartfinance.domain.finance.TransactionStamp
import vn.smartfinance.domain.model.TransactionStatus

@Dao
interface TransactionDao {
    @Query(
        """
        SELECT * FROM transactions
        WHERE profileId = :profileId AND timestamp >= :from AND timestamp < :to
        ORDER BY timestamp DESC
        """,
    )
    fun observeRange(profileId: Long, from: Long, to: Long): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE profileId = :profileId AND status = :status ORDER BY timestamp DESC")
    fun observeByStatus(profileId: Long, status: TransactionStatus): Flow<List<TransactionEntity>>

    /** Số dư = số dư đầu + tổng mọi giao dịch của tài khoản (gồm cả PENDING_NOTE vì tiền đã thực sự đi). */
    @Query(
        """
        SELECT a.id AS accountId, a.type AS type,
               a.initialBalance + COALESCE(SUM(t.amount), 0) AS balance
        FROM accounts a
        LEFT JOIN transactions t ON t.walletId = a.id
        WHERE a.profileId = :profileId
        GROUP BY a.id
        """,
    )
    fun observeAccountBalances(profileId: Long): Flow<List<AccountBalance>>

    @Query(
        """
        SELECT t.personName AS personName, c.kind AS kind, a.type AS accountType,
               SUM(t.amount) AS amount
        FROM transactions t
        INNER JOIN categories c ON c.id = t.categoryId
        INNER JOIN accounts a ON a.id = t.walletId
        WHERE t.profileId = :profileId
          AND c.kind IN ('LEND', 'COLLECT_DEBT', 'BORROW', 'REPAY_DEBT')
        GROUP BY t.personName, c.kind, a.type
        """,
    )
    fun observeDebtFlows(profileId: Long): Flow<List<DebtFlow>>

    @Query(
        """
        SELECT t.* FROM transactions t
        INNER JOIN categories c ON c.id = t.categoryId
        WHERE t.profileId = :profileId
          AND c.kind IN ('LEND', 'COLLECT_DEBT', 'BORROW', 'REPAY_DEBT')
        ORDER BY t.timestamp DESC
        """,
    )
    fun observeDebtTransactions(profileId: Long): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE id = :transactionId AND profileId = :profileId")
    suspend fun getById(profileId: Long, transactionId: Long): TransactionEntity?

    @Query("SELECT createdAt FROM transactions WHERE id = :transactionId AND profileId = :profileId")
    suspend fun createdAt(profileId: Long, transactionId: Long): Long?

    @Insert
    suspend fun insert(transaction: TransactionEntity): Long

    /** Room bọc @Insert danh sách trong một transaction: lỗi ở bất kỳ dòng nào ⇒ không dòng nào được ghi. */
    @Insert
    suspend fun insertAll(transactions: List<TransactionEntity>): List<Long>

    /** Nhập hàng loạt: dòng trùng `dedupHash` bị bỏ qua (trả -1) thay vì làm hỏng cả lô. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnoringDuplicates(transactions: List<TransactionEntity>): List<Long>

    @Query("SELECT timestamp, amount, walletId FROM transactions WHERE profileId = :profileId")
    suspend fun dedupKeys(profileId: Long): List<DedupKey>

    @Query(
        """
        SELECT timestamp, amount, walletId FROM transactions
        WHERE profileId = :profileId AND timestamp BETWEEN :from AND :to
        """,
    )
    suspend fun dedupKeysBetween(profileId: Long, from: Long, to: Long): List<DedupKey>

    @Query(
        """
        SELECT timestamp, amount, walletId, note, source FROM transactions
        WHERE profileId = :profileId AND timestamp BETWEEN :from AND :to
        """,
    )
    suspend fun nearbyForDedup(profileId: Long, from: Long, to: Long): List<NearbyRow>

    @Query("SELECT COUNT(*) AS count, IFNULL(MAX(updatedAt), 0) AS lastUpdated FROM transactions WHERE profileId = :profileId")
    fun observeStamp(profileId: Long): Flow<TransactionStamp>

    /** Dữ liệu 11 cột để xuất Excel, theo thời gian tăng dần. */
    @Query(
        """
        SELECT t.timestamp AS timestamp, t.amount AS amount, t.currency AS currency,
               a.name AS wallet, c.name AS category, t.excludeFromReport AS excludeFromReport,
               t.event AS event, t.note AS note, t.linkedTransactionCode AS transactionCode,
               t.transactionType AS transactionType, t.personName AS person
        FROM transactions t
        INNER JOIN accounts a ON a.id = t.walletId
        INNER JOIN categories c ON c.id = t.categoryId
        WHERE t.profileId = :profileId AND t.status = :status
        ORDER BY t.timestamp, t.id
        """,
    )
    suspend fun exportRows(profileId: Long, status: TransactionStatus): List<RecordRow>

    @Update
    suspend fun update(transaction: TransactionEntity): Int

    @Query("DELETE FROM transactions WHERE id = :transactionId AND profileId = :profileId")
    suspend fun delete(profileId: Long, transactionId: Long): Int

    @Query("DELETE FROM transactions WHERE profileId = :profileId AND id IN (:ids)")
    suspend fun deleteAll(profileId: Long, ids: List<Long>): Int

    @Query("UPDATE transactions SET categoryId = :categoryId WHERE profileId = :profileId AND id IN (:ids)")
    suspend fun recategorize(profileId: Long, ids: List<Long>, categoryId: Long): Int
}

/** Dòng nhẹ cho chống trùng có so nội dung (D108). */
data class NearbyRow(val timestamp: Long, val amount: Long, val walletId: Long, val note: String?, val source: TransactionSource)
