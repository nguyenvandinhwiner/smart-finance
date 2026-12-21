package vn.smartfinance.ui.navigation

import android.net.Uri
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import vn.smartfinance.ui.feature.quickaction.QuickActionHost
import vn.smartfinance.domain.model.AccountType
import vn.smartfinance.domain.model.AppFeature
import vn.smartfinance.domain.repository.FeatureConfigRepository
import vn.smartfinance.domain.repository.ProfileRepository
import vn.smartfinance.domain.usecase.EntryType
import vn.smartfinance.ui.feature.addtx.AddTransactionScreen
import vn.smartfinance.ui.feature.addtx.AddTransactionViewModel
import vn.smartfinance.ui.feature.suggest.SmartAdviceScreen
import vn.smartfinance.ui.feature.aisettings.AiSettingsScreen
import vn.smartfinance.ui.feature.budget.BudgetScreen
import vn.smartfinance.ui.feature.capture.CaptureSetupScreen
import vn.smartfinance.ui.feature.data.DataScreen
import vn.smartfinance.ui.feature.debt.DebtBookActions
import vn.smartfinance.ui.feature.debt.DebtBookScreen
import vn.smartfinance.ui.feature.fire.FireScreen
import vn.smartfinance.ui.feature.guide.GuideScreen
import vn.smartfinance.ui.feature.networth.NetWorthScreen
import vn.smartfinance.ui.feature.report.StatsScreen
import vn.smartfinance.ui.feature.home.HomeActions
import vn.smartfinance.ui.feature.home.HomeScreen
import vn.smartfinance.ui.feature.invest.InvestScreen
import vn.smartfinance.ui.feature.lock.SecurityScreen
import vn.smartfinance.ui.feature.more.MoreActions
import vn.smartfinance.ui.feature.more.MoreScreen
import vn.smartfinance.ui.feature.report.ReportScreen
import vn.smartfinance.ui.feature.review.PendingReviewScreen
import vn.smartfinance.ui.feature.settings.CategoryManagerScreen
import vn.smartfinance.ui.feature.settings.SettingsScreen
import vn.smartfinance.ui.feature.update.UpdateScreen
import vn.smartfinance.ui.feature.wallet.AccountsScreen
import vn.smartfinance.ui.feature.wallet.AccountsViewModel
import javax.inject.Inject

/** Theo dõi cờ tính năng để ẩn/hiện tab và mục tương ứng (CLAUDE.md: tính năng tắt thì ẩn khỏi điều hướng). */
@HiltViewModel
class MainViewModel @Inject constructor(
    profiles: ProfileRepository,
    features: FeatureConfigRepository,
) : ViewModel() {
    private val _features = MutableStateFlow(AppFeature.entries.associateWith { it.defaultEnabled })
    val features: StateFlow<Map<AppFeature, Boolean>> = _features.asStateFlow()

    init {
        viewModelScope.launch(CoroutineExceptionHandler { _, _ -> }) {
            profiles.observeActiveProfileId().filterNotNull().distinctUntilChanged().collectLatest { id ->
                features.observeFeatures(id).collect { _features.value = it }
            }
        }
    }
}

private fun Map<AppFeature, Boolean>.on(feature: AppFeature) = this[feature] ?: feature.defaultEnabled

private object Routes {
    const val HOME = "home"
    const val DEBT = "more/debt"
    const val BUDGET = "more/budget"
    const val REPORT = "report"
    const val MORE = "more"
    const val DATA = "more/data"
    const val SETTINGS = "more/settings"
    const val CATEGORIES = "more/settings/categories"
    const val CAPTURE = "more/settings/capture"
    const val AI = "more/settings/ai"
    const val UPDATE = "more/settings/update"
    const val INVEST = "invest"
    const val FIRE = "more/fire"
    const val NET_WORTH = "home/networth"
    const val STATS = "report/stats"
    const val SUGGEST = "more/suggest"
    const val SECURITY = "more/security"
    const val GUIDE = "more/guide"
    const val REVIEW = "review"
    const val ACCOUNTS = "accounts/{${AccountsViewModel.ARG_TYPE}}"
    const val TX = "tx?${AddTransactionViewModel.ARG_ID}={${AddTransactionViewModel.ARG_ID}}" +
        "&${AddTransactionViewModel.ARG_TYPE}={${AddTransactionViewModel.ARG_TYPE}}" +
        "&${AddTransactionViewModel.ARG_PERSON}={${AddTransactionViewModel.ARG_PERSON}}"

