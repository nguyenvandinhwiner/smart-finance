package vn.smartfinance.ui.feature.invest

import vn.smartfinance.domain.usecase.ObserveVisibleProfileUseCase
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.core.common.Money
import vn.smartfinance.domain.finance.PortfolioCalculator
import vn.smartfinance.domain.finance.PortfolioSummary
import vn.smartfinance.domain.market.MarketSymbols
import vn.smartfinance.domain.market.RefreshMarketPricesUseCase
import vn.smartfinance.domain.model.AccountType
import vn.smartfinance.domain.model.AssetClass
import vn.smartfinance.domain.model.Investment
import vn.smartfinance.domain.repository.AccountRepository
import vn.smartfinance.domain.repository.ProfileRepository
import vn.smartfinance.domain.repository.TransactionRepository
import vn.smartfinance.domain.usecase.ObservePortfolioUseCase
import vn.smartfinance.domain.usecase.BuyInvestmentUseCase
import vn.smartfinance.domain.usecase.TradeInvestmentUseCase
import vn.smartfinance.domain.usecase.TradeResult
import vn.smartfinance.ui.components.appZone
import vn.smartfinance.ui.feature.wallet.AccountItem
import vn.smartfinance.ui.components.toMessage
import javax.inject.Inject

data class InvestUiState(
    val summary: PortfolioSummary? = null,
    /** Hộp thêm/sửa đang mở: id = 0 ⇒ thêm mới. */
    val editing: Investment? = null,
    val message: String? = null,
    /** Đang lấy giá thị trường. */
    val refreshing: Boolean = false,
    /** Ví thanh toán còn dùng (kèm số dư) — nơi trừ tiền khi mua tài sản. */
    val wallets: List<AccountItem> = emptyList(),
    /** Sổ tiết kiệm (màn Tiết Kiệm) — cùng nguồn với ô Tiết Kiệm ở màn chính. */
    val savings: List<AccountItem> = emptyList(),
    /** Hộp Bán đang mở. */
    val selling: Investment? = null,
    /** Hộp Xoá (chọn hoàn tiền về ví) đang mở. */
    val deleting: Investment? = null,
)

