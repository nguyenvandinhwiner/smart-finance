# CODEMAP — Bản đồ nhanh cho người/AI sửa app

> Mục đích: sửa giao diện, thêm tính năng, sửa lỗi, vá bảo mật **mà không phải đọc lại cả dự án**.
> Đọc theo thứ tự: `PROGRESS.md` (phần "Trạng thái" + "Việc tiếp theo") → tệp này → chỉ mở mục `ARCHITECTURE.md` cần thiết.
> Đường dẫn gốc mã nguồn: `app/src/main/java/vn/smartfinance/` (viết tắt `…/`). Test: `app/src/test/java/vn/smartfinance/`.

## 1. Tìm file theo việc cần làm

| Việc | Mở các file này |
|---|---|
| Đổi màu, phông, giao diện sáng/tối | `…/ui/theme/Theme.kt` (`DarkColors`/`LightColors`, `LocalDarkTheme`, `IncomeColor`, `ExpenseColor`, `WarningColor` đổi theo nền, `HeroAmountStyle`) · lưu lựa chọn Sáng/Tối: `domain/repository/AppearanceRepository.kt` + `data/preferences/AppearanceStore.kt`, áp ở `MainActivity` |
| Màn chính Tổng quan (lời chào, Tài sản ròng + % tháng, ô Ví chọn ví, Chi tiêu tháng donut, Ngân sách đã dùng, danh sách giao dịch + sắp xếp/lọc, nút lên đầu trang) | `ui/feature/home/HomeHeader.kt`, `HomeMonthCards.kt`, `HomeScreen.kt`, `HomeFilterDialog.kt`, `HomeViewModel.kt`, `HomeDashboardViewModel.kt`; số liệu `domain/finance/HomeDashboard.kt`, `WalletSelection.kt`, `TransactionFilter.kt`; danh sách giao dịch vẫn ở `HomeScreen.kt`/`HomeViewModel.kt` |
| Thành phần dùng chung (thẻ, chip, top bar, dòng giao dịch) | `…/ui/components/` — `Cards.kt` (`SectionCard`, `ChoiceChips`), `CommonUi.kt` (`BackTopBar`…), `TransactionRow.kt`, `SpeechInput.kt`, `Messages.kt` (lỗi → câu tiếng Việt) |
| Thanh tab dưới, thêm/bớt màn hình, ẩn theo Feature Flag | `…/ui/navigation/MainNavigation.kt` (`Routes`, `MainViewModel.features`, `mainGraph`) · `AppRoot.kt` (onboarding vs app chính) · tab Cài đặt: `…/ui/feature/more/` |
| Tab Ví (Tổng quan) / Ví, Tiết Kiệm / Sổ Nợ (trong tab Cài đặt) / Thêm giao dịch | `…/ui/feature/home`, `wallet`, `debt`, `addtx` |
| Thanh tab dưới (Tổng quan · Báo cáo · + · Đầu tư · Cài đặt) | `ui/navigation/BottomTabBar.kt`, `MainNavigation.kt` |
| Màu/kiểu chữ toàn app (mẫu `giao dien/`) | `ui/theme/Theme.kt` |
| Thẻ Sổ Nợ (tổng, từng đối tượng) | `ui/feature/debt/DebtPersonCard.kt` |
| Xoá một người khỏi Sổ Nợ (+ Hoàn tác) | `…/domain/usecase/DeletePersonDebtUseCase.kt` · `DebtBookViewModel.delete/undoDelete` · nút ở `DebtPersonCard.kt`, hộp xác nhận + snackbar ở `DebtBookScreen.kt` |
| Rút tiết kiệm (một phần / rút hết, lãi trước hạn 1%/năm, D101) | `domain/usecase/WithdrawSavingUseCase.kt`, `domain/finance/SavingMaturity.kt` (`withdrawalInterest`) · `ui/feature/wallet/WithdrawSavingDialog.kt` |
| Tất toán / gửi tiếp sổ khi đáo hạn, nhắc đáo hạn | `…/domain/finance/SavingMaturity.kt` · `…/domain/usecase/SettleSavingUseCase.kt` · `…/ui/feature/wallet/SettleSavingDialog.kt` (mở từ `AccountsScreen`) · thẻ nhắc `HomeScreen.MaturedSavingsCard` · thông báo `…/service/workers/SavingMaturityWorker.kt`, `…/service/SavingNotifications.kt` (lịch: `SmartFinanceApp.kt`) |
| Bán tài sản, crypto mua/bán qua USDT, bán USDT về ví | `…/domain/finance/InvestmentTrading.kt` · `…/domain/usecase/TradeInvestmentUseCase.kt` · ghi nguyên khối `InvestmentRepository.applyTrade` · UI `…/ui/feature/invest/SellInvestmentDialog.kt`, xoá có/không hoàn tiền về ví `DeleteInvestmentDialog.kt` (`TradeInvestmentUseCase.delete`), `InvestmentEditorDialog.kt` (trừ USDT), `InvestViewModel.sell/buyWithUsdt` |
| Ngân Sách / Báo Cáo (biểu đồ Canvas) | `…/ui/feature/budget`, `report` (`ReportScreen.kt` chia Theo tháng/Theo năm, `MonthReportCharts.kt`, biểu đồ Thu – Chi cột/đường + tỷ lệ tiết kiệm `IncomeExpenseChart.kt` (vạch trục tung `ui/components/ChartAxis.kt`) + số liệu `domain/finance/FlowTimeline.kt`; màu thanh ngân sách `BudgetUsage.kt`; lớp Đầu tư trong lịch sử tài sản ròng `InvestmentHistory.kt`, dùng số chốt cuối tháng nếu có) · logic `…/domain/finance/BudgetCalculator.kt`, `ReportCalculator.kt`, `TrendCalculator.kt`, `MonthReportCalculator.kt` (báo cáo tháng) |
| Khoá mã PIN, tự khoá khi rời app | `…/domain/security/AppLock.kt` (luật, interface) · `…/core/security/PinHasher.kt` · `…/data/security/AppLockRepositoryImpl.kt` · UI `…/ui/feature/lock/` (`LockScreen`, `SecurityScreen`, `PinPad`, vân tay: `BiometricUnlock.kt`) · gắn vào `…/ui/MainActivity.kt` (là `FragmentActivity` vì BiometricPrompt) |
| Đăng ký / đăng nhập / đăng xuất tài khoản app, tách dữ liệu theo tài khoản (D99) | luật `…/domain/auth/Auth.kt` (`AccountPolicy`, `AuthRepository`) · `…/data/auth/AuthRepositoryImpl.kt` · danh sách tài khoản + phiên `…/core/session/AccountRegistry.kt` (`SessionStorage.current`), tên tệp riêng `…/core/session/StorageNames.kt` · cấp CSDL/DataStore/kho khoá theo phiên `…/di/DataModule.kt` · UI `…/ui/feature/auth/`, nút Đăng xuất `…/ui/feature/more/AppAccountCard.kt` + `LogoutViewModel.kt`, `…/domain/usecase/LogoutUseCase.kt` · chặn khi chưa đăng nhập: `MainActivity`, `SmartFinanceApp`, `BankNotificationListenerService` |
| Đăng nhập / đổi tài khoản / ngắt kết nối Google | `…/ui/components/DriveAuthorization.kt` (trình chọn tài khoản + xin quyền, lời nhắn lỗi) · `…/core/google/DriveConfig.kt` · SHA-1 của APK: `…/core/google/AppSigning.kt` · `…/domain/usecase/GoogleAccountUseCases.kt` · thẻ tài khoản ở `…/ui/feature/more/MoreScreen.kt` |
| Đầu Tư (danh mục, donut phân bổ) | `…/ui/feature/invest` · `…/domain/finance/Portfolio.kt` (`averagePrice` = giá mua bình quân) · `…/domain/usecase/InvestmentUseCases.kt` (`SaveInvestmentUseCase` gộp mã trùng) · `…/data/repository/InvestmentRepositoryImpl.kt` · chốt giá trị đầu tư cuối tháng (D87): `RecordInvestmentSnapshotUseCase` (InvestmentUseCases.kt), `…/service/InvestmentSnapshotRecorder.kt` (khi app chạy) + `MarketPriceWorker` (chạy ngầm), lưu `…/data/repository/InvestmentSnapshotRepositoryImpl.kt` → bảng `investment_snapshots` |
| Giá chứng khoán/crypto tự cập nhật | `…/domain/market/MarketPrices.kt` (mã, use case làm mới) · `…/data/market/MarketPriceRepositoryImpl.kt` (VPS, VNDirect, CoinGecko + parser) · `…/service/workers/MarketPriceWorker.kt` · lịch: `SmartFinanceApp.kt` |
| Gợi ý thông minh (AI): danh mục cha–con + ngân sách (D100) | UI `…/ui/feature/suggest/` (`SmartAdviceScreen`, `SmartAdviceViewModel`; lối vào tab Cài đặt › Công cụ và nút trên màn Ngân sách) · số liệu đầu vào `…/domain/finance/AdviceStats.kt` · kiểm tra/kẹp đề xuất + luật ngân sách offline `…/domain/finance/AdviceReview.kt` · mô hình `…/domain/ai/advice/` (`AdviceModels.kt`, che PII `AdviceMasking.kt`) · `AiOrchestrator.advise` · prompt/schema `…/data/ai/providers/AdvicePrompts.kt` · luật danh mục offline `…/data/ai/heuristic/HeuristicAdvisor.kt` · use case `…/domain/usecase/SmartAdviceUseCases.kt` (tạo gợi ý, thêm danh mục + chuyển giao dịch qua `TransactionRepository.recategorize`) · cờ `AppFeature.SMART_SUGGESTIONS` |
| Tự do Tài chính (FIRE): tiến độ, dự phóng, kịch bản | `…/ui/feature/fire` (`FireScreen`, `FireComponents`, `FireProjectionChart`) · `…/domain/finance/FireCalculator.kt` (`FireScenario`) |
| Biểu đồ Tài sản ròng (lớp theo tháng, theo từng ví, cơ cấu, sức khoẻ tài chính) | `…/ui/feature/networth` · `…/domain/finance/NetWorthBreakdown.kt` · `…/domain/finance/WalletHistory.kt` |
| Ẩn số liệu khi đăng xuất (hồ sơ hiển thị) | `…/domain/usecase/ObserveVisibleProfileUseCase.kt` · `…/data/preferences/AppSettingsStore.kt` |
| Logo / icon launcher | `app/src/main/res/drawable/ic_launcher_*.xml` · `res/mipmap-anydpi-v26/` · bản xem `docs/brand/logo.svg` |
| Thống kê Thu – Chi (bảng mốc, kỷ lục, nguồn thu, biểu đồ tròn cơ cấu chi/thu nhập + so sánh các mốc từ đầu đến nay) | `…/ui/feature/report/StatsScreen.kt`, `StatsViewModel.kt`, `ExpensePieCharts.kt` · `…/domain/finance/IncomeExpenseStats.kt`, `ExpenseBreakdown.kt` |
| Chạm lát biểu đồ tròn → danh sách giao dịch | xác định lát: `…/ui/components/PieHitTest.kt` · hộp: `…/ui/components/SliceTransactionsDialog.kt` · lọc: `ExpenseBreakdown.transactionsOf`, `HomeDashboard.sliceTransactions` · mở từ `StatsViewModel.openShare`, `HomeDashboardViewModel.openSlice` |
| Hiệu chỉnh số dư ví/tiết kiệm/số nợ | `…/domain/usecase/AdjustBalanceUseCase.kt` · hộp `…/ui/components/AdjustBalanceDialog.kt` · gọi từ `AccountsViewModel.adjust`, `DebtBookViewModel.adjust` |
| Nhập nhanh bằng câu / giọng nói, tự phân loại | `…/ui/feature/home/AiQuickEntryBar.kt` · `…/domain/usecase/AiUseCases.kt` · `…/data/ai/heuristic/` |
| Cài đặt AI (key, model, Base URL) | `…/ui/feature/aisettings` · `…/data/ai/AiSettingsStore.kt` · model mặc định: `…/domain/ai/AiModels.kt` |
| Gọi Gemini / Claude (prompt, schema, phiên bản API) | `…/data/ai/providers/GeminiAiProvider.kt`, `ClaudeAiProvider.kt`, `CloudPrompts.kt`, `AdvicePrompts.kt`, `JsonSchema.kt` · thử lại khi quá tải 5xx + lùi về model nhanh: `…/data/ai/OverloadRetry.kt` · HTTP: `…/data/ai/AiHttp.kt` |
| Chuỗi fallback AI, cooldown 429, che PII | `…/domain/ai/AiOrchestrator.kt` (điểm chặn PII duy nhất) |
| Đọc thông báo ngân hàng, thêm ngân hàng mới | `…/data/bank/BuiltInBankRules.kt` (luật regex; `GENERIC` = mẫu chung, D96), `RuleBasedParser.kt`, `ParserCatalog.kt` (app chat bị loại), `BankParserRegistry.kt` · service: `…/service/BankNotificationListenerService.kt` (giờ gốc `BankText.eventTime`, D97; tách tin trong thông báo gộp `…/service/NotificationSegments.kt`, D104) · chẩn đoán: `…/service/CaptureDiagnostics.kt`, `…/ui/feature/capture/CaptureDiagnosticsSection.kt` |
| OCR ảnh chụp màn hình chuyển khoản | `…/data/ocr/ReceiptTextParser.kt` (thuần Kotlin), `ScreenshotReceiptScanner.kt` |
| Hàng đợi PENDING_NOTE, nhắc 21:30, worker | `…/service/workers/`, `…/service/CaptureScheduler.kt`, `…/ui/feature/review` |
| Quét ảnh biên lai (tự động + tay hôm nay/7 ngày), nút giữa Thêm/Quét ảnh/Ghi âm (D107) | thư mục ảnh `…/data/ocr/ReceiptFolders.kt` · OCR `…/data/ocr/ScreenshotReceiptScanner.kt`, `ReceiptTextParser.kt` · chạy lượt quét `…/service/ReceiptScanRunner.kt` (worker `…/service/workers/ScreenshotScanWorker.kt`) · chống trùng OCR `DedupChecker.OCR_WINDOW_MILLIS`, `CaptureTransactionUseCase.isDuplicate` (so nội dung `…/domain/finance/TransferContent.kt`, D108) · UI `…/ui/feature/quickaction/` (`QuickActionFab`, `QuickActionHost`, `ReceiptScanViewModel`, `ReceiptScanDialogs`, `QuickActions`), gắn vào `BottomTabBar(center)` ở `MainNavigation` |
| Cảnh báo mất quyền đọc thông báo + chấm trên icon (D106) | quyết định `…/service/AccessAlertPolicy.kt` · kiểm tra `…/service/NotificationAccessMonitor.kt` · thông báo `…/service/AccessLossNotifications.kt` · worker `…/service/workers/NotificationAccessWatchWorker.kt`, lịch `CaptureScheduler.scheduleAccessWatch`/`checkAccessSoon` · gọi từ `BankNotificationListenerService`, `CaptureCoordinator.apply` · quyền `CapturePermissions.hasNotificationAccess` | · trình đọc dừng mà quyền còn ⇒ tự gọi lại `…/service/ListenerReconnector.kt` (D110)
| Hướng dẫn sử dụng + giọng đọc tiếng Việt (D111) | nội dung `…/domain/guide/UserGuide.kt` (sửa chữ ở đây, tên nút phải khớp app) · lời đọc `GuideNarration.kt` (đổi 45k/%/AI sang cách đọc) · UI `…/ui/feature/guide/` (`GuideScreen`, `GuideListenCard`, bộ đọc `VietnameseSpeaker`) · lối vào `MoreScreen` nhóm Trợ giúp, route `Routes.GUIDE` · test `GuideNarrationTest` |
| Chống trùng giao dịch | `…/domain/finance/DedupChecker.kt` |
| Đồng bộ giao dịch lên Google Sheets (Webhook Apps Script, D105) | hàng đợi `…/data/local/entity/SheetSyncEntity.kt`, `dao/SheetSyncDao.kt` · `…/data/sheets/` (`SheetRowFactory` id chống trùng + dựng dòng, `SheetWebhookProtocol` JSON, `SheetWebhookStore` URL/mã trong Keystore, `SheetSyncRepository` gửi lô) · `…/service/workers/SyncTransactionWorker.kt`, lịch `CaptureScheduler.enqueueSheetSync` · xếp hàng ở `BankNotificationListenerService.queueForSheet` · UI `…/ui/feature/capture/SheetSyncSection.kt`, `SheetSyncViewModel.kt` · mã server `tools/google-apps-script/Code.gs` + `README.md` |
| Nhập/Xuất Excel 11 cột | `…/data/excel/` (`RecordRowMapper.kt` = ánh xạ cột) — **không đổi tên cột** |
| Google Drive, sao lưu .zip | `…/data/backup/`, `…/ui/feature/data` · tự đồng bộ 15 phút sau giao dịch mới (D109): `…/service/DriveAutoSync.kt` (+ `DriveSyncQueue`), `…/service/workers/DriveSyncWorker.kt`, dấu thay đổi `TransactionDao.observeStamp` · sheet phụ Tài Khoản/Đầu Tư trong Excel/Drive (D98): `…/data/excel/HoldingsSheets.kt`, `HoldingsRestorer.kt` (gọi từ `ExcelImporter`), xuất ở `ExcelRepositoryImpl.kt` (`ExcelExporter`) · sheet phụ Danh Mục (cây cha–con)/Ngân Sách (D113): `…/data/excel/PlanSheets.kt`, `PlanRestorer.kt` |
| Kiểm tra phiên bản mới (GitHub) | `…/ui/feature/update` · `…/domain/update/AppUpdate.kt` · `…/data/update/GitHubUpdateRepository.kt` |
| Bật/tắt tính năng | `…/domain/model/Enums.kt` (`AppFeature`) · `…/ui/feature/settings/SettingsScreen.kt` (`TOGGLES`) |
| Bảng, cột DB, DAO | `…/data/local/AppDatabase.kt`, `entity/`, `dao/`, `AppMigrations.kt` · schema JSON `app/schemas/` |
| Hilt (gắn interface ↔ impl) | `…/di/DataModule.kt`, `AiModule.kt`, `CaptureModule.kt` |
| Khoá bí mật, che PII, log | `…/core/security/SecureKeyStore.kt`, `PiiMasker.kt` · `…/core/logging/AppLogger.kt` |
| Tiền: định dạng / đọc "45k", "3tr" / phần trăm | `…/core/common/Money.kt` |
| Ô nhập tiền + chip gợi ý (15 → 15k/1,5tr…) | `…/ui/components/MoneyField.kt` · `Money.quickAmounts` |
| Ảnh đính kèm giao dịch | `…/data/attachment/` (copy/thu nhỏ, repo) · `…/core/files/AttachmentFiles.kt` · `entity/AttachmentEntity.kt`, `dao/AttachmentDao.kt` · UI `…/ui/feature/addtx/AttachmentSection.kt`, `…/ui/components/AttachmentImages.kt` |
| Đổi tên / xoá ví, gửi tiết kiệm từ ví | `…/domain/usecase/ManageAccountUseCases.kt`, `SavingDepositUseCase.kt` · `…/ui/feature/wallet/AccountDialogs.kt`, `AccountsScreen.kt` |
| Thẻ sổ tiết kiệm (gốc/lãi, nút Rút + Tùy chọn), sửa lãi suất / kỳ hạn / ngày gửi | `…/ui/feature/wallet/SavingCard.kt`, `SavingOptionsDialog.kt`, `EditSavingTermsDialog.kt` · `…/domain/usecase/UpdateSavingTermsUseCase.kt`, `…/domain/finance/SavingMaturity.kt` (`interestPreview`, `formatRate`) |
| Mua đầu tư trừ tiền ví | `…/domain/usecase/BuyInvestmentUseCase.kt` · `…/ui/feature/invest/InvestmentEditorDialog.kt` |
| Migration v3→v4 (tiết kiệm về tài khoản) | `…/data/local/Migration3To4.kt`, `…/domain/finance/SavingUnification.kt` |
| Quyền, service, backup của Android | `app/src/main/AndroidManifest.xml`, `res/xml/data_extraction_rules.xml` |
| Phiên bản, ký APK, thư viện | `app/build.gradle.kts`, `gradle/libs.versions.toml`, `gradle.properties` |

