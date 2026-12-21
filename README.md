<p align="center"><img src="docs/brand/logo.svg" width="96" alt="Smart Finance"></p>

# Smart Finance

Ứng dụng Android quản lý chi tiêu cá nhân. Dữ liệu lưu trên điện thoại của bạn, không có máy chủ, không quảng cáo.

**[⬇ Tải APK mới nhất](https://github.com/nguyenvandinhwiner/smart-finance/releases/latest)** · [Chính sách quyền riêng tư](https://nguyenvandinhwiner.github.io/smart-finance-privacy/privacy.html)

## Tính năng
- Ghi thu chi, nhiều ví, ngân sách, sổ nợ & cho vay, đầu tư (chứng khoán, tiết kiệm, vàng, crypto) và lộ trình FIRE.
- Tự nhận giao dịch từ thông báo ngân hàng và ảnh biên lai (xử lý ngay trên máy), có chống ghi trùng.
- Nhập nhanh bằng câu hoặc giọng nói; AI phân loại (tuỳ chọn, dùng API key Gemini/Claude của bạn, che thông tin cá nhân trước khi gửi).
- Báo cáo, biểu đồ, tổng tài sản ròng.
- Nhập/xuất Excel; sao lưu mã hoá và đồng bộ lên Google Drive của chính bạn.
- Hướng dẫn sử dụng có giọng đọc tiếng Việt.

## Cài đặt
1. Mở trang [Releases](https://github.com/nguyenvandinhwiner/smart-finance/releases/latest), tải tệp `SmartFinance-x.y.z.apk`.
2. Mở tệp → cho phép "Cài ứng dụng không rõ nguồn" cho trình duyệt/Files → **Cài đặt**.
3. Play Protect có thể cảnh báo vì app không đến từ Play Store → **Vẫn cài đặt**.
4. Bản mới: trong app vào **Cài đặt → Kiểm tra phiên bản mới**.

Yêu cầu Android 8.0 trở lên.

## Quyền riêng tư
- Toàn bộ dữ liệu tài chính nằm trên máy; API key được mã hoá bằng Android Keystore.
- Google Drive chỉ dùng quyền `drive.file` (app chỉ thấy các tệp do nó tạo).
- Chi tiết: [Chính sách quyền riêng tư](https://nguyenvandinhwiner.github.io/smart-finance-privacy/privacy.html).

## Dành cho lập trình viên
Kotlin · Jetpack Compose · Hilt · Room · WorkManager · ML Kit. Kiến trúc: [ARCHITECTURE.md](ARCHITECTURE.md) · Bản đồ mã: [docs/CODEMAP.md](docs/CODEMAP.md) · Build & phát hành: [BUILD_APK.md](BUILD_APK.md).

```powershell
$env:JAVA_HOME = "C:\Android\jdk-17"
.\gradlew.bat testDebugUnitTest assembleDebug
```

Góp ý, báo lỗi: mở [Issue](https://github.com/nguyenvandinhwiner/smart-finance/issues).
