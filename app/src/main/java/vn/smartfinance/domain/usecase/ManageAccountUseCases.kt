package vn.smartfinance.domain.usecase

import kotlinx.coroutines.flow.first
import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.domain.model.Account
import vn.smartfinance.domain.model.AccountType
import vn.smartfinance.domain.repository.AccountRepository
import javax.inject.Inject

/** Đổi tên ví/sổ: tên không rỗng, ≤ [MAX_NAME] ký tự, không trùng tài khoản khác cùng hồ sơ (không phân biệt hoa thường). */
class RenameAccountUseCase @Inject constructor(private val accounts: AccountRepository) {
    suspend operator fun invoke(account: Account, newName: String): AppResult<Unit> {
        val name = newName.trim()
        val others = accounts.observeAccounts(account.profileId).first().filter { it.id != account.id }
        val error = when {
            name.isEmpty() -> "Hãy nhập tên"
            name.length > MAX_NAME -> "Tên tối đa $MAX_NAME ký tự"
            name == account.name -> "Tên mới giống tên cũ"
            others.any { it.name.equals(name, ignoreCase = true) } -> "Đã có tài khoản tên \"$name\""
            else -> null
        }
        if (error != null) return AppResult.Failure(AppError.Validation(error))
        return when (val r = accounts.save(account.copy(name = name))) {
            is AppResult.Success -> AppResult.Success(Unit)
            is AppResult.Failure -> r
        }
    }

    companion object {
        const val MAX_NAME = 40
    }
}

/**
 * Xoá ví/sổ. Còn giao dịch ⇒ người dùng chọn chuyển chúng sang [moveToId] (số dư cộng vào ví đó) hoặc xoá luôn
 * (moveToId = null). Luôn giữ lại ít nhất một ví thanh toán để còn chỗ ghi giao dịch.
 */
class DeleteAccountUseCase @Inject constructor(private val accounts: AccountRepository) {
    suspend operator fun invoke(account: Account, moveToId: Long?): AppResult<Unit> {
        val all = accounts.observeAccounts(account.profileId).first()
        val activeWallets = all.filter { it.type == AccountType.WALLET && !it.archived && it.id != account.id }
        val target = moveToId?.let { id -> all.firstOrNull { it.id == id } }
        val error = when {
            account.type == AccountType.DEBT_BOOK -> "Sổ Nợ không xoá được ở đây"
            account.type == AccountType.WALLET && !account.archived && activeWallets.isEmpty() -> "Cần giữ ít nhất một ví thanh toán"
            moveToId != null && (target == null || target.id == account.id) -> "Hãy chọn ví nhận giao dịch khác ví đang xoá"
            else -> null
        }
        if (error != null) return AppResult.Failure(AppError.Validation(error))
        return accounts.delete(account.profileId, account.id, moveToId)
    }
}
