package vn.smartfinance.data.excel

import vn.smartfinance.data.local.AppDatabase
import vn.smartfinance.data.local.entity.AccountEntity
import vn.smartfinance.data.local.entity.InvestmentEntity

/**
 * Ghi hai sheet phụ vào DB (gọi BÊN TRONG transaction của [ExcelImporter], trước khi nhập giao dịch):
 * - Tài khoản: chưa có ⇒ tạo đủ thông tin; đã có ⇒ khôi phục loại/lãi suất/kỳ hạn/đáo hạn/lưu trữ. Số dư đầu chỉ ghi
 *   khi ví đó chưa có số dư đầu và chưa có giao dịch — tránh cộng hai lần khi nhập lại vào máy đang dùng.
 * - Đầu tư: thêm khoản chưa có (cùng lớp tài sản + tên + mã); khoản đã có giữ nguyên ⇒ nhập lại nhiều lần không nhân đôi.
 */
internal class HoldingsRestorer(private val db: AppDatabase) {

    class Accounts(val created: List<String>, val restored: Int)

    suspend fun restoreAccounts(profileId: Long, rows: List<AccountEntity>): Accounts {
        val dao = db.accountDao()
        val existing = dao.getByProfile(profileId).associateBy { ExcelImporter.key(it.name) }.toMutableMap()
        val created = ArrayList<String>()
        var restored = 0
        rows.distinctBy { ExcelImporter.key(it.name) }.forEach { row ->
            val current = existing[ExcelImporter.key(row.name)]
            if (current == null) {
                existing[ExcelImporter.key(row.name)] = row.copy(id = dao.insert(row))
                created.add(row.name)
                return@forEach
            }
            val fresh = current.initialBalance == 0L && dao.countTransactions(profileId, current.id) == 0
            dao.update(
                current.copy(
                    type = row.type, currency = row.currency, interestRateBps = row.interestRateBps, termMonths = row.termMonths,
                    maturityAt = row.maturityAt, archived = row.archived,
                    initialBalance = if (fresh) row.initialBalance else current.initialBalance,
                ),
            )
            restored++
        }
        return Accounts(created, restored + created.size)
    }

    suspend fun restoreInvestments(profileId: Long, rows: List<InvestmentEntity>): Int {
        val dao = db.investmentDao()
        val seen = dao.getByProfile(profileId).map(::identity).toMutableSet()
        return rows.count { row -> seen.add(identity(row)) && dao.insert(row) > 0 }
    }

    private fun identity(i: InvestmentEntity) =
        Triple(i.assetClass, ExcelImporter.key(i.name), i.symbol?.let(ExcelImporter::key).orEmpty())
}
