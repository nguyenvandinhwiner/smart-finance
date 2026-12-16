# TIẾN ĐỘ DỰ ÁN SMART FINANCE ANDROID

> **Quy tắc bắt buộc cho Claude:** Sau mỗi bước (hoặc mỗi lượt có thay đổi code), PHẢI cập nhật tệp này trước khi kết thúc câu trả lời:
> 1. Tích `[x]` bước đã xong, cập nhật dòng "Trạng thái hiện tại".
> 2. Điền mục **Đã làm / Đang làm / Việc tiếp theo**.
> 3. Ghi kết quả `./gradlew testDebugUnitTest` và `./gradlew assembleDebug` (PASS/FAIL + ngày).
> 4. Thêm mọi quyết định kỹ thuật mới vào bảng **Quyết định kỹ thuật**.
> Một bước chỉ được tích `[x]` khi cả hai lệnh Gradle đều thành công (xem `CLAUDE.md` §4).

## Trạng thái hiện tại: Hoàn tất 7/7 bước — bản 1.0.0 (versionCode 2), DB Room v2

## Lộ trình 7 bước
- [x] **Bước 1:** Khởi tạo khung dự án Kotlin + Compose + Hilt + Room DB (Multi-Profile, Danh mục 2 cấp, Feature Flags, `default_categories.json`).
- [x] **Bước 2:** Onboarding 3 bước + Import/Export `finance_assist_records.xlsx` + Đồng bộ & xoay vòng 1 backup trên Google Drive.
- [x] **Bước 3:** Giao diện cốt lõi (Ví, Tiết Kiệm, Sổ Nợ chi tiết theo `__person__`, Thêm giao dịch nhanh, Cài đặt Feature Flags).
- [x] **Bước 4:** Plugin đọc thông báo ngân hàng (`BankParserRegistry`) + Quét ảnh OCR ML Kit + Hàng đợi `PENDING_NOTE` nhắc lúc 21:30.
- [x] **Bước 5:** Tầng AI Multi-Provider BYOK (`LocalHeuristic`, `Gemini Flash-Lite/Flash`, `Claude Haiku`) + `PiiMasker` + Nhập liệu đa khoản bằng giọng nói/NLP.
- [x] **Bước 6:** Tab Ngân Sách (thanh tiến độ có mũi tên chỉ ngày) & Tab Báo Cáo (Đồng hồ dự báo cuối năm, Lịch nhiệt chi tiêu, Biểu đồ Cha-Con, Lịch sử số dư).
- [x] **Bước 7:** Module Đầu Tư (Chứng khoán, Tiết kiệm, Vàng, BTC) + FIRE Tracker + AI Financial Chat + In-App Updater.