## 2. Công thức làm nhanh

### Thêm một màn hình mới
1. `…/ui/feature/<ten>/<Ten>ViewModel.kt` (`@HiltViewModel`, `StateFlow<UiState>`, `viewModelScope.launch(CoroutineExceptionHandler)`), `<Ten>Screen.kt` (`Scaffold` + `BackTopBar`).
2. Logic tính toán đặt ở `…/domain/finance/` (Kotlin thuần) + unit test; đọc/ghi qua use case trong `…/domain/usecase/`.
3. Thêm route trong `Routes` + `composable(...)` trong `mainGraph` (`MainNavigation.kt`), thêm lối vào (tab Cài đặt: `MoreScreen`/`MoreActions`; màn Tuỳ chỉnh: `SettingsScreen`).

### Thêm một Feature Flag
1. Thêm hằng vào `AppFeature` (`Enums.kt`) với `defaultEnabled`.
2. Thêm dòng vào `TOGGLES` trong `SettingsScreen.kt`.
3. Dùng `features.on(AppFeature.X)` trong `MainNavigation.kt` để ẩn/hiện lối vào. Không cần Migration (lưu TEXT).

### Thêm cột / bảng Room
1. Sửa/thêm `entity/` (bảng mới phải có `profileId` + FK CASCADE + `Index("profileId")`), DAO, thêm vào `@Database(entities)`.
2. Tăng `AppDatabase.VERSION`; thêm `AutoMigration(from, to)` (thêm bảng/cột có default) hoặc `Migration` viết tay trong `AppMigrations.kt` (đổi tên/xoá).
3. Build để sinh `app/schemas/.../<version>.json` (commit file này).
4. Thêm ca test vào `app/src/androidTest/java/vn/smartfinance/data/local/MigrationTest.kt` và chạy (mục 4).

