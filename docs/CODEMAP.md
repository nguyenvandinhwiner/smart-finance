# CODEMAP — Bản đồ nhanh cho người/AI sửa app

> Mục đích: sửa giao diện, thêm tính năng, sửa lỗi, vá bảo mật **mà không phải đọc lại cả dự án**.
> Đọc theo thứ tự: `PROGRESS.md` (phần "Trạng thái" + "Việc tiếp theo") → tệp này → chỉ mở mục `ARCHITECTURE.md` cần thiết.
> Đường dẫn gốc mã nguồn: `app/src/main/java/vn/smartfinance/` (viết tắt `…/`). Test: `app/src/test/java/vn/smartfinance/`.

## 1. Tìm file theo việc cần làm

| Việc | Mở các file này |
|---|---|
| Đổi màu, phông, giao diện sáng/tối | `…/ui/theme/Theme.kt` (màu thương hiệu `Emerald`, `IncomeColor`, `ExpenseColor`, `WarningColor`) |
| Thành phần dùng chung (thẻ, chip, top bar, dòng giao dịch) | `…/ui/components/` — `Cards.kt` (`SectionCard`, `ChoiceChips`), `CommonUi.kt` (`BackTopBar`…), `TransactionRow.kt`, `SpeechInput.kt`, `Messages.kt` (lỗi → câu tiếng Việt) |
| Thanh tab dưới, thêm/bớt màn hình, ẩn theo Feature Flag | `…/ui/navigation/MainNavigation.kt` (`Routes`, `MainViewModel.features`, `mainGraph`) · `AppRoot.kt` (onboarding vs app chính) |
| Tab Tổng quan / Ví / Sổ Nợ / Thêm giao dịch | `…/ui/feature/home`, `wallet`, `debt`, `addtx` |
| Ngân Sách / Báo Cáo (biểu đồ Canvas) | `…/ui/feature/budget`, `report` · logic `…/domain/finance/BudgetCalculator.kt`, `ReportCalculator.kt`, `TrendCalculator.kt` |
| Đầu Tư (danh mục, donut phân bổ) | `…/ui/feature/invest` · `…/domain/finance/Portfolio.kt` · `…/domain/usecase/InvestmentUseCases.kt` · `…/data/repository/InvestmentRepositoryImpl.kt` |
| Tự do Tài chính (FIRE) | `…/ui/feature/fire` · `…/domain/finance/FireCalculator.kt` |
| Hỏi đáp AI | `…/ui/feature/aichat` · `…/domain/usecase/ChatUseCases.kt` · `…/domain/ai/chat/` (parser offline, `FinanceQueryEngine`) · `…/data/ai/providers/ChatPrompts.kt` |
| Nhập nhanh bằng câu / giọng nói, tự phân loại | `…/ui/feature/home/AiQuickEntryBar.kt` · `…/domain/usecase/AiUseCases.kt` · `…/data/ai/heuristic/` |
| Cài đặt AI (key, model, Base URL) | `…/ui/feature/aisettings` · `…/data/ai/AiSettingsStore.kt` · model mặc định: `…/domain/ai/AiModels.kt` |
| Gọi Gemini / Claude (prompt, schema, phiên bản API) | `…/data/ai/providers/GeminiAiProvider.kt`, `ClaudeAiProvider.kt`, `CloudPrompts.kt`, `ChatPrompts.kt`, `JsonSchema.kt` · HTTP: `…/data/ai/AiHttp.kt` |
| Chuỗi fallback AI, cooldown 429, che PII | `…/domain/ai/AiOrchestrator.kt` (điểm chặn PII duy nhất) |
| Đọc thông báo ngân hàng, thêm ngân hàng mới | `…/data/bank/BuiltInBankRules.kt` (luật regex), `RuleBasedParser.kt`, `BankParserRegistry.kt` · service: `…/service/BankNotificationListenerService.kt` |
| OCR ảnh chụp màn hình chuyển khoản | `…/data/ocr/ReceiptTextParser.kt` (thuần Kotlin), `ScreenshotReceiptScanner.kt` |
| Hàng đợi PENDING_NOTE, nhắc 21:30, worker | `…/service/workers/`, `…/service/CaptureScheduler.kt`, `…/ui/feature/review` |
| Chống trùng giao dịch | `…/domain/finance/DedupChecker.kt` |
| Nhập/Xuất Excel 11 cột | `…/data/excel/` (`RecordRowMapper.kt` = ánh xạ cột) — **không đổi tên cột** |
| Google Drive, sao lưu .zip | `…/data/backup/`, `…/ui/feature/data` |
| Kiểm tra phiên bản mới (GitHub) | `…/ui/feature/update` · `…/domain/update/AppUpdate.kt` · `…/data/update/GitHubUpdateRepository.kt` |
| Bật/tắt tính năng | `…/domain/model/Enums.kt` (`AppFeature`) · `…/ui/feature/settings/SettingsScreen.kt` (`TOGGLES`) |
| Bảng, cột DB, DAO | `…/data/local/AppDatabase.kt`, `entity/`, `dao/`, `AppMigrations.kt` · schema JSON `app/schemas/` |
| Hilt (gắn interface ↔ impl) | `…/di/DataModule.kt`, `AiModule.kt`, `CaptureModule.kt` |
| Khoá bí mật, che PII, log | `…/core/security/SecureKeyStore.kt`, `PiiMasker.kt` · `…/core/logging/AppLogger.kt` |
| Tiền: định dạng / đọc "45k", "3tr" / phần trăm | `…/core/common/Money.kt` |
| Quyền, service, backup của Android | `app/src/main/AndroidManifest.xml`, `res/xml/data_extraction_rules.xml` |
| Phiên bản, ký APK, thư viện | `app/build.gradle.kts`, `gradle/libs.versions.toml`, `gradle.properties` |

