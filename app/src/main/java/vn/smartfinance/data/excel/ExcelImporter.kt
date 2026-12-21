package vn.smartfinance.data.excel

import androidx.room.withTransaction
import vn.smartfinance.data.local.AppDatabase
import vn.smartfinance.data.local.entity.AccountEntity
import vn.smartfinance.data.local.entity.CategoryEntity
import vn.smartfinance.data.local.entity.TransactionEntity
import vn.smartfinance.domain.finance.DedupChecker
import vn.smartfinance.domain.finance.DedupKey
import vn.smartfinance.domain.model.AccountType
import vn.smartfinance.domain.model.CategoryKind
import vn.smartfinance.domain.model.ImportReport
import vn.smartfinance.domain.model.TransactionSource
import vn.smartfinance.domain.model.TransactionStatus
import java.io.InputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Nhập `finance_assist_records.xlsx` vào một hồ sơ trong MỘT DB transaction: khôi phục sheet "Tài Khoản"/"Đầu Tư"
 * nếu có ([HoldingsRestorer]), sheet "Danh Mục"/"Ngân Sách" ([PlanRestorer]), tìm/tạo Ví theo tên, tìm/tạo Danh Mục theo tên (ưu tiên danh mục con), chống trùng bằng [DedupChecker].
 * Ném exception khi lỗi — [ExcelRepositoryImpl] bọc thành AppResult.
 */
@Singleton
class ExcelImporter @Inject constructor(private val db: AppDatabase) {

    suspend fun import(profileId: Long, input: InputStream): ImportReport {
        val sheets = input.use(XlsxReader::readSheets)
        val sheet = RecordRowMapper.map(sheets.values.first())
        val now = System.currentTimeMillis()
        val savedAccounts = HoldingsSheets.find(sheets, HoldingsSheets.ACCOUNTS)?.let { HoldingsSheets.parseAccounts(it, profileId) }.orEmpty()
        val savedInvestments = HoldingsSheets.find(sheets, HoldingsSheets.INVESTMENTS)
            ?.let { HoldingsSheets.parseInvestments(it, profileId, now) }.orEmpty()
        val savedCategories = HoldingsSheets.find(sheets, PlanSheets.CATEGORIES)?.let(PlanSheets::parseCategories).orEmpty()
        val savedBudgets = HoldingsSheets.find(sheets, PlanSheets.BUDGETS)?.let { PlanSheets.parseBudgets(it, now) }.orEmpty()
        return db.withTransaction {
            val holdings = HoldingsRestorer(db)
            // Tài khoản trước: sổ tiết kiệm có đúng loại/lãi suất trước khi giao dịch được gắn vào.
            val restored = holdings.restoreAccounts(profileId, savedAccounts)
            // Cây danh mục trước giao dịch: tên trong cột `Danh Mục` khớp đúng danh mục con thay vì tạo nhóm cha phẳng (D113).
            val plan = PlanRestorer(db.categoryDao(), db.budgetDao()).restore(profileId, savedCategories, savedBudgets)
            val accounts = resolveAccounts(profileId, sheet.records.map { it.second.wallet })
            val categories = resolveCategories(profileId, sheet.records.map { it.second })
            val entities = sheet.records.map { (_, row) ->
                row.toEntity(profileId, accounts.ids.getValue(key(row.wallet)), categories.ids.getValue(key(row.category)))
            }
            val inserted = insertNew(profileId, entities)
            ImportReport(
                inserted = inserted,
                skippedDuplicates = entities.size - inserted,
                repairedRows = sheet.repairedRows,
                createdAccounts = restored.created + accounts.created,
                createdCategories = categories.created,
                issues = sheet.issues,
                restoredAccounts = restored.restored,
                restoredInvestments = holdings.restoreInvestments(profileId, savedInvestments),
                restoredCategories = plan.categories,
                restoredBudgets = plan.budgets,
            )
        }
    }

    private class Resolved(val ids: Map<String, Long>, val created: List<String>)

    private suspend fun resolveAccounts(profileId: Long, names: List<String>): Resolved {
        val dao = db.accountDao()
        val existing = dao.getByProfile(profileId)
        val ids = existing.associate { key(it.name) to it.id }.toMutableMap()
        val created = ArrayList<String>()
        var order = (existing.maxOfOrNull { it.sortOrder } ?: -1) + 1
        names.distinctBy(::key).filter { key(it) !in ids }.forEach { name ->
            ids[key(name)] = dao.insert(newAccount(profileId, name.trim(), order++))
            created.add(name.trim())
        }
        return Resolved(ids, created)
    }