### Thêm ngân hàng / mẫu thông báo
- Thêm `BankRule` trong `BuiltInBankRules.kt` (gói app, regex số tiền/số dư/nội dung) + ca test trong `app/src/test/.../data/bank/`. Không log nội dung thông báo.

### Thêm / đổi nguồn giá thị trường
1. Thêm hàm `parseXxx(body): Map<mã, giá VND>` trong `companion` của `MarketPriceRepositoryImpl` (không ném exception, giá theo đồng) + test JSON mẫu trong `MarketPriceParsersTest`.
2. Gọi qua `AiHttp.get` (chỉ HTTPS) trong `stockPrices`/`cryptoPrices` như nguồn dự phòng; chỉ gửi mã. Crypto mới: thêm vào `MarketSymbols.KNOWN_CRYPTO`.
3. Ghi quyết định vào PROGRESS (D42 là mốc). Giá vàng: thêm lớp tài sản vào `AssetClass.hasAutoPrice` + nhánh trong `RefreshMarketPricesUseCase`.

### Chỉnh Gợi ý thông minh (D100)
Số tháng tính trung bình, số ghi chú mẫu: hằng đầu `AdviceStats`. Giới hạn số gợi ý, khoảng kẹp hạn mức (50–150% mức chi TB), làm tròn 10.000 đ, luật offline (nhóm ≥ 100k, giảm 10%): hằng đầu `AdviceReview`. Lời dặn cho AI: `AdvicePrompts.SYSTEM`. Sửa xong chạy `AdviceStatsTest`, `AdviceReviewTest`, `AdvicePromptsTest`, `HeuristicAdvisorTest`.