    fun accounts(type: AccountType) = "accounts/${type.name}"

    fun tx(id: Long? = null, type: EntryType? = null, person: String? = null): String = buildString {
        append("tx?${AddTransactionViewModel.ARG_ID}=${id ?: -1}")
        type?.let { append("&${AddTransactionViewModel.ARG_TYPE}=${it.name}") }
        person?.let { append("&${AddTransactionViewModel.ARG_PERSON}=${Uri.encode(it)}") }
    }
}

@Composable
fun MainNavigation(openReview: Boolean, onReviewOpened: () -> Unit, viewModel: MainViewModel = hiltViewModel()) {
    val nav = rememberNavController()
    // Bấm thông báo nhắc 21:30 ⇒ mở thẳng màn Duyệt giao dịch chờ ghi chú.
    LaunchedEffect(openReview) {
        if (openReview) {
            nav.navigate(Routes.REVIEW) { launchSingleTop = true }
            onReviewOpened()
        }
    }
    val features by viewModel.features.collectAsStateWithLifecycle()
    // Theo mẫu `giao dien/`: Tổng quan · Báo cáo · (+) · Đầu tư · Cài đặt. Ngân Sách và Sổ Nợ nằm trong tab Cài đặt.
    val left = listOf(Tab(Routes.HOME, "Tổng quan", Icons.Outlined.AccountBalanceWallet), Tab(Routes.REPORT, "Báo cáo", Icons.Outlined.BarChart))
    val right = listOfNotNull(
        Tab(Routes.INVEST, "Đầu tư", Icons.AutoMirrored.Outlined.TrendingUp).takeIf { features.on(AppFeature.INVESTMENT) },
        Tab(Routes.MORE, "Cài đặt", Icons.Outlined.Settings),
    )
    val route = nav.currentBackStackEntryAsState().value?.destination?.route
    Scaffold(
        bottomBar = {
            if ((left + right).any { it.route == route }) {
                BottomTabBar(left, right, route, onSelect = nav::switchTab) { modifier ->
                    QuickActionHost(onAdd = { nav.navigate(Routes.tx()) }, modifier = modifier)
                }
            }
        },
    ) { padding ->
        // Scaffold ngoài đã chừa status/navigation bar: đánh dấu đã dùng để Scaffold của từng màn không chừa lần hai.
        NavHost(nav, startDestination = Routes.HOME, modifier = Modifier.padding(padding).consumeWindowInsets(padding)) {
            mainGraph(nav, features)
        }
    }
}

private fun NavHostController.switchTab(route: String) = navigate(route) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = true
}