    private suspend fun resolveCategories(profileId: Long, rows: List<RecordRow>): Resolved {
        val dao = db.categoryDao()
        val existing = dao.getByProfile(profileId)
        // getByProfile trả danh mục con trước ⇒ trùng tên thì danh mục con thắng.
        val ids = HashMap<String, Long>()
        existing.forEach { ids.putIfAbsent(key(it.name), it.id) }
        val created = ArrayList<String>()
        var order = existing.count { it.parentId == null }
        rows.distinctBy { key(it.category) }.filter { key(it.category) !in ids }.forEach { row ->
            val name = row.category.trim()
            ids[key(name)] = dao.insert(newCategory(profileId, name, inferKind(name, row.amount), order++))
            created.add(name)
        }
        return Resolved(ids, created)
    }

    /** Chỉ thêm giao dịch chưa có; `dedupHash` unique chặn trùng thêm một lớp ở tầng DB. */
    private suspend fun insertNew(profileId: Long, entities: List<TransactionEntity>): Int {
        val dao = db.transactionDao()
        val existing = dao.dedupKeys(profileId)
        val keys = entities.map { DedupKey(it.timestamp, it.amount, it.walletId) }
        val seen = existing.groupingBy { it }.eachCount().toMutableMap()
        val toInsert = DedupChecker.filterNew(existing, keys).map { index ->
            val k = keys[index]
            val occurrence = seen[k] ?: 0
            seen[k] = occurrence + 1
            entities[index].copy(dedupHash = DedupChecker.hash(profileId, k, TransactionSource.IMPORT, occurrence))
        }
        if (toInsert.isEmpty()) return 0
        return dao.insertAllIgnoringDuplicates(toInsert).count { it != -1L }
    }

    private fun RecordRow.toEntity(profileId: Long, walletId: Long, categoryId: Long): TransactionEntity {
        val now = System.currentTimeMillis()
        return TransactionEntity(
            profileId = profileId, timestamp = timestamp, amount = amount, currency = currency,
            walletId = walletId, categoryId = categoryId, excludeFromReport = excludeFromReport,
            event = event, note = note, linkedTransactionCode = transactionCode, transactionType = transactionType,
            personName = person?.trim(), status = TransactionStatus.CONFIRMED, source = TransactionSource.IMPORT,
            dedupHash = null, createdAt = now, updatedAt = now,
        )
    }

    private fun newAccount(profileId: Long, name: String, order: Int) = AccountEntity(
        profileId = profileId, name = name, type = inferAccountType(name), initialBalance = 0, currency = "VND",
        interestRateBps = null, termMonths = null, maturityAt = null, color = null, icon = null,
        archived = false, sortOrder = order,
    )

    private fun newCategory(profileId: Long, name: String, kind: CategoryKind, order: Int) = CategoryEntity(
        profileId = profileId, parentId = null, name = name, kind = kind,
        color = DEFAULT_COLOR, icon = DEFAULT_ICON, hidden = false, sortOrder = order,
    )

    companion object {
        private const val DEFAULT_COLOR = "#8E8E93"
        private const val DEFAULT_ICON = "category"

        internal fun key(name: String) = RecordColumns.normalize(name)

        internal fun inferAccountType(name: String): AccountType {
            val n = key(name)
            return when {
                "tiết kiệm" in n -> AccountType.SAVING
                "sổ nợ" in n -> AccountType.DEBT_BOOK
                else -> AccountType.WALLET
            }
        }

        /** Danh mục lạ: đoán loại theo tên nợ quen thuộc, còn lại theo dấu số tiền. */
        internal fun inferKind(name: String, amount: Long): CategoryKind = when (key(name)) {
            "cho vay" -> CategoryKind.LEND
            "thu nợ" -> CategoryKind.COLLECT_DEBT
            "đi vay" -> CategoryKind.BORROW
            "trả nợ" -> CategoryKind.REPAY_DEBT
            "điều chỉnh số dư" -> CategoryKind.ADJUSTMENT
            else -> if (amount < 0) CategoryKind.EXPENSE else CategoryKind.INCOME
        }
    }
}
