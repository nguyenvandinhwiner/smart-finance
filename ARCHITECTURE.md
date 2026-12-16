# KIẾN TRÚC ỨNG DỤNG SMART FINANCE (ANDROID)

## 1. Nền tảng kỹ thuật
| Hạng mục | Lựa chọn |
|---|---|
| Ngôn ngữ / UI | Kotlin, Jetpack Compose (Material 3) |
| Kiến trúc | MVVM + Clean Architecture (ui → domain → data) |
| DI | Hilt |
| CSDL | Room (`exportSchema = true`, schema tại `app/schemas/`) |
| Chạy ngầm | WorkManager, `NotificationListenerService` |
| Bảo mật khoá | Android Keystore (AES-GCM) qua `SecureKeyStore` |
| OCR | ML Kit Text Recognition (on-device) |
| Excel | Bộ đọc/ghi OOXML tối giản tự viết (Zip + SAX), không phụ thuộc ngoài (D6) |
| Google Drive | `AuthorizationClient` (play-services-auth) + Drive REST v3 qua OkHttp, scope `drive.file` (D7) |
| Build | AGP 8.7.3, Gradle 8.11.1, Kotlin 2.0.21 + KSP, JDK 17 |
| minSdk / compile / target | 26 / 35 / 35 (chạy tốt trên Android 16; nâng target 36 khi nâng AGP) |

## 2. Cấu trúc gói (package structure)
Gói gốc: `vn.smartfinance` (đổi được ở Bước 1). Một module `:app`, chia theo tầng rồi theo tính năng; chỉ tách Gradle module khi build chậm thật sự.

