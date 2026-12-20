package vn.smartfinance.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import vn.smartfinance.domain.finance.SavingUnification
import vn.smartfinance.domain.model.AssetClass
import vn.smartfinance.domain.model.Investment
import java.time.LocalDate
import java.time.ZoneId

/**
 * v3 → v4 (D66, D68):
 * 1. Bảng `transaction_attachments` (ảnh đính kèm giao dịch).
 * 2. Gộp "Tiết kiệm" của tab Đầu tư vào sổ Tiết Kiệm trong Ví: mỗi dòng `investments` lớp SAVING thành một tài khoản
 *    SAVING (số dư đầu = gốc + lãi tính tới hôm nay, giữ lãi suất/kỳ hạn/ngày đáo hạn) rồi xoá dòng cũ —
 *    để màn chính, màn Tiết Kiệm và tab Đầu tư cùng một con số. Room chạy migration trong một transaction.
 */
class Migration3To4(private val today: () -> LocalDate = { LocalDate.now(ZONE) }) : Migration(3, 4) {

    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `transaction_attachments` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`profileId` INTEGER NOT NULL, `transactionId` INTEGER NOT NULL, `fileName` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, " +
                "FOREIGN KEY(`profileId`) REFERENCES `profiles`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
                "FOREIGN KEY(`transactionId`) REFERENCES `transactions`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_transaction_attachments_profileId` ON `transaction_attachments` (`profileId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_transaction_attachments_transactionId` ON `transaction_attachments` (`transactionId`)")
        legacySavings(db).forEach { convert(db, it) }
    }

    private fun legacySavings(db: SupportSQLiteDatabase): List<Investment> = db.query(
        "SELECT id, profileId, name, costBasis, interestRateBps, startAt, termMonths FROM investments WHERE assetClass = 'SAVING'",
    ).use { c ->
        buildList {
            while (c.moveToNext()) {
                add(
                    Investment(
                        id = c.getLong(0), profileId = c.getLong(1), assetClass = AssetClass.SAVING, name = c.getString(2),
                        costBasis = c.getLong(3), interestRateBps = c.getInt(4), startAt = c.getLong(5), termMonths = c.getInt(6),
                        updatedAt = 0,
                    ),
                )
            }
        }
    }

    private fun convert(db: SupportSQLiteDatabase, saving: Investment) {
        val names = db.query("SELECT name FROM accounts WHERE profileId = ?", arrayOf<Any>(saving.profileId)).use { c ->
            buildList { while (c.moveToNext()) add(c.getString(0)) }
        }
        val order = db.query("SELECT COALESCE(MAX(sortOrder), 0) + 1 FROM accounts WHERE profileId = ?", arrayOf<Any>(saving.profileId))
            .use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }
        val account = SavingUnification.toAccount(saving, names, today(), ZONE, order)
        db.execSQL(
            "INSERT INTO accounts (profileId, name, type, initialBalance, currency, interestRateBps, termMonths, maturityAt, " +
                "color, icon, archived, sortOrder) VALUES (?, ?, 'SAVING', ?, 'VND', ?, ?, ?, NULL, NULL, 0, ?)",
            arrayOf<Any?>(
                account.profileId, account.name, account.initialBalance, account.interestRateBps, account.termMonths,
                account.maturityAt, account.sortOrder,
            ),
        )
        db.execSQL("DELETE FROM investments WHERE id = ?", arrayOf<Any>(saving.id))
    }

    private companion object {
        val ZONE: ZoneId get() = ZoneId.systemDefault()
    }
}