private fun androidx.navigation.NavGraphBuilder.mainGraph(nav: NavHostController, features: Map<AppFeature, Boolean>) {
    val back: () -> Unit = { nav.popBackStack() }
    val debtEnabled = features.on(AppFeature.DEBT_BOOK)
    composable(Routes.HOME) {
        HomeScreen(
            HomeActions(
                openWallets = { nav.navigate(Routes.accounts(AccountType.WALLET)) },
                openSavings = { nav.navigate(Routes.accounts(AccountType.SAVING)) },
                openDebtBook = { if (debtEnabled) nav.navigate(Routes.DEBT) },
                openBudget = { nav.navigate(Routes.BUDGET) },
                openReport = { nav.switchTab(Routes.REPORT) },
                editTransaction = { nav.navigate(Routes.tx(id = it)) },
                openReview = { nav.navigate(Routes.REVIEW) },
                openNetWorth = { nav.navigate(Routes.NET_WORTH) },
                openInvest = { if (features.on(AppFeature.INVESTMENT)) nav.switchTab(Routes.INVEST) },
            ),
        )
    }
    composable(Routes.NET_WORTH) { NetWorthScreen(onBack = back) }
    composable(Routes.STATS) { StatsScreen(onBack = back, onEditTransaction = { nav.navigate(Routes.tx(id = it)) }) }
    composable(Routes.BUDGET) {
        BudgetScreen(onBack = back, openSuggest = { nav.navigate(Routes.SUGGEST) }.takeIf { features.on(AppFeature.SMART_SUGGESTIONS) })
    }
    composable(Routes.REPORT) { ReportScreen(onEditTransaction = { nav.navigate(Routes.tx(id = it)) }, openStats = { nav.navigate(Routes.STATS) }) }
    composable(Routes.REVIEW) {
        PendingReviewScreen(onBack = back, onEditDetails = { nav.navigate(Routes.tx(id = it)) })
    }
    composable(Routes.DEBT) {
        DebtBookScreen(
            DebtBookActions(
                addDebt = { person -> nav.navigate(Routes.tx(type = EntryType.DEBT, person = person)) },
                editTransaction = { nav.navigate(Routes.tx(id = it)) },
                back = back,
            ),
        )
    }
    composable(Routes.MORE) {
        MoreScreen(
            MoreActions(
                openSettings = { nav.navigate(Routes.SETTINGS) },
                openData = { nav.navigate(Routes.DATA) },
                openSecurity = { nav.navigate(Routes.SECURITY) },
                openGuide = { nav.navigate(Routes.GUIDE) },
                openBudget = { nav.navigate(Routes.BUDGET) },
                openDebt = { nav.navigate(Routes.DEBT) }.takeIf { debtEnabled },
                openFire = { nav.navigate(Routes.FIRE) }.takeIf { features.on(AppFeature.FIRE_TRACKER) },
                openSuggest = { nav.navigate(Routes.SUGGEST) }.takeIf { features.on(AppFeature.SMART_SUGGESTIONS) },
            ),
        )
    }
    composable(Routes.DATA) { DataScreen(onBack = back) }
    composable(Routes.SECURITY) { SecurityScreen(onBack = back) }
    composable(Routes.GUIDE) { GuideScreen(onBack = back) }
    composable(Routes.SETTINGS) {
        SettingsScreen(
            onBack = back,
            onOpenCategories = { nav.navigate(Routes.CATEGORIES) },
            onOpenCapture = { nav.navigate(Routes.CAPTURE) },
            onOpenAi = { nav.navigate(Routes.AI) },
            onOpenUpdate = { nav.navigate(Routes.UPDATE) },
        )
    }
    composable(Routes.UPDATE) { UpdateScreen(onBack = back) }
    composable(Routes.INVEST) {
        InvestScreen(
            onBack = null,
            openFire = { nav.navigate(Routes.FIRE) }.takeIf { features.on(AppFeature.FIRE_TRACKER) },
            openSavings = { nav.navigate(Routes.accounts(AccountType.SAVING)) },
        )
    }
    composable(Routes.FIRE) { FireScreen(onBack = back) }
    composable(Routes.SUGGEST) { SmartAdviceScreen(onBack = back) }
    composable(Routes.CAPTURE) { CaptureSetupScreen(onBack = back) }
    composable(Routes.AI) { AiSettingsScreen(onBack = back) }
    composable(Routes.CATEGORIES) { CategoryManagerScreen(onBack = back) }
    composable(
        Routes.ACCOUNTS,
        arguments = listOf(navArgument(AccountsViewModel.ARG_TYPE) { type = NavType.StringType }),
    ) { AccountsScreen(onBack = back) }
    composable(
        Routes.TX,
        arguments = listOf(
            navArgument(AddTransactionViewModel.ARG_ID) { type = NavType.LongType; defaultValue = -1L },
            navArgument(AddTransactionViewModel.ARG_TYPE) { type = NavType.StringType; nullable = true; defaultValue = null },
            navArgument(AddTransactionViewModel.ARG_PERSON) { type = NavType.StringType; nullable = true; defaultValue = null },
        ),
    ) { AddTransactionScreen(onDone = back) }
}