```
vn.smartfinance
├── core/                      # Dùng chung, không chứa nghiệp vụ
│   ├── common/                # AppResult, AppError, Money (định dạng/đọc VND) [Bước 1–3 ✓]
│   ├── security/              # SecureKeyStore (Keystore AES-GCM), PiiMasker + MaskedText [Bước 5 ✓]
│   └── logging/               # AppLogger (chỉ debug, chỉ ghi tên lớp lỗi) [Bước 4 ✓]
├── domain/                    # Kotlin thuần, không phụ thuộc Android
│   ├── model/                 # Enums (AccountType, CategoryKind, AppFeature…), Models [✓]
│   ├── ai/                    # AiProvider, AiOrchestrator (fallback + che PII), AiModels, AiEntryResolver [Bước 5 ✓]
│   │   └── chat/              # ChatModels (ChatQuery/ChatPeriod/ChatFacts), ChatQuestionParser (offline), FinanceQueryEngine [Bước 7 ✓]
│   ├── update/                # AppVersion (so sánh phiên bản), UpdateRepository, CheckForUpdateUseCase [Bước 7 ✓]
│   ├── finance/               # NetWorthCalculator, DedupChecker, DebtBookBuilder, TransactionFilters, NoteSuggester, GenericNoteDetector [✓]
│   │                          # BudgetCalculator (tiến độ cha/con + nhịp ngày), ReportCalculator (dự báo năm, lịch nhiệt), TrendCalculator (Thu–Chi, xu hướng danh mục, lịch sử Tài Sản Ròng) [Bước 6 ✓]
│   │                          # PortfolioCalculator (giá trị tài sản, lãi tiết kiệm, phân bổ), FireCalculator (baseline, FI Number, dự phóng) [Bước 7 ✓]
│   ├── repository/            # Interface repository                      [✓]
│   └── usecase/               # CalculateNetWorth, SaveTransaction, RecordDebtRepayment, CaptureTransaction, … [✓]
├── data/
│   ├── local/                 # AppDatabase, AppMigrations, DbCall, EntityMappers, entity/, dao/ [✓]
│   ├── preferences/           # ActiveProfileStore (DataStore)            [✓]
│   ├── seed/                  # CategoryCatalog(Parser), CategorySeeder   [✓]
│   ├── excel/                 # XlsxReader/Writer, RecordRowMapper, ExcelImporter/Exporter [Bước 2 ✓]
│   ├── backup/                # DriveRestClient, DriveRotation, CloudSync, BackupArchive (.zip) [Bước 2 ✓]
│   ├── io/                    # ioCall (exception → AppResult), DocumentStreams (SAF)          [Bước 2 ✓]
│   ├── bank/                  # BankNotificationParser, BankRule, RuleBasedParser, BuiltInBankRules, ParserCatalog, BankParserRegistry [Bước 4 ✓]
│   ├── ocr/                   # ReceiptTextParser (thuần Kotlin), ScreenshotReceiptScanner (MediaStore + ML Kit) [Bước 4 ✓]
│   ├── ai/                    # AiHttp, AiSettingsStore, heuristic/ (offline), providers/ (Local, Gemini, Claude, JsonSchema, CloudPrompts, ChatPrompts) [Bước 5, 7 ✓]
│   ├── update/                # GitHubUpdateRepository (GitHub Releases API + kho lưu DataStore) [Bước 7 ✓]
│   └── repository/            # Impl các interface của domain
├── service/                   # BankNotificationListenerService, CaptureCoordinator, CaptureScheduler, CaptureNotifications,
│                              # workers/ (PendingNoteReminder 21:30, ScreenshotScan, BankRulesSync) [Bước 4 ✓]
├── di/                        # Hilt modules
└── ui/
    ├── theme/  navigation/ (AppRoot, MainNavigation)  components/
    └── feature/               # onboarding, home, wallet (Ví + Tiết Kiệm), debt, addtx, settings, data, more [✓]
                               # capture (Thiết lập + hướng dẫn quyền), review (Duyệt thẻ PENDING_NOTE) [Bước 4 ✓]
                               # aisettings (chọn provider, key, Base URL, Test API), home/AiQuickEntryBar (nhập câu/giọng nói) [Bước 5 ✓]
                               # budget (thanh tiến độ + mũi tên ngày), report (4 biểu đồ Compose Canvas) [Bước 6 ✓]
                               # invest (danh mục + donut phân bổ), fire (FI Number + dự phóng + slider), aichat (Hỏi đáp), update (kiểm tra phiên bản) [Bước 7 ✓]
                               # components/: BackTopBar, SectionCard, ChoiceChips, rememberSpeechInput, Messages (AppError → câu tiếng Việt)
                               # mỗi feature: XxxScreen.kt + XxxViewModel.kt + XxxUiState.kt
```

Quy tắc phụ thuộc: `ui → domain ← data`; `core` được mọi tầng dùng; `domain` không import `android.*`.

## 3. Ánh xạ `finance_assist_records.xlsx` (định dạng chuẩn, giữ nguyên)
Khảo sát tệp mẫu: 1 sheet `Sheet1`, 996 dòng dữ liệu (10/2023 → 12/2026), ô kiểu inline string, số tiền kiểu số.