@HiltViewModel
class InvestViewModel @Inject constructor(
    private val visibleProfile: ObserveVisibleProfileUseCase,
    profiles: ProfileRepository,
    observePortfolio: ObservePortfolioUseCase,
    private val buyInvestment: BuyInvestmentUseCase,
    private val accounts: AccountRepository,
    private val transactions: TransactionRepository,
    private val refreshPrices: RefreshMarketPricesUseCase,
    private val trade: TradeInvestmentUseCase,
) : ViewModel() {
    private val _state = MutableStateFlow(InvestUiState())
    val state: StateFlow<InvestUiState> = _state.asStateFlow()
    private var profileId: Long? = null
    private val errors = CoroutineExceptionHandler { _, _ -> _state.update { it.copy(message = "Không đọc được danh mục đầu tư") } }

    init {
        viewModelScope.launch(errors) {
            visibleProfile().collectLatest { id ->
                profileId = id
                launch { refresh(id, force = false, announce = false) }
                launch { observeAccounts(id) }
                observePortfolio(id, appZone).collect { s -> _state.update { it.copy(summary = s) } }
            }
        }
    }

    private suspend fun observeAccounts(id: Long) {
        combine(accounts.observeAccounts(id), transactions.observeAccountBalances(id)) { list, balances ->
            val byId = balances.associate { it.accountId to it.balance }
            fun of(type: AccountType) = list.filter { it.type == type && !it.archived }.map { AccountItem(it, byId[it.id] ?: it.initialBalance) }
            of(AccountType.WALLET) to of(AccountType.SAVING)
        }.collect { (wallets, savings) -> _state.update { it.copy(wallets = wallets, savings = savings) } }
    }

    fun add(assetClass: AssetClass) {
        val id = profileId ?: return
        val now = System.currentTimeMillis()
        _state.update { it.copy(editing = Investment(profileId = id, assetClass = assetClass, name = "", costBasis = 0, startAt = now, updatedAt = now)) }
    }

    fun edit(investment: Investment) = _state.update { it.copy(editing = investment) }

    fun closeEditor() = _state.update { it.copy(editing = null) }

    /** [fundingWalletId] khác null ⇒ trừ tiền mua ở ví đó. */
    fun save(investment: Investment, fundingWalletId: Long?) {
        viewModelScope.launch(errors) {
            val now = System.currentTimeMillis()
            when (val r = buyInvestment(investment.copy(updatedAt = now), fundingWalletId, now)) {
                is AppResult.Success -> {
                    val saved = r.data
                    val base = saved.mergedQuantity?.let { total ->
                        "Đã gộp vào ${saved.name} có sẵn: tổng ${PortfolioCalculator.formatQuantity(total, grouped = true)} ${investment.assetClass.unitLabel}"
                    } ?: "Đã lưu tài sản"
                    val wallet = _state.value.wallets.firstOrNull { it.account.id == fundingWalletId }?.account?.name
                    val text = if (wallet != null && saved.addedCost > 0) "$base · đã trừ ${Money.format(saved.addedCost)} từ $wallet" else base
                    _state.update { it.copy(editing = null, message = text) }
                    if (MarketSymbols.of(investment) != null) refresh(investment.profileId, force = true, announce = false)
                }
                is AppResult.Failure -> _state.update { it.copy(message = r.error.toMessage()) }
            }
        }
    }

    /** Mua coin bằng USDT đang giữ (giá nhập bằng USDT). */
    fun buyWithUsdt(coin: Investment, quantityMicros: Long, priceUsdtMicros: Long) {
        viewModelScope.launch(errors) {
            when (val r = trade.buyWithUsdt(coin, quantityMicros, priceUsdtMicros, System.currentTimeMillis())) {
                is AppResult.Success -> {
                    _state.update { it.copy(editing = null, message = "Đã mua ${coin.name.trim()} · trừ ${usdtText(r.data.amount)} USDT") }
                    refresh(coin.profileId, force = true, announce = false)
                }
                is AppResult.Failure -> _state.update { it.copy(message = r.error.toMessage()) }
            }
        }
    }

    fun startSell(investment: Investment) = _state.update { it.copy(selling = investment, editing = null) }

    fun closeSell() = _state.update { it.copy(selling = null) }

    /** Coin khác ⇒ đổi sang USDT; chứng khoán/vàng/USDT ⇒ tiền đồng về ví. Lỗi nhập chỉ báo, hộp vẫn mở. */
    fun sell(input: SellInput) {
        val inv = _state.value.selling ?: return
        val qty = if (input.all) inv.quantityMicros else PortfolioCalculator.parseQuantity(input.quantity)
            ?: return _state.update { it.copy(message = "Số lượng không hợp lệ (vd 0,5)") }
        val now = System.currentTimeMillis()
        viewModelScope.launch(errors) {
            val toUsdt = sellsToUsdt(inv)
            val r = if (toUsdt) {
                val price = PortfolioCalculator.parseQuantity(input.price) ?: return@launch _state.update { it.copy(message = "Giá USDT không hợp lệ") }
                trade.sellForUsdt(inv.id, inv.profileId, qty, price, now)
            } else {
                val price = Money.parse(input.price) ?: return@launch _state.update { it.copy(message = "Giá bán không hợp lệ") }
                val wallet = input.walletId ?: return@launch _state.update { it.copy(message = "Hãy chọn ví nhận tiền") }
                trade.sellForCash(inv.id, inv.profileId, qty, price, wallet, now)
            }
            when (r) {
                is AppResult.Success -> {
                    _state.update { it.copy(selling = null, message = soldText(inv, toUsdt, input.walletId, r.data)) }
                    if (toUsdt) refresh(inv.profileId, force = true, announce = false)
                }
                is AppResult.Failure -> _state.update { it.copy(message = r.error.toMessage()) }
            }
        }
    }

    private fun soldText(inv: Investment, toUsdt: Boolean, walletId: Long?, result: TradeResult): String {
        if (toUsdt) return "Đã bán ${inv.name} · nhận ${usdtText(result.amount)} USDT"
        val wallet = _state.value.wallets.firstOrNull { it.account.id == walletId }?.account?.name.orEmpty()
        val profit = result.profit?.takeIf { inv.costBasis > 0 }?.let { " · lãi/lỗ ${Money.format(it, signed = true)}" }.orEmpty()
        return "Đã bán ${inv.name} · ${Money.format(result.amount)} về $wallet$profit"
    }

    private fun usdtText(micros: Long) = PortfolioCalculator.formatQuantity(micros, grouped = true)

    fun startDelete(investment: Investment) = _state.update { it.copy(deleting = investment, editing = null) }

    fun closeDelete() = _state.update { it.copy(deleting = null) }

    /** Xoá khoản đầu tư; chọn ví ⇒ hoàn số tiền nhập về ví đó (nguyên khối với việc xoá). */
    fun delete(input: DeleteInput) {
        val inv = _state.value.deleting ?: return
        val refund = if (input.walletId == null) 0L else Money.parse(input.refund)
            ?: return _state.update { it.copy(message = "Số tiền hoàn không hợp lệ") }
        viewModelScope.launch(errors) {
            when (val r = trade.delete(inv.id, inv.profileId, input.walletId, refund, System.currentTimeMillis())) {
                is AppResult.Success -> {
                    val wallet = _state.value.wallets.firstOrNull { it.account.id == input.walletId }?.account?.name
                    val text = if (wallet != null) "Đã xoá ${inv.name} · hoàn ${Money.format(refund)} về $wallet" else "Đã xoá ${inv.name}"
                    _state.update { it.copy(deleting = null, message = text) }
                }
                is AppResult.Failure -> _state.update { it.copy(message = r.error.toMessage()) }
            }
        }
    }

    /** Nút "Cập nhật giá". */
    fun refreshNow() {
        val id = profileId ?: return
        if (_state.value.refreshing) return
        viewModelScope.launch(errors) { refresh(id, force = true, announce = true) }
    }

    private suspend fun refresh(id: Long, force: Boolean, announce: Boolean) {
        _state.update { it.copy(refreshing = true) }
        val r = refreshPrices(id, System.currentTimeMillis(), force)
        val text = when {
            r is AppResult.Failure -> if (announce) "Chưa lấy được giá: ${r.error.toMessage()}" else null
            !announce -> null
            else -> (r as AppResult.Success).data.let { p ->
                when {
                    p.skipped -> "Chưa có cổ phiếu/crypto nào có mã để tự lấy giá"
                    p.missing > 0 -> "Đã cập nhật ${p.updated} mã, ${p.missing} mã không tìm thấy giá (kiểm tra ô Mã)"
                    else -> "Đã cập nhật giá ${p.updated} mã"
                }
            }
        }
        _state.update { it.copy(refreshing = false, message = text ?: it.message) }
    }

    fun consumeMessage() = _state.update { it.copy(message = null) }
}
