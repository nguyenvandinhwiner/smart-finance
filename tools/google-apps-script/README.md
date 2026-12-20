# Đồng bộ giao dịch lên Google Sheets (Apps Script Webhook)

## 1. Tạo Sheet và dán mã
1. Google Drive → thư mục `tai chinh va dau tu/tai chinh ca nhan` → **Mới → Google Trang tính** (vd đặt tên `Smart Finance - Giao dich`).
2. Trong Sheet: **Tiện ích mở rộng → Apps Script**. Xoá nội dung mặc định, dán toàn bộ `Code.gs`, bấm 💾 Lưu.
3. (Khuyên dùng) **Cài đặt dự án ⚙ → Thuộc tính tập lệnh → Thêm**: `SF_TOKEN` = một chuỗi ngẫu nhiên dài (vd 32 ký tự). Chỉ app gửi đúng mã này mới ghi được.

## 2. Deploy dạng Web App
1. **Triển khai → Triển khai mới** → biểu tượng ⚙ chọn **Ứng dụng web**.
2. *Thực thi với tư cách*: **Tôi** · *Người có quyền truy cập*: **Bất kỳ ai** (*Anyone*).
3. **Triển khai** → cấp quyền cho tài khoản Google của bạn (màn "Google chưa xác minh ứng dụng" → *Nâng cao* → *Đi tới …*).
4. Sao chép **URL ứng dụng web** (dạng `https://script.google.com/macros/s/…/exec`). Mở URL trên trình duyệt phải thấy `{"status":"ok",…}`.

## 3. Nhập vào app
Cài Đặt → **Quét tự động** → mục **Đồng bộ Google Sheets**: dán URL + mã `SF_TOKEN` → **Lưu**. Giao dịch mới bắt từ thông báo sẽ lên tab năm (vd `2026`) khi có mạng; bấm **Đồng bộ ngay** để gửi lại các dòng lỗi.

## Lưu ý
- Sửa `Code.gs` xong phải **Triển khai → Quản lý triển khai → ✏ → Phiên bản: Mới** thì URL cũ mới chạy mã mới.
- URL Web App là bí mật: ai có nó (và mã, nếu đặt) đều ghi được vào Sheet. App lưu cả hai mã hoá bằng Android Keystore.
- `Tin_nhan_goc` đã che số tài khoản/thẻ/SĐT/số dư trước khi gửi; app xoá bản trên máy ngay khi đồng bộ xong.
