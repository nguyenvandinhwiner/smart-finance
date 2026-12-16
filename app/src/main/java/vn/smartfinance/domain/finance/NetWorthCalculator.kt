package vn.smartfinance.domain.finance

import vn.smartfinance.domain.model.AccountType

/**
 * Công thức Tổng Tài Sản Ròng = Ví + Tiết Kiệm + Cho Vay − Nợ.
 *
 * - Ví / Tiết Kiệm: tổng số dư tài khoản WALLET / SAVING.
 * - Nợ theo người: giao dịch nợ ghi ở ví thật (tiền thực sự ra/vào ví).
 *   Vị thế với một người = −Σ amount (Cho Vay −500 ⇒ họ nợ mình +500; Thu Nợ +200 ⇒ còn 300;
 *   Đi Vay +1000 ⇒ mình nợ 1000; Trả Nợ −400 ⇒ còn nợ 600). Dương = phải thu, âm = phải trả.
 * - Tài khoản DEBT_BOOK: số dư dương = phải thu, âm = phải trả (khoản nợ đầu kỳ không qua ví).
 *   Giao dịch nợ ghi trong DEBT_BOOK đã nằm trong số dư sổ nên không cộng lần hai.
 */
object NetWorthCalculator {

    fun calculate(balances: List<AccountBalance>, debtFlows: List<DebtFlow>): NetWorth {
        val positions = outstandingByPerson(debtFlows).values + balancesOf(balances, AccountType.DEBT_BOOK)
        return NetWorth(
            wallets = balancesOf(balances, AccountType.WALLET).sum(),
            savings = balancesOf(balances, AccountType.SAVING).sum(),
            receivables = positions.filter { it > 0 }.sum(),
            payables = -positions.filter { it < 0 }.sum(),
        )
    }

    /** Vị thế nợ ròng theo từng người (khoá đã chuẩn hoá: trim + lowercase). */
    fun outstandingByPerson(debtFlows: List<DebtFlow>): Map<String, Long> =
        debtFlows
            .filter { it.kind.isDebt && it.accountType != AccountType.DEBT_BOOK }
            .groupBy { normalizePerson(it.personName) }
            .mapValues { (_, flows) -> -flows.sumOf { it.amount } }
            .filterValues { it != 0L }

    fun normalizePerson(name: String?): String = name?.trim()?.lowercase().orEmpty()

    private fun balancesOf(balances: List<AccountBalance>, type: AccountType): List<Long> =
        balances.filter { it.type == type }.map { it.balance }
}