## Phiên làm việc hiện tại
- **Đã làm (2026-12-17) — Bước 7 (Đầu Tư, FIRE, Hỏi đáp AI, Cập nhật trong app):**
  - **Đầu Tư** (Khác → Đầu Tư, cờ `INVESTMENT`): bảng mới `investments` (DB v2, `AutoMigration 1→2`). 4 loại: Chứng khoán / Vàng / Crypto (số lượng tới 6 chữ số thập phân × giá tự cập nhật, lãi/lỗ so với vốn) và Tiết kiệm (gốc + lãi đơn theo ngày, dừng ở ngày đáo hạn). Thẻ **Tổng Tài Sản Ròng Toàn Diện** = Ví + Tiết Kiệm + Sổ Nợ + danh mục đầu tư; donut phân bổ 6 nhóm.
  - **FIRE** (cờ `FIRE_TRACKER`): chi/thu trung bình 12 tháng trọn vẹn gần nhất tự lấy từ giao dịch, tỷ lệ tiết kiệm ròng, vốn hiện tại = Tài Sản Ròng Toàn Diện; FI Number ở 3,5% / 4% / 5%; biểu đồ dự phóng + 2 thanh trượt (vốn góp/tháng, lợi nhuận 0–15%/năm) và số năm còn lại.
  - **Hỏi đáp AI** (cờ mới `AI_CHAT`): câu hỏi → `ChatQuery` có kiểu (Gemini/Claude qua JSON schema, hoặc bộ từ khoá offline) → `FinanceQueryEngine` tính trên dữ liệu Room → AI (`gemini-3.8-flash` qua `AiOrchestrator`, tác vụ ANALYZE) diễn giải các dòng dữ kiện đã che PII. Không key/không mạng ⇒ trả lời offline. Có gợi ý câu hỏi và nhập giọng nói.
  - **Cập nhật trong app**: Cài Đặt → "Kiểm tra phiên bản mới" (GitHub Releases API, so phiên bản, ghi chú, nút Tải APK mở trình duyệt). Kho mặc định từ `smartfinance.updateRepo` (`gradle.properties`), sửa được trong màn hình.
  - **Phát hành**: `versionCode 2 / 1.0.0`; cấu hình ký release qua `keystore.properties` (gitignore); bật `isShrinkResources`. Hướng dẫn: `BUILD_APK.md`.
  - **Giúp nâng cấp về sau**: `docs/CODEMAP.md` (việc → file, công thức thêm màn hình/cờ/bảng/ngân hàng/AI, checklist bảo mật, lệnh); CLAUDE.md đổi thứ tự đọc đầu phiên (PROGRESS → CODEMAP → mục ARCHITECTURE cần thiết); ARCHITECTURE cập nhật §2, §4 (v2), §5.2b, §5.3, §5.4.
  - Dọn mã: `SectionCard`/`ChoiceChips` dùng chung (`ui/components/Cards.kt`), `rememberSpeechInput` dùng chung; `Money.percent` (dấu phẩy, không phụ thuộc Locale máy); thông báo lỗi mạng chung không còn nhắc Google Drive.
  - Cờ `INVESTMENT`, `FIRE_TRACKER`, `AI_CHAT` mặc định bật (tắt được trong Cài Đặt).
- **Kiểm thử trên máy ảo (2026-12-17):**
  - Cài đè lên dữ liệu thật (996 giao dịch): DB tự nâng v1→v2, không mất dữ liệu, không crash. Test Migration (`MigrationTest`, instrumented) PASS.
  - Hỏi đáp (offline, chưa có key): "Tháng này tôi tiêu hết bao nhiêu cho công việc?" ⇒ 1.018.000 ₫ (4 giao dịch, Công Việc & Học Tập); "Anh Toàn đang mượn…" ⇒ 500.000 ₫ (1 khoản chưa xong); "Tỷ lệ tiết kiệm 6 tháng qua…" ⇒ 63,9%.
  - Cập nhật: kho trống ⇒ "Chưa cấu hình kho"; kho công khai có tag cũ hơn ⇒ "Bạn đang dùng bản mới nhất"; kho có bản 3.13.0 ⇒ thẻ "Có bản mới" + ghi chú + "Xem trên GitHub" (bản đó không kèm .apk). Đã xoá kho thử khỏi máy ảo.
  - FIRE: chi TB 21,79tr, thu TB 44,89tr, tiết kiệm 51,5%, vốn 568,3tr; FI 4% = 6,54 tỷ, 11,6 năm; kéo vốn góp lên 51,5tr ⇒ 6,9 năm.
  - Lỗi phát hiện & đã sửa: màn Đầu Tư mở ra bị cuộn mất thẻ Tổng (thẻ được chèn sau khi danh sách đã vẽ) ⇒ hiện vòng tải tới khi có dữ liệu; phần trăm hiển thị "57.5%" theo Locale ⇒ `Money.percent`; số lượng "1400 cổ phiếu" ⇒ "1.400"; chữ trên nút màu chủ đạo bị tím (thiếu `onPrimary`) ⇒ trắng cho toàn app; ô kho để trống nay quay về kho mặc định của bản build.
  - Trên máy ảo có sẵn một khoản đầu tư "fpt" (1.400 cổ phiếu × 48k) không do Claude nhập — giữ nguyên.