| # | Cột Excel | Kiểu | Ý nghĩa | Ánh xạ Room |
|---|---|---|---|---|
| A | `Thời Gian` | text `yyyy-MM-dd HH:mm:ss` | Thời điểm giao dịch (giờ VN) | `timestamp` (epoch millis) |
| B | `Số Tiền` | số, có dấu | Âm = chi, dương = thu | `amount: Long` (giữ dấu) |
| C | `Đơn Vị Tiền` | text | Mẫu chỉ có `VND` | `currency` |
| D | `Ví` | text | Tên ví (mẫu: Tiền Thẻ, Tiền Mặt, Tiết Kiệm, Visa, Đầu Tư Mạo Hiểm) | `walletId` → `accounts` (tìm/tạo theo tên + profileId, tên là duy nhất trong hồ sơ) |
| E | `Danh Mục` | text | 30 danh mục (Ăn Uống, Cho Vay, Thu Nợ, Lương, Điều Chỉnh Số Dư…) | `categoryId` → `categories` (tìm theo tên ở cả nhóm cha và con) |
| F | `Không Đưa Vào Báo Cáo` | số 0/1 | 1 = loại khỏi báo cáo | `excludeFromReport: Boolean` |
| G | `Sự Kiện` | text | Sự kiện/chuyến đi (mẫu đang trống) | `event: String?` |
| H | `Ghi Chú` | text | Ghi chú tự do | `note` |
| I | `__transaction__` | text số | **ID nhóm khoản nợ**: nối các giao dịch Cho Vay ↔ Thu Nợ cùng một khoản; cũng xuất hiện ở giao dịch thường | `linkedTransactionCode: String?` |
| J | `__type__` | text | `2` xuất hiện ở giao dịch mở khoản Cho Vay; trống ở các khoản trả dần | `transactionType: String?` (giữ nguyên giá trị gốc) |
| K | `__person__` | text | Người/đối tượng liên quan khoản nợ | `personName: String?` |

**Quy tắc import/export:**
- Nhận diện cột theo **tên header**, không theo vị trí; bỏ qua cột thừa (tệp mẫu có cột `L` trống).
- **Phát hiện dòng lệch cột**: mẫu có 1 dòng (2026-12-15) bị lệch sang phải 1 ô do ghi chú chứa dấu phẩy bị tách (`__person__` = `2`, cột L = tên người). Importer phải phát hiện (cột ngoài header có dữ liệu, `__person__` là số) → gộp lại hoặc đưa vào danh sách "dòng cần xem lại", không import sai im lặng.
- Giá trị gốc của `__transaction__`/`__type__` được lưu nguyên để export trả lại y hệt (round-trip).
- Export luôn ghi đúng 11 cột theo thứ tự trên, `Thời Gian` dạng text như gốc, `Số Tiền` định dạng `#,##0`; chỉ xuất giao dịch `CONFIRMED`.
- Import tìm/tạo Ví theo tên (tên chứa "Tiết Kiệm" ⇒ SAVING), Danh Mục theo tên (ưu tiên danh mục con; danh mục lạ tạo ở cấp cha, loại đoán theo dấu số tiền). Chống trùng: xem D10.

### Đồng bộ Google Drive & sao lưu
- Tệp trên Drive: `finance_assist_records.xlsx` (mới nhất) + `finance_assist_records_backup.xlsx` (bản liền trước); thư mục mặc định `Tai chinh va dau tu/tai chinh ca nhan`. Quy trình xoay vòng: D8.
- Sao lưu toàn bộ CSDL: `.zip` gồm `manifest.json` (không nhạy cảm) + `database.enc` (AES-256-GCM, khoá PBKDF2 từ mật khẩu ≥ 8 ký tự) — D9.

## 4. Mô hình dữ liệu đa hồ sơ (`profileId`) — Room v2
Mọi bảng có `profileId` (FK → `profiles.id`, `ON DELETE CASCADE`) + index. Mọi query/UPDATE/DELETE lọc theo `profileId`; hồ sơ đang dùng lưu ở `ActiveProfileStore` (DataStore).