## 2. Công thức làm nhanh

### Thêm một màn hình mới
1. `…/ui/feature/<ten>/<Ten>ViewModel.kt` (`@HiltViewModel`, `StateFlow<UiState>`, `viewModelScope.launch(CoroutineExceptionHandler)`), `<Ten>Screen.kt` (`Scaffold` + `BackTopBar`).
2. Logic tính toán đặt ở `…/domain/finance/` (Kotlin thuần) + unit test; đọc/ghi qua use case trong `…/domain/usecase/`.
3. Thêm route trong `Routes` + `composable(...)` trong `mainGraph` (`MainNavigation.kt`), thêm lối vào (tab Khác: `MoreScreen`/`MoreActions`; Cài Đặt: `SettingsScreen`).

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

### Thêm loại câu hỏi cho Hỏi đáp AI
- `ChatMetric` (+ `ChatPrompts.PLAN_SCHEMA` tự lấy enum) → nhánh trong `FinanceQueryEngine.run` → từ khoá trong `ChatQuestionParser` → test `ChatQuestionParserTest`, `FinanceQueryEngineTest`.

### Thêm / đổi nhà cung cấp AI hoặc model
- Model mặc định: `AiModels.kt`. Provider mới: lớp implement `AiProvider` trong `…/data/ai/providers/`, `@IntoSet` trong `AiModule.kt`, thêm `AiProviderId`. Dữ liệu ra cloud phải đi qua `AiOrchestrator` (đã che PII).

### Đổi giao diện tổng thể
- Màu: `Theme.kt` (`DarkColors`/`LightColors`). Giữ tương phản: nút màu `primary` dùng chữ `Color.White`.
- Biểu đồ vẽ tay bằng Canvas (`report/*Chart.kt`, `invest/AllocationDonut.kt`, `fire/FireProjectionChart.kt`); không thêm thư viện biểu đồ (D33).

### Phát hành bản mới cho người thân
- Xem `BUILD_APK.md` (tăng `versionCode` + `versionName`, `assembleRelease`, tạo GitHub Release đính kèm APK, tag `v<versionName>`).

## 3. Checklist bảo mật khi sửa code
- Không log API key, STK/số thẻ, số dư, số tiền gốc, tên thật, nội dung thông báo — chỉ dùng `AppLogger.w(tag, event)`.
- Dữ liệu lên cloud AI: chỉ qua `AiOrchestrator` (che bằng `PiiMasker`). Không gửi giao dịch thô.
- Key/token: `SecureKeyStore`; không đưa vào `BuildConfig`, `gradle.properties` hay git.
- URL ra ngoài chỉ HTTPS (`AiHttp` chặn http). Link tải cập nhật chỉ nhận `https://github.com/`.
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