- **Việc tiếp theo:**
  1. Tạo khoá ký + kho GitHub công khai, điền `smartfinance.updateRepo`, phát hành `v1.0.0` theo `BUILD_APK.md`.
  2. Thử Gemini thật bằng key AI Studio (nhập nhanh + Hỏi đáp); thu thập thông báo ngân hàng thật; OAuth client Android cho Google Drive.
  3. Tuỳ chọn: lấy giá vàng/crypto tự động (cần nguồn giá ổn định, ghi quyết định trước); tách APK theo ABI cho nhẹ; Baseline Profile.
- **Build/Test gần nhất (2026-12-17):** `testDebugUnitTest` PASS (166 test, 0 lỗi) · `assembleDebug` BUILD SUCCESSFUL · `MigrationTest` PASS trên AVD `SmartFinance_API35` · `assembleRelease` BUILD SUCCESSFUL (R8, ~43 MB, chưa ký vì chưa có `keystore.properties`)

## Quyết định kỹ thuật
| # | Ngày | Bước | Quyết định | Phương án khác đã cân nhắc | Lý do |
|---|---|---|---|---|---|
| D1 | 2026-12-16 | 0 | Lưu tiền dạng `Long` (đồng), giữ dấu như cột `Số Tiền` | `Double`, `BigDecimal` | Không sai số làm tròn; VND không có phần lẻ; khớp dữ liệu gốc |
| D2 | 2026-12-16 | 0 | Import Excel nhận cột theo **tên header**, có phát hiện dòng lệch cột | Đọc theo vị trí cột | Tệp mẫu có cột thừa `L` và 1 dòng lệch do dấu phẩy trong ghi chú |
| D3 | 2026-12-16 | 0 | Lưu nguyên giá trị gốc `__transaction__`/`__type__` (`debtGroupKey`, `debtType`) | Chuẩn hoá sang enum ngay | Đảm bảo export round-trip y hệt; ngữ nghĩa `__type__` chưa đủ dữ liệu để chốt |
| D4 | 2026-12-16 | 0 | 1 module `:app`, chia gói theo tầng/tính năng | Multi-module Gradle | Tránh over-engineering giai đoạn đầu; tách sau khi cần |
| D5 | 2026-12-16 | 1 | Bỏ plugin Gradle `androidx.room`, truyền `room.schemaLocation` qua `ksp { arg() }` | Giữ plugin + đổi thư mục dự án | Plugin sinh tham số KSP bị từ chối khi đường dẫn có dấu cách; không bắt người dùng đổi tên thư mục |
| D6 | 2026-12-16 | 2 | Đọc/ghi `.xlsx` bằng mã OOXML tối giản tự viết (ZipInputStream + SAX có sẵn) | Apache POI; FastExcel | POI nặng (~15 MB, cần StAX/AWT, hay lỗi trên Android); FastExcel-reader cần StAX không có trên Android. Tự viết: 0 phụ thuộc, test trên JVM, hỗ trợ shared/inline string, chặn XXE & zip bomb |
| D7 | 2026-12-16 | 2 | Google Drive: `AuthorizationClient` (play-services-auth 21.3) + REST v3 qua OkHttp 4.12; scope `drive.file` | google-api-client-android; SAF qua app Drive | Thư viện Google API nặng và kéo nhiều phụ thuộc; SAF không đổi tên/xoá được tự động. `drive.file` chỉ thấy tệp app tạo ⇒ thư mục do người dùng tự tạo trước sẽ không được dùng lại (app tạo thư mục mới cùng tên) |
| D8 | 2026-12-16 | 2 | Xoay vòng: tải bản mới dưới tên tạm → đổi tên bản cũ thành `_backup` → xoá backup cũ hơn → đổi tên bản mới; `DriveRotation.plan` thuần Kotlin | Đổi tên trước rồi mới tải lên | Lỗi mạng giữa chừng không bao giờ làm mất bản nào; kế hoạch tính lại từ trạng thái thực ⇒ idempotent, test được |
| D9 | 2026-12-16 | 2 | Backup CSDL = checkpoint WAL + chép tệp SQLite, mã hoá PBKDF2-HMAC-SHA256 (120k vòng) + AES-256-GCM trong `.zip` (`manifest.json` + `database.enc`); khôi phục xong khởi động lại app | Dump JSON từng bảng; mã hoá bằng Keystore | Chép tệp đơn giản, giữ nguyên schema/migration; Keystore không chuyển sang máy mới nên phải dùng mật khẩu |
| D10 | 2026-12-16 | 2 | Chống trùng khi import: so khớp đa tập chính xác (thời gian, số tiền, ví) + `dedupHash` có số thứ tự xuất hiện | Chỉ dùng hash; cửa sổ ±2 phút | Nhập lại không trùng kể cả với giao dịch nhập tay, mà vẫn giữ 2 giao dịch giống hệt có thật. Cửa sổ ±2 phút (`isNearDuplicate`) dành cho nguồn tự động ở Bước 4 |
| D11 | 2026-12-16 | 2 | Thêm cột `profiles.purpose` thẳng vào schema v1 (không Migration) | Tăng lên v2 + AutoMigration | v1 chưa từng build/phát hành (schema JSON lần đầu xuất ở bước này). Từ nay mọi thay đổi schema phải có Migration |
| D12 | 2026-12-16 | 2 | ViewModel màn Dữ Liệu gọi thẳng interface repository domain cho thao tác chuyển tiếp 1 lời gọi; nghiệp vụ nhiều bước dùng UseCase (`CompleteOnboarding`, `ResolveStart`) | UseCase cho mọi thao tác | Tránh UseCase rỗng (CLAUDE.md §1.3 chống over-engineering); Compose vẫn không chạm repository |
| D13 | 2026-12-17 | 3 | Sổ Nợ tính trong domain (`DebtBookBuilder`) từ danh sách giao dịch nợ, gom theo người (trim+lowercase) rồi theo `__transaction__` | Truy vấn SQL GROUP BY; bảng `debts` riêng | Cùng quy ước dấu với `NetWorthCalculator` nên thẻ Sổ Nợ và màn chi tiết luôn khớp; test thuần JVM; không đổi schema. Vài nghìn giao dịch nợ vẫn nhẹ |
| D14 | 2026-12-17 | 3 | Bộ lọc: khoảng thời gian lọc ở DB (index profileId+timestamp), Ví/Danh mục/Sự kiện/Chờ ghi chú/tìm kiếm lọc trong bộ nhớ (`TransactionFilters`) | `@RawQuery` sinh SQL động; FTS | Gõ tìm kiếm không truy vấn lại DB; tìm không dấu tiếng Việt mà SQLite LIKE không làm được; logic test được |
| D15 | 2026-12-17 | 3 | Icon danh mục = bảng tên icon → emoji (`CategoryVisuals`) trên nền màu danh mục | Thêm `material-icons-extended` | Thư viện icon mở rộng rất nặng và làm build chậm; emoji đủ rõ, không phụ thuộc mới |
| D16 | 2026-12-17 | 3 | Không dùng thành phần Material 3 còn experimental (ModalBottomSheet, DatePicker, SegmentedButton, ExposedDropdown): dùng AlertDialog + DatePicker/TimePickerDialog của hệ thống; riêng `TopAppBar` opt-in gom 1 chỗ (`BackTopBar`) như Bước 2 | Opt-in rải rác | Giữ quy tắc "chỉ API stable" (CLAUDE.md §1.1) mà không bỏ thanh tiêu đề |
| D17 | 2026-12-17 | 3 | Chuyển khoản nội bộ = 2 giao dịch (−ví nguồn, +ví đích) chung mã, danh mục ĐIỀU CHỈNH "Chuyển Khoản Nội Bộ" (tự tạo nếu thiếu), `excludeFromReport = 1`, ghi bằng `addAll` trong 1 DB transaction | Bảng `transfers` riêng; 1 giao dịch có `toWalletId` | Giữ đúng 11 cột Excel (round-trip được), số dư từng ví đúng, không đổi schema |
| D18 | 2026-12-17 | 3 | Khoản Cho Vay/Đi Vay nhập tay được cấp mã `__transaction__` dạng chữ số (epoch millis); Cho Vay ghi `__type__ = 2` như dữ liệu gốc; "Ghi nhận trả nợ" gắn đúng mã khoản và không cho vượt số còn lại | Không cấp mã | Các lần trả sau nối đúng khoản cả trong app lẫn khi xuất Excel; khớp định dạng tệp gốc (D3) |
| D19 | 2026-12-17 | 4 | Parser ngân hàng = 1 bộ máy Regex chung (`RuleBasedParser`) + quy tắc khai báo `BankRule`: 8 ngân hàng/ví viết trong code, ngân hàng mới bằng JSON (assets/URL từ xa), ghi đè theo `bankId` | Mỗi ngân hàng 1 class viết tay; chỉ dùng JSON | Thêm/sửa ngân hàng không cần build lại; quy tắc có sẵn vẫn được biên dịch và test trên JVM. Regex chạy trên văn bản bỏ dấu giữ nguyên độ dài để giá trị trích ra còn dấu. Tệp từ xa chỉ HTTPS, ≤ 256 KB, regex ≤ 500 ký tự, văn bản ≤ 1.000 ký tự |
| D20 | 2026-12-17 | 4 | Cửa sổ chống trùng nguồn tự động nâng từ ±2 lên **±5 phút** (cùng ví + cùng số tiền); cập nhật CLAUDE.md §3 | Giữ ±2 phút | Theo yêu cầu Bước 4: cùng một khoản thường sinh thông báo app + SMS + ảnh chụp biên lai cách nhau vài phút. Hai khoản thật giống hệt trong 5 phút sẽ bị gộp — chấp nhận, người dùng nhập tay được |
| D21 | 2026-12-17 | 4 | Theo dõi ảnh chụp màn hình bằng WorkManager content-URI trigger (MediaStore), chạy xong tự gài lại; mốc `DATE_ADDED` lưu DataStore | ContentObserver (cần process sống); quét định kỳ 15 phút | Hệ thống tự đánh thức khi có ảnh mới, không foreground service, không tốn pin khi không chụp |
| D22 | 2026-12-17 | 4 | OCR bằng ML Kit Text Recognition **bản đóng gói sẵn** (`com.google.mlkit:text-recognition` 16.0.1) | Bản tải mô hình qua Play Services (APK nhỏ hơn) | Chạy offline ngay, không phụ thuộc lần tải mô hình đầu/Play Services; đổi lại APK lớn hơn (tách ABI ở bản release) |
| D23 | 2026-12-17 | 4 | Nhắc hằng ngày = OneTimeWork có initialDelay tới giờ đặt (mặc định 21:30), worker tự hẹn lại (REPLACE) ở cuối lần chạy | PeriodicWork 24h; AlarmManager exact | PeriodicWork bị trôi giờ dần; exact alarm cần quyền đặc biệt trên Android 14+. Lệch vài phút do Doze là chấp nhận được |
| D24 | 2026-12-17 | 4 | Giao dịch tự động ghi vào danh mục tạm "Khác"/"Thu Nhập Khác"; lời nhắn + người gửi/nhận lưu ở Ghi Chú; "chung chung" (`GenericNoteDetector`) ⇒ `PENDING_NOTE` | Thêm cột trạng thái/gợi ý riêng; đoán danh mục bằng từ khoá | Không đổi schema; Ghi Chú gốc hiện ở thẻ duyệt để người dùng sửa. Đoán danh mục để Bước 5 (AI) |
| D25 | 2026-12-17 | 4 | Không đoán ngân hàng từ ảnh biên lai (ví mặc định "Tiền Thẻ") | Dò tên ngân hàng trong văn bản OCR | Biên lai thường in tên ngân hàng NGƯỜI NHẬN ⇒ dễ gán nhầm ví |
| D26 | 2026-12-17 | 4 | Hướng dẫn pin mở trang Thông tin ứng dụng (người dùng chọn "Không hạn chế") thay vì xin `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Xin quyền hộp thoại trực tiếp | Quyền này bị Google Play hạn chế cho app tài chính thông thường; trang app info luôn có |
| D27 | 2026-12-17 | 5 | Gemini & Claude gọi bằng REST qua OkHttp sẵn có (không SDK, không Retrofit); `AiProvider` theo tác vụ (`categorize`/`parseEntries`/`ping`) | Google AI client SDK Android; Firebase AI Logic; Anthropic Java SDK | SDK Google AI cho Android đã ngừng phát triển, Firebase cần dự án Firebase (trái BYOK); Java SDK nặng cho Android. REST cho phép Custom Base URL/proxy và ép JSON (`responseSchema` / `output_config.format`) |
| D28 | 2026-12-17 | 5 | Model mặc định: `gemini-3.5-flash-lite` (phân loại/tách câu), `gemini-3.8-flash` (phân tích), `claude-haiku-4-5`; người dùng đổi được | Một model cho mọi tác vụ | Giữ trong hạn mức miễn phí hằng ngày; đã đối chiếu tên model trên trang AI Studio |
| D29 | 2026-12-17 | 5 | Lưu API key bằng `SecureKeyStore` tự viết (Keystore AES-256-GCM + SharedPreferences bị loại khỏi backup) | `androidx.security:security-crypto` (EncryptedSharedPreferences) | Thư viện đã bị deprecate; cùng cơ chế mã hoá, 0 phụ thuộc mới |
| D30 | 2026-12-17 | 5 | Fallback: provider chọn → cloud còn lại có key → Offline; 429 ⇒ bỏ qua provider 60 s; che PII chỉ trong `AiOrchestrator`, ví dụ lịch sử/tên người quen không gửi lên cloud | Retry với backoff | Không đốt hạn mức miễn phí, luôn có kết quả khi offline |
| D31 | 2026-12-17 | 5 | Nhập giọng nói qua `RecognizerIntent` (dịch vụ nhận dạng của hệ thống, vi-VN) | `SpeechRecognizer` trong app; mô hình offline (Vosk/Whisper) | Không cần quyền `RECORD_AUDIO`, không thêm thư viện/mô hình nặng; máy không có dịch vụ ⇒ báo nhẹ, vẫn gõ được |
| D32 | 2026-12-17 | 5 | AI tự phân loại chạy sau khi lưu (cập nhật giao dịch), gọi từ listener/worker, không đổi `CaptureTransactionUseCase` | Gọi AI trước khi lưu, trong mutex | Mạng chậm không chặn chống trùng; lỗi AI không làm mất giao dịch |
| D33 | 2026-12-17 | 6 | Biểu đồ vẽ bằng Compose Canvas tự viết (bán nguyệt, cột, cột chồng, đường); lịch nhiệt dựng bằng layout Compose | Vico Charts; MPAndroidChart | Không thêm phụ thuộc, API Compose stable; MPAndroidChart dựa trên View (phải bọc AndroidView), Vico đổi API nhiều giữa các bản lớn. 4 dạng biểu đồ đều đơn giản |
| D34 | 2026-12-17 | 6 | Ngân sách dùng bảng `budgets` có sẵn, mỗi danh mục một bản MONTHLY `startAt = 0`; chi cha = cha + con | Bảng ngân sách theo từng tháng; thêm cột | Không đổi schema; đặt một lần áp dụng mọi tháng như app gốc. `startAt` vẫn cho phép lịch sử hạn mức về sau |
| D35 | 2026-12-17 | 6 | Lịch sử Tài Sản Ròng tính lùi từ giá trị hiện tại, giao dịch nợ ở ví thật không đổi tài sản | Cộng dồn từ số dư đầu; lưu ảnh chụp số dư hằng tháng | Điểm cuối luôn khớp Tổng quan; không cần bảng mới hay worker |
| D36 | 2026-12-17 | 6 | Tab Báo Cáo đọc toàn bộ giao dịch hồ sơ một lần, tính ở `Dispatchers.Default` khi dữ liệu/lựa chọn đổi | Truy vấn SQL tổng hợp riêng cho từng biểu đồ | Vài nghìn dòng tính dưới vài ms; một nguồn dữ liệu giúp 4 biểu đồ nhất quán, test thuần JVM |
| D37 | 2026-12-17 | 7 | Bảng `investments` riêng (số lượng micro-đơn vị `Long`, giá `Long`), `@AutoMigration(1, 2)` | Lưu đầu tư như tài khoản `accounts`; số lượng `Double` | Không lẫn với ví/giao dịch, không đổi bảng cũ; AutoMigration do Room sinh + kiểm chứng bằng test; tiền vẫn `Long` (0,5 BTC = 500.000 micro) |
| D38 | 2026-12-17 | 7 | Dự phóng FIRE dùng `Double` lãi kép theo tháng, chỉ để hiển thị | `BigDecimal`; công thức đóng NPER | Đây là ước tính, không lưu, không cộng vào số dư nên không vi phạm "tiền là Long"; vòng lặp tháng dễ đọc, dừng ở 60 năm |
| D39 | 2026-12-17 | 7 | Hỏi đáp: AI chỉ lập `ChatQuery` có kiểu + diễn giải dữ kiện; app tự tính bằng `FinanceQueryEngine` | LLM sinh SQL chạy trên Room; gửi giao dịch thô cho LLM | Không có SQL injection/đọc nhầm bảng, không gửi dữ liệu thô lên cloud, số liệu luôn đúng và kiểm thử được; offline vẫn trả lời |
| D40 | 2026-12-17 | 7 | Cập nhật: GitHub Releases API + mở link APK bằng trình duyệt | Tự tải + cài bằng `PackageInstaller` (`REQUEST_INSTALL_PACKAGES`); Firebase App Distribution | Không xin quyền nhạy cảm, không thêm SDK/tài khoản; Android vẫn xác minh chữ ký khi cài đè |
| D41 | 2026-12-17 | 7 | Thêm cờ `AI_CHAT`; `INVESTMENT`, `FIRE_TRACKER`, `AI_CHAT` mặc định bật | Giữ mặc định tắt | Tính năng không cần quyền hay mạng (chat có offline); người dùng thấy ngay, tắt được trong Cài Đặt |

## Nhật ký hoàn thành
### Bước 7 — Đầu Tư + Tài Sản Ròng Toàn Diện, FIRE, Hỏi đáp AI, Cập nhật qua GitHub, hướng dẫn APK, CODEMAP (2026-12-17)
- 25 test mới (Portfolio, FIRE, ChatQuestionParser, FinanceQueryEngine, ChatPrompts, AppVersion, Money.percent) + test Migration v1→v2 instrumented.
- Đã chạy trên AVD với dữ liệu thật; chi tiết ở "Phiên làm việc hiện tại".

### Bước 6 — Ngân Sách (thanh tiến độ + mũi tên ngày) & Báo Cáo (dự báo năm, lịch nhiệt, Thu–Chi/xu hướng danh mục, lịch sử Tài Sản Ròng) (2026-12-17)
- Test mới (10): `BudgetCalculatorTest` (nhịp chi Long, ngày đã qua, chi cha gồm con, ngân sách con dưới nhóm cha, chọn ngân sách theo `startAt`), `ReportCalculatorTest` (dự báo + cùng kỳ, mức nhiệt, Thu–Chi theo quý/tháng + cha/con, Tài Sản Ròng tính lùi).
- Đã chạy thử trên máy ảo, đo độ mượt cuộn bằng `dumpsys gfxinfo`.

### Bước 5 — AI Multi-Provider BYOK: Offline/Gemini/Claude, PiiMasker, tự phân loại, nhập nhiều khoản bằng câu/giọng nói (2026-12-17)
- Test mới (27): `PiiMaskerTest`, `AiOrchestratorTest` (429 → Offline + cooldown, 429 Gemini → Claude, chế độ Claude, exception, che PII + khôi phục tên, không gửi lịch sử), `LocalHeuristicAiProviderTest` (câu ví dụ 2 khoản, đơn vị tiền, chiều nợ, học từ lịch sử), `CloudResponseTest`, `SaveAiEntriesUseCaseTest`.
- Đã chạy thử trên máy ảo: thanh nhập AI → xem trước → Lưu tất cả; màn Trợ lý AI lưu/kiểm tra/xoá key.

### Bước 4 — Zero-Friction Capture: thông báo ngân hàng/SMS, OCR ảnh chụp, hàng đợi PENDING_NOTE + nhắc 21:30 (2026-12-17)
- Test mới (32): `BankParsersTest` (MBBank, VIB, ACB, MoMo + VCB, Techcombank, BIDV, ZaloPay, định tuyến SMS, bỏ quảng cáo), `BankRulesLoaderTest` (assets, ghi đè từ xa, từ chối tệp hỏng, làm sạch lời nhắn), `ReceiptTextParserTest`, `GenericNoteDetectorTest`, `CaptureTransactionUseCaseTest`, `ReminderScheduleTest`; `DedupCheckerTest` cập nhật cửa sổ 5 phút.
- Đã chạy thử trên máy ảo: SMS → giao dịch, chống trùng, duyệt thẻ, thông báo nhắc → màn duyệt, OCR ảnh chụp màn hình.

### Bước 3 — Giao diện cốt lõi: Tổng quan, Ví/Tiết Kiệm, Sổ Nợ, Thêm/Sửa giao dịch, Cài đặt (2026-12-17)
- Test mới (30): `MoneyTest`, `TransactionFiltersTest`, `DebtBookBuilderTest`, `NoteSuggesterTest`, `SaveTransactionUseCaseTest`, `RecordDebtRepaymentUseCaseTest`, `CategoryTreeTest`; fake dùng chung `FakeLedger`.
- Đã chạy thử luồng điều hướng trên máy ảo Android 15; sửa 3 lỗi giao diện (inset lồng nhau, nhãn thẻ bị cắt, nền dòng danh mục con).

### Bước 2 — Onboarding + Excel + Google Drive + Sao lưu .zip (2026-12-16)
- Đọc tệp mẫu: 996 giao dịch, 0 lỗi, 1 dòng lệch cột được tự sửa (dòng 995). Round-trip export → import khớp 100% (test).
- Hiệu chỉnh khảo sát Bước 0: sau khi sửa dòng lệch, có **96** mã `__transaction__` (không phải 97) và **4** dòng `__type__ = 2` (không phải 3) — số cũ đếm cột thô ở dòng lệch.
- Test mới: `RecordRowMapperTest`, `ExcelRoundTripTest`, `DedupCheckerTest`, `DriveRotationTest`, `BackupArchiveTest`, `CompleteOnboardingUseCaseTest`.

### Bước 1 — Khung dự án (mã viết trước, build lần đầu 2026-12-16)
- Room v1 đa hồ sơ, danh mục 2 cấp, Feature Flags, `default_categories.json`, `NetWorthCalculator`. Build trước đó chưa từng chạy được do D5.

### Bước 0 — Thiết lập quy tắc & tài liệu (2026-12-16)
- Khảo sát Excel: 1 sheet, header 11 cột chuẩn + cột `L` trống thừa; 996 dòng (2023-10-06 → 2026-12-16); 836 chi / 160 thu; tiền tệ chỉ `VND`; 5 ví; 30 danh mục; `Không Đưa Vào Báo Cáo` toàn 0; `Sự Kiện` trống.
- `__transaction__` (97 dòng) là khoá nhóm nối Cho Vay ↔ Thu Nợ; `__type__ = 2` (3 dòng) ở giao dịch mở khoản Cho Vay; `__person__` (25 dòng) là người vay.
- Phát hiện 1 dòng dữ liệu lệch cột (2026-12-15) → importer phải xử lý (D2).