| Bảng | Trường chính |
|---|---|
| `profiles` | id, name, currency, purpose (`PERSONAL`/`FAMILY`/`GROUP_FUND`), createdAt |
| `accounts` | id, profileId, name (unique/hồ sơ), type (`WALLET`/`SAVING`/`DEBT_BOOK`), initialBalance, currency, interestRateBps, termMonths, maturityAt, color, icon, archived, sortOrder |
| `categories` | id, profileId, parentId (null = nhóm cha; xoá cha ⇒ xoá con), name, kind (`EXPENSE`/`INCOME`/`LEND`/`COLLECT_DEBT`/`BORROW`/`REPAY_DEBT`/`ADJUSTMENT`), color, icon, hidden, sortOrder |
| `transactions` | id, profileId, timestamp, amount, currency, walletId, categoryId, excludeFromReport, event, note, linkedTransactionCode, transactionType, personName, status (`CONFIRMED`/`PENDING_NOTE`), source (`MANUAL`/`IMPORT`/`NOTIFICATION`/`OCR`/`AI`), dedupHash (unique theo hồ sơ), createdAt, updatedAt |
| `budgets` | id, profileId, categoryId (null = tổng), limitAmount, period, startAt, rollover |
| `recurring` | id, profileId, accountId, categoryId, amount, note, unit, interval, nextRunAt, endAt, active |
| `app_feature_config` | (profileId, feature) PK, enabled — thiếu dòng ⇒ dùng `AppFeature.defaultEnabled` |
| `ai_provider_config` | (profileId, providerId) PK, modelId, enabled, priority — API key KHÔNG lưu ở DB |
| `investments` (v2) | id, profileId, assetClass (`STOCK`/`SAVING`/`GOLD`/`CRYPTO`), name, quantityMicros (số lượng × 1.000.000), unitPrice, costBasis, interestRateBps, startAt, termMonths, note, updatedAt |

- **Lịch sử phiên bản DB:** v1 (Bước 1) → v2 (Bước 7, thêm bảng `investments`, `@AutoMigration(1, 2)`). Test: `app/src/androidTest/.../MigrationTest.kt` (chạy bằng `am instrument`, xem `docs/CODEMAP.md`).

- Enum lưu dạng TEXT theo tên hằng (không đổi tên khi chưa có migration). Quy tắc migration: xem `data/local/AppMigrations.kt`; schema JSON xuất ở `app/schemas/`.
- Tạo hồ sơ (`ProfileRepository.createProfile`) trong 1 DB transaction: hồ sơ + 4 tài khoản mặc định (Tiền Mặt, Tiền Thẻ, Tiết Kiệm, Sổ Nợ) + bộ danh mục `basic`/`detailed` từ `assets/default_categories.json` (bộ chi tiết phủ đủ 30 danh mục Excel).

### Công thức Tổng Tài Sản Ròng (`NetWorthCalculator`)
`Ròng = Ví + Tiết Kiệm + Cho Vay − Nợ`
- Số dư tài khoản = initialBalance + Σ amount (gồm cả `PENDING_NOTE` vì tiền đã thực sự đi).
- Vị thế nợ theo người (giao dịch nợ ghi ở ví WALLET/SAVING) = −Σ amount; dương ⇒ phải thu, âm ⇒ phải trả; tên người chuẩn hoá trim + lowercase.
- Tài khoản `DEBT_BOOK`: số dư dương ⇒ phải thu, âm ⇒ phải trả (nợ đầu kỳ); giao dịch nợ ghi trong sổ không cộng lần hai.
- `excludeFromReport` không ảnh hưởng số dư (chỉ ảnh hưởng báo cáo thu/chi).

### Sổ Nợ (`DebtBookBuilder`, Bước 3)
- Nguồn: mọi giao dịch có danh mục loại nợ. Gom theo người (khoá chuẩn hoá như trên) rồi theo khoản = `linkedTransactionCode` (không mã ⇒ một khoản chung).
- Ảnh hưởng mỗi giao dịch: ví thường ⇒ −amount, tài khoản DEBT_BOOK ⇒ +amount. Còn lại > 0 = phải thu, < 0 = phải trả.
- Ghi nhận trả nợ: Thu Nợ (+, khoản phải thu) hoặc Trả Nợ (−, khoản phải trả), cùng mã khoản + tên người, mặc định vào ví của giao dịch gốc, không vượt số còn lại.
- Chuyển khoản nội bộ: 2 vế chung mã, danh mục "Chuyển Khoản Nội Bộ" (ĐIỀU CHỈNH), loại khỏi báo cáo (D17).