### Thêm / đổi nhà cung cấp AI hoặc model
- Model mặc định: `AiModels.kt`. Provider mới: lớp implement `AiProvider` trong `…/data/ai/providers/`, `@IntoSet` trong `AiModule.kt`, thêm `AiProviderId`. Dữ liệu ra cloud phải đi qua `AiOrchestrator` (đã che PII).

### Đổi giao diện tổng thể
- Màu: `Theme.kt` (`DarkColors`/`LightColors`). Chữ trên nền `primary` dùng `MaterialTheme.colorScheme.onPrimary` (màu chính sáng ⇒ chữ tối), không viết cứng `Color.White`. Thẻ Tài sản ròng viền xanh; thẻ khác dùng `SectionCard` phẳng có viền.
- Biểu đồ vẽ tay bằng Canvas (`report/*Chart.kt`, `invest/AllocationDonut.kt`, `fire/FireProjectionChart.kt`); không thêm thư viện biểu đồ (D33).

### Phát hành bản mới cho người thân
- Xem `BUILD_APK.md` (tăng `versionCode` + `versionName`, `assembleRelease`, tạo GitHub Release đính kèm APK, tag `v<versionName>`).

## 3. Checklist bảo mật khi sửa code
- Dữ liệu mới lưu trên máy phải theo tài khoản: tệp/thư mục lấy tên từ `ActiveSession.storage` (D99), không viết cứng tên tệp.
- Không log API key, STK/số thẻ, số dư, số tiền gốc, tên thật, nội dung thông báo — chỉ dùng `AppLogger.w(tag, event)`.
- Dữ liệu lên cloud AI: chỉ qua `AiOrchestrator` (che bằng `PiiMasker`). Không gửi giao dịch thô.
- Key/token: `SecureKeyStore`; không đưa vào `BuildConfig`, `gradle.properties` hay git.
- URL ra ngoài chỉ HTTPS (`AiHttp` chặn http, không theo redirect HTTPS→HTTP; yêu cầu có header key không theo redirect — header key mới phải thêm vào `AiHttp.SECRET_HEADERS`). Link tải cập nhật chỉ nhận `https://github.com/`.
- IO/mạng trả `AppResult`, không để exception thoát tầng `data`; không `!!`, không `GlobalScope`.
- Cập nhật thư viện: sửa `gradle/libs.versions.toml` (chỉ bản stable), chạy đủ test + build.

