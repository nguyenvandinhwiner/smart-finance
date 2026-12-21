# HƯỚNG DẪN BUILD & PHÁT HÀNH APK SMART FINANCE

Hai loại APK:

| Loại | Lệnh | Tệp tạo ra | Dùng khi |
|---|---|---|---|
| Debug | `.\gradlew.bat assembleDebug` | `app\build\outputs\apk\debug\app-debug.apk` | Thử nhanh trên máy mình. Chậm hơn và nặng hơn (~55 MB) |
| Release (đã ký) | `.\gradlew.bat assembleRelease` | `app\build\outputs\apk\release\app-release.apk` (thiếu khoá ký thì là `app-release-unsigned.apk`, không cài được) | Gửi cho gia đình, bạn bè. Nhỏ hơn (~43 MB), nhanh hơn (R8) |

## 1. Chuẩn bị (một lần)
- JDK 17 và Android SDK (máy này: `C:\Android\jdk-17`, `C:\Android\Sdk`; `local.properties` đã trỏ `sdk.dir`).
- Mở PowerShell tại thư mục dự án và đặt JDK cho phiên:

```powershell
$env:JAVA_HOME = "C:\Android\jdk-17"
```

## 2. Tạo khoá ký (một lần, GIỮ KỸ)
Mọi bản cập nhật về sau **phải ký bằng cùng một khoá**, nếu không Android sẽ từ chối cài đè (người dùng phải gỡ app và mất dữ liệu chưa sao lưu).

```powershell
& "$env:JAVA_HOME\bin\keytool.exe" -genkeypair -v -keystore smartfinance-release.jks -alias smartfinance -keyalg RSA -keysize 4096 -validity 10000
```

Tạo tệp `keystore.properties` ở thư mục gốc dự án (đã có trong `.gitignore`, **không commit, không gửi ai**):

```properties
storeFile=smartfinance-release.jks
storePassword=<mật khẩu kho>
keyAlias=smartfinance
keyPassword=<mật khẩu khoá>
```

Khoá mới ⇒ SHA-1 mới: thêm một OAuth Client loại **Android** (package `vn.smartfinance` + SHA-1 của khoá release, lấy bằng `keytool -list -v -keystore smartfinance-release.jks -alias smartfinance`) tại Google Auth Platform → Clients, nếu không bản release sẽ không đăng nhập Google Drive được.

Sao lưu `smartfinance-release.jks` + 2 mật khẩu vào nơi an toàn (USB/ổ cứng ngoài, trình quản lý mật khẩu). Không có `keystore.properties` thì `assembleRelease` vẫn chạy nhưng tạo APK **chưa ký** (không cài được).

## 3. Mỗi lần phát hành
1. Tăng phiên bản trong `app/build.gradle.kts`: `versionCode` +1 (bắt buộc lớn hơn bản cũ) và `versionName` (vd `1.0.0` → `1.1.0`).
2. Kiểm tra và build:

```powershell
.\gradlew.bat testDebugUnitTest assembleRelease
```

3. Đổi tên tệp cho dễ nhận: `app-release.apk` → `SmartFinance-1.1.0.apk`.

## 4. Gửi cho người thân qua GitHub Releases (để app tự báo bản mới)
1. Tạo kho GitHub (có thể chỉ chứa ghi chú phát hành; **kho phải công khai** để app đọc được không cần token). Ghi tên kho vào `gradle.properties`:

```properties
smartfinance.updateRepo=ten-ban/smart-finance
```

(build lại để giá trị vào app; người dùng cũng có thể tự nhập tên kho trong Cài Đặt → Kiểm tra phiên bản mới.)

2. Trên GitHub: Releases → Draft a new release → tag **`v` + versionName** (vd `v1.1.0`) → viết thay đổi bằng tiếng Việt → kéo thả tệp `.apk` vào → Publish. Có thể dùng `gh`:

```powershell
gh release create v1.1.0 .\SmartFinance-1.1.0.apk --repo ten-ban/smart-finance --title "Smart Finance 1.1.0" --notes "Thêm …; sửa …"
```

3. Người dùng mở app → Khác → Cài Đặt → **Kiểm tra phiên bản mới** → **Tải APK** → mở tệp vừa tải → Cài đặt (cài đè, dữ liệu giữ nguyên).

## 5. Cài lần đầu trên điện thoại người thân
1. Gửi tệp `.apk` (Zalo, Drive, cáp USB…) hoặc link GitHub Release.
2. Mở tệp → Android hỏi "Cài ứng dụng không rõ nguồn" → cho phép **riêng ứng dụng đang mở tệp** (Zalo/Files/Chrome) → Cài đặt.
3. Play Protect có thể cảnh báo vì app không đến từ Play Store → "Vẫn cài đặt".
4. Khuyên người dùng bật Sao lưu Google Drive (Khác → Dữ Liệu) để không mất dữ liệu khi đổi máy.

## 6. Lỗi thường gặp
| Hiện tượng | Cách xử lý |
|---|---|
| "Ứng dụng chưa được cài đặt" khi cài đè | Bản mới ký bằng khoá khác, hoặc `versionCode` không lớn hơn ⇒ dùng đúng `.jks`, tăng `versionCode` |
| "Gói có vẻ không hợp lệ" | APK chưa ký (thiếu `keystore.properties`) hoặc tải chưa xong |
| App báo "Kho chưa có bản phát hành nào" | Sai tên kho, kho riêng tư, hoặc release đang ở dạng Draft |
| "GitHub tạm giới hạn lượt kiểm tra" | API công khai giới hạn 60 lượt/giờ mỗi IP, thử lại sau |
| Build lỗi `SSL`/tải thư viện | Mạng công ty chặn chứng chỉ: đặt `$env:JAVA_TOOL_OPTIONS="-Djavax.net.ssl.trustStoreType=Windows-ROOT"` |