### Đầu tư & FIRE (Bước 7)
- **Tổng Tài Sản Ròng Toàn Diện** = `NetWorth.total` (Ví + Tiết Kiệm + Sổ Nợ) + Σ giá trị danh mục đầu tư. Chứng khoán/Vàng/Crypto = số lượng × giá người dùng tự cập nhật (BigInteger, không tràn); Tiết kiệm = gốc + lãi đơn theo ngày, dừng ở ngày đáo hạn.
- **FIRE:** chi/thu trung bình của tối đa 12 tháng trọn vẹn gần nhất (không tính tháng hiện tại; người mới ⇒ dùng tháng hiện tại). FI Number = chi tiêu năm ÷ tỷ lệ rút (3,5% / 4% / 5%). Dự phóng lãi kép theo tháng bằng `Double` (chỉ là ước tính hiển thị, không lưu — D38), tối đa 60 năm.

### Ngân sách & Báo cáo (Bước 6)
- Ngân sách tháng dùng bảng `budgets` sẵn có (`categoryId` null = tổng, `period = MONTHLY`, `startAt = 0` = áp dụng mọi tháng). Chi của nhóm cha = cha + các con; chỉ danh mục `EXPENSE`, bỏ "Không Đưa Vào Báo Cáo".
- Màu thanh: Đỏ khi chi > hạn mức; Vàng khi `chi × số ngày tháng > hạn mức × số ngày đã qua` (so bằng Long); còn lại Xanh. Mũi tên ▲ = số ngày đã qua / số ngày của tháng (chỉ hiện ở tháng hiện tại).
- Dự báo năm = chi từ đầu năm × số ngày của năm / số ngày đã qua; so với cùng số ngày đầu năm trước.
- Lịch sử Tài Sản Ròng tính lùi từ giá trị hiện tại (`NetWorthCalculator`): bỏ giao dịch nợ ở ví thật (tiền ra ví = khoản phải thu), giữ giao dịch trong sổ nợ và mọi giao dịch khác ⇒ điểm cuối luôn khớp Tổng quan.
- Biểu đồ vẽ bằng Compose Canvas; mọi phép tính chạy ở `Dispatchers.Default` trong ViewModel, UI chỉ vẽ dữ liệu đã tính.

## 5. Thiết kế mở rộng

### 5.1 Plugin ngân hàng (Bước 4)
```kotlin
interface BankNotificationParser {
    val bankId: String; val displayName: String
    val packageNames: Set<String>          // app ngân hàng/ví phát thông báo
    val smsSenders: Set<String>            // tên người gửi SMS (tiêu đề thông báo app Tin nhắn)
    fun canParse(title: String, text: String): Boolean
    fun parse(title: String, text: String, postedAt: Long): CapturedTransaction?
}
```
- Một bộ máy chung `RuleBasedParser` chạy `BankRule` khai báo (Regex có nhóm `amount`, `sign`, `time`, `acc`, `name`, `msg`). Regex chạy trên văn bản **bỏ dấu giữ nguyên độ dài** (`BankText.fold`) nên giá trị trích ra vẫn giữ dấu tiếng Việt.
- 3 lớp quy tắc, lớp sau ghi đè lớp trước theo `bankId`: có sẵn trong code (`BuiltInBankRules`: MBBank, Vietcombank, Techcombank, VIB, ACB, BIDV, MoMo, ZaloPay — Hilt `@ElementsIntoSet`) ← `assets/bank_rules.json` (VPBank, TPBank, Sacombank, Agribank) ← tệp tải từ URL HTTPS người dùng đặt (≤ 256 KB, kiểm tra bằng `BankRulesLoader`, đồng bộ 1 lần/ngày).
- Luồng: `BankNotificationListenerService` → `ParserCatalog` (gói app hoặc app SMS + tên người gửi) → `CaptureTransactionUseCase` (ví theo tên ngân hàng → "Tiền Thẻ"; danh mục tạm "Khác"/"Thu Nhập Khác"; `DedupChecker` ±5 phút; lời nhắn chung chung ⇒ `PENDING_NOTE`).
- OCR: `ScreenshotScanWorker` (content-URI trigger MediaStore) → ảnh trong thư mục Screenshots sau mốc đã quét → ML Kit (on-device) → `ReceiptTextParser` → cùng use case.
- Nhắc: `PendingNoteReminderWorker` (OneTimeWork tự hẹn lại, mặc định 21:30) → thông báo tổng hợp (ẩn chi tiết trên màn khoá) → bấm mở màn Duyệt thẻ.
- Không lưu/không log nguyên văn thông báo/văn bản OCR; STK chỉ giữ 4 ký tự cuối; lời nhắn bỏ mã tham chiếu và dãy số ≥ 6 chữ số.

