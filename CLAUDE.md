# QUY TẮC LÀM VIỆC & TIÊU CHUẨN KỸ THUẬT (CLAUDE.md)

> **Đầu mỗi phiên (hoặc sau `/clear`), đọc theo thứ tự — không cần đọc lại toàn bộ mã nguồn:**
> 1. `PROGRESS.md`: chỉ phần "Trạng thái hiện tại", "Phiên làm việc hiện tại" và các quyết định liên quan.
> 2. `docs/CODEMAP.md`: bảng "việc cần làm → file cần mở" + công thức thêm màn hình/cờ/bảng/ngân hàng/AI + checklist bảo mật.
> 3. Chỉ mở mục `ARCHITECTURE.md` liên quan tới việc đang làm (§3 Excel, §4 DB, §5.x mở rộng, §6 bảo mật).
> 4. Sau đó mở đúng các file CODEMAP chỉ ra. Nếu thêm/di chuyển file, cập nhật CODEMAP trong cùng lượt.
> Phát hành APK: `BUILD_APK.md`.

## 1. Thứ tự ưu tiên khi viết code
**Ổn định > Bảo mật > Ngắn gọn & Sạch > Hiệu năng.** Khi hai tiêu chí xung đột, tiêu chí đứng trước thắng.

### 1.1 Ổn định (không crash, nhất là khi chạy ngầm)
- Chỉ dùng thư viện bản stable (AndroidX/Jetpack, Hilt, Room, ML Kit, OkHttp…). Không alpha/beta/experimental trừ khi đã ghi lý do vào bảng quyết định trong `PROGRESS.md`.
- Mọi thao tác IO, mạng, OCR, parsing, đọc/ghi Excel, gọi AI phải trả về `Result<T>` (hoặc `sealed class AppResult`) với fallback rõ ràng. Không để exception thoát ra khỏi tầng `data`.
- Code chạy ngầm (`NotificationListenerService`, `WorkManager`, `BroadcastReceiver`) bọc `runCatching` ở điểm vào; lỗi chỉ được ghi nhận, không được làm chết service.
- Coroutine dùng `SupervisorJob` + `CoroutineExceptionHandler`; không dùng `GlobalScope`, không `!!`.

### 1.2 Bảo mật dữ liệu tài chính
- API Key (Gemini/Claude/…) và token lưu bằng Android Keystore (AES-GCM) qua `SecureKeyStore`; không hard-code, không đưa vào `BuildConfig`, không commit.
- **Không bao giờ log** API Key, số tài khoản/số thẻ, số dư, số tiền giao dịch gốc, họ tên thật, nội dung thông báo ngân hàng. Log chỉ qua wrapper `AppLogger` (tắt hoàn toàn ở release).
- Mọi dữ liệu gửi lên Cloud AI **bắt buộc** đi qua `PiiMasker` (che STK, số thẻ, SĐT, email, CCCD, tên người trong `__person__`) trước khi rời thiết bị. Có unit test cho `PiiMasker`.
- Backup lên Google Drive chỉ dùng scope `drive.appdata`/`drive.file`; file backup được mã hoá.
- `android:allowBackup="false"` hoặc quy tắc `dataExtractionRules` loại trừ DB và khoá.

### 1.3 Ngắn gọn & Sạch
- MVVM + Clean Architecture: `ui` (Compose) → `ViewModel` → `UseCase` (domain, Kotlin thuần) → `Repository` interface → `data` impl.
- Domain không phụ thuộc Android SDK. UI không gọi thẳng DAO/Repository.
- Hàm ≤ 40 dòng, file ≤ ~300 dòng; một class một trách nhiệm (SOLID).
- Không over-engineering: không tạo abstraction khi mới có 1 implementation, trừ các điểm mở rộng đã ghi trong `ARCHITECTURE.md` (Bank Plugin, AI Provider, Feature Flags).
- Không để code chết, TODO mơ hồ, hay comment lặp lại điều code đã nói.

## 2. Tư duy đa phương án (Multi-Option Decision)
Trước khi code module quan trọng (Database Schema, Import/Export Excel, Regex Parser ngân hàng, OCR, AI Orchestrator, biểu đồ Canvas, đồng bộ Drive, dịch vụ chạy ngầm):
1. Đề xuất nhanh **2–3 phương án** khả thi.
2. So sánh ngắn (bảng) theo: *Độ ổn định*, *Bảo mật*, *Hiệu năng/Pin*, *Khả năng mở rộng/chuyển giao*.
3. **Chọn phương án tối ưu**, nêu lý do trong 1–3 câu, chỉ viết code cho phương án đã chọn.
4. Ghi quyết định vào bảng "Quyết định kỹ thuật" trong `PROGRESS.md`.

## 3. Quy ước dữ liệu & Tương thích ngược
- Giữ nguyên ánh xạ **11 cột** của `finance_assist_records.xlsx` (chi tiết trong `ARCHITECTURE.md` §3): `Thời Gian`, `Số Tiền`, `Đơn Vị Tiền`, `Ví`, `Danh Mục`, `Không Đưa Vào Báo Cáo`, `Sự Kiện`, `Ghi Chú`, `__transaction__`, `__type__`, `__person__`. Export ra phải import lại được 100% (round-trip test).
- Tiền lưu dạng `Long` đơn vị nhỏ nhất (VND = đồng). Không dùng `Double` cho tiền.
- Mọi bảng Room có cột `profileId` (đa hồ sơ) và index phù hợp; `exportSchema = true`, schema JSON lưu trong `app/schemas/`; mỗi thay đổi schema phải có `Migration` + test migration.
- Mọi đường nhập giao dịch tự động (thông báo, OCR, AI, import) phải qua `DedupChecker` (hash: profileId + số tiền + ví + mốc thời gian ±5 phút + nguồn; xem D20).
- Code chạy ngầm tuân thủ giới hạn Android 13–16: không foreground service không cần thiết, dùng `WorkManager` có constraints, xin quyền `POST_NOTIFICATIONS` đúng lúc.

## 4. Kiểm soát chất lượng (Definition of Done)
Một bước **chỉ được coi là hoàn tất** khi:
1. `./gradlew testDebugUnitTest` → PASS (Windows: `.\gradlew.bat testDebugUnitTest`).
2. `./gradlew assembleDebug` → BUILD SUCCESSFUL, 0 lỗi biên dịch.
3. Logic mới (parser, masker, mapper Excel, use case) có unit test.
4. `PROGRESS.md` đã được cập nhật (xem §5).

Nếu lệnh thất bại: báo nguyên văn lỗi, sửa, chạy lại. Không được báo "xong" khi chưa chạy hoặc chạy chưa pass.

## 5. Cập nhật tiến độ (bắt buộc)
Trước khi kết thúc lượt trả lời có thay đổi code, cập nhật `PROGRESS.md`: trạng thái bước, mục **Đã làm / Đang làm / Việc tiếp theo**, kết quả build/test, và mọi quyết định kỹ thuật mới vào bảng quyết định.