## 4. Lệnh hay dùng (Windows, chạy ở thư mục gốc dự án)
```powershell
.\gradlew.bat testDebugUnitTest          # unit test (bắt buộc PASS)
.\gradlew.bat assembleDebug              # APK debug: app\build\outputs\apk\debug\app-debug.apk
.\gradlew.bat assembleRelease            # APK release đã ký (cần keystore.properties)
.\gradlew.bat installDebug installDebugAndroidTest
adb shell am instrument -w vn.smartfinance.test/androidx.test.runner.AndroidJUnitRunner   # test Migration
```
- Không dùng `connectedAndroidTest` trên máy có dữ liệu thật: lệnh đó gỡ app và xoá dữ liệu.
- Git Bash: đặt `JAVA_HOME=C:/Android/jdk-17` và `JAVA_TOOL_OPTIONS=-Djavax.net.ssl.trustStoreType=Windows-ROOT`; với `adb` thêm `MSYS_NO_PATHCONV=1`.
- Không bật Room Gradle plugin (đường dẫn dự án có dấu cách); schema xuất qua KSP arg `room.schemaLocation`.

## Công cụ
| Việc | File |
|---|---|
| Đăng ký Google Drive (SHA-1, mở trang Google Cloud) | `tools/google-drive-setup.ps1` |
| Webhook Google Sheets (dán vào Apps Script, deploy Web App) | `tools/google-apps-script/Code.gs`, `README.md` |
| Trang chủ + Chính sách quyền riêng tư (GitHub Pages, dùng cho màn đồng ý OAuth) | `github-pages/` (`index.html`, `privacy.html`) — sửa xong tải lên repo `smart-finance-privacy` |
| Thông báo lỗi chung (gồm SSL bị chặn) | `…/ui/components/Messages.kt` (`SSL_BLOCKED`) |