### 5.2 Multi-Provider AI (BYOK) — Bước 5
```kotlin
interface AiProvider {
    val id: AiProviderId                    // LOCAL_HEURISTIC, GEMINI, CLAUDE
    val requiresNetwork: Boolean
    suspend fun categorize(input: CategorizeInput, context: AiContext, endpoint: AiEndpoint?): AppResult<AiCategorization>
    suspend fun parseEntries(text: String, context: AiContext, endpoint: AiEndpoint?): AppResult<List<AiDraftEntry>>
    suspend fun ping(endpoint: AiEndpoint): AppResult<Unit>   // nút "Kiểm tra kết nối"
}
```
- Phương thức có kiểu theo tác vụ (không có `complete()` chung): mỗi provider tự dựng prompt + JSON schema (`JsonSchema.toGemini()`/`toClaude()`), output bị ép JSON và được kiểm tra lại (danh mục phải có trong hồ sơ, số tiền 1..giới hạn, ≤ 20 khoản).
- Model theo tác vụ (`AiTask`): CLASSIFY/PARSE_ENTRIES → model nhanh, ANALYZE → model phân tích. Mặc định Gemini `gemini-3.5-flash-lite` / `gemini-3.8-flash`, Claude `claude-haiku-4-5`; đổi được trong mục Nâng cao.
- `AiMode`: AUTO/GEMINI → [Gemini, Claude], CLAUDE → [Claude, Gemini]; chỉ provider có key; cuối cùng luôn là `LocalHeuristic`. Lỗi 429 ⇒ provider đó nghỉ 60 giây (cooldown) và đi tiếp chuỗi; mọi exception (trừ huỷ coroutine) thành fallback.
- Người dùng tự nhập key (BYOK) theo từng hồ sơ, lưu trong `SecureKeyStore`; cấu hình (mode, Base URL/Proxy chỉ HTTPS, model) trong DataStore. Key chỉ đi trong header gọi API.
- Mọi request cloud đi qua `PiiMasker` **trong Orchestrator** (một điểm chặn duy nhất): che STK, thẻ, số dư, mã GD, SĐT, email, tên người quen → token `[PERSON_n]` được khôi phục cục bộ. Lịch sử giao dịch và danh sách người quen **không** gửi lên cloud (chỉ provider offline dùng để học).
- Đầu vào: (1) `AutoCategorizeUseCase.afterCapture` chạy sau khi bắt GD (thông báo/OCR), ngoài mutex dedup; (2) thanh nhập AI trên Tổng quan → `ParseQuickEntryUseCase` → xem trước → `SaveAiEntriesUseCase` (dedup ±5 phút, nguồn AI, 1 transaction DB).

### 5.2b Hỏi đáp AI trên dữ liệu cá nhân — Bước 7
```
câu hỏi ─► AiOrchestrator.planQuestion ─► ChatQuery (kiểu dữ liệu, KHÔNG phải SQL)
             (cloud: JSON schema, câu hỏi đã che PII │ offline: ChatQuestionParser)
        ─► FinanceQueryEngine.run(query, dữ liệu Room) ─► ChatFacts (câu trả lời offline + các dòng dữ kiện)
        ─► AiOrchestrator.explain (cloud diễn giải các dòng dữ kiện đã che PII; lỗi/không key ⇒ dùng ChatFacts.answer)
```
- AI không bao giờ viết SQL hay đọc giao dịch thô: mọi con số do app tính; cloud chỉ nhận câu hỏi + vài dòng tổng hợp (đã qua `PiiMasker`, tên người thành `[PERSON_n]`). Chỉ số hỗ trợ: chi, thu (theo danh mục), tỷ lệ tiết kiệm, top chi tiêu, nợ (theo người), tài sản ròng; kỳ: hôm nay, tháng này/trước, N tháng qua, năm nay/ngoái, toàn bộ.
- Thêm loại câu hỏi mới: thêm `ChatMetric` → nhánh trong `FinanceQueryEngine.run` → từ khoá trong `ChatQuestionParser` → enum trong `ChatPrompts.PLAN_SCHEMA` → test.

### 5.3 Feature Flags
- `enum class AppFeature(val defaultEnabled: Boolean)`: `DEBT_BOOK`, `INVESTMENT`, `FIRE_TRACKER`, `AI_CHAT` (bật); `BANK_NOTIFICATION_SCAN`, `DRIVE_SYNC` (tắt — cần cấp quyền/đăng nhập). Thêm cờ mới = thêm hằng enum (lưu TEXT, không cần Migration) + 1 dòng trong `TOGGLES` của `SettingsScreen` + điều kiện trong `MainNavigation`.
- `MainViewModel.features` phát toàn bộ cờ; `MainNavigation` ẩn tab Sổ Nợ và các mục Đầu Tư / FIRE / Hỏi đáp AI ở tab Khác khi cờ tắt.
- `FeatureConfigRepository.observeFeatures(profileId)` trả đủ mọi cờ: giá trị lưu trong `app_feature_config` ?: mặc định. Bật/tắt trong màn Cài đặt.
- Tính năng tắt thì không đăng ký worker/listener tương ứng (tiết kiệm pin) và ẩn khỏi điều hướng.

### 5.4 Cập nhật trong app (GitHub Releases) — Bước 7
- Cài Đặt → "Kiểm tra phiên bản mới" gọi `GET https://api.github.com/repos/{chủ}/{kho}/releases/latest` (công khai, không token). So `tag_name` với `BuildConfig.VERSION_NAME` bằng `AppVersion`; có bản mới ⇒ hiện ghi chú + nút "Tải APK" mở trình duyệt (chỉ nhận link `https://github.com/…`). App không tự cài APK, không xin `REQUEST_INSTALL_PACKAGES` (D40).
- Kho mặc định: `smartfinance.updateRepo` trong `gradle.properties` → `BuildConfig.UPDATE_REPO`; người dùng sửa được trong màn hình (lưu DataStore). Cách phát hành: `BUILD_APK.md`.

## 6. Bảo mật & quyền riêng tư (tóm tắt)
- `SecureKeyStore` (Keystore AES-GCM) cho API key/token; DB chứa dữ liệu tài chính không đưa vào Android Auto Backup.
- `PiiMasker`: che STK/số thẻ (giữ 4 số cuối), SĐT, email, CCCD, tên trong bảng `person`; thay bằng token `[ACC_1]`, `[PERSON_1]`… và có thể khôi phục cục bộ sau khi nhận phản hồi.
- Backup Drive: mã hoá trước khi tải lên, giữ đúng 1 bản xoay vòng.
- Bản release ký bằng khoá riêng trong `keystore.properties` + `*.jks` (đã `.gitignore`, không commit). Mất khoá ⇒ bản sau không cài đè được, người dùng phải gỡ app (mất dữ liệu nếu chưa sao lưu).
