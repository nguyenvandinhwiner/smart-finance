package vn.smartfinance.domain.guide

/** Một mục của màn "Hướng dẫn sử dụng": vài câu giới thiệu + các bước làm. */
data class GuideSection(
    val id: String,
    val title: String,
    val summary: String,
    val steps: List<String>,
    val tip: String? = null,
)

/**
 * Nội dung hướng dẫn sử dụng (D111). Chữ hiển thị và lời đọc dùng chung một nguồn ⇒ sửa ở đây là
 * cả màn hình lẫn giọng đọc đều đổi theo. Tên nút/màn phải khớp nhãn thật trong app.
 */
object UserGuide {
    val sections: List<GuideSection> = listOf(
        GuideSection(
            id = "start",
            title = "Làm quen với ứng dụng",
            summary = "Smart Finance giúp bạn ghi thu chi, theo dõi ví, tiết kiệm, nợ và đầu tư ngay trên điện thoại.",
            steps = listOf(
                "Thanh dưới cùng có 5 ô: Tổng quan, Báo cáo, nút cộng ở giữa, Đầu tư và Cài đặt.",
                "Tab Tổng quan cho biết tài sản ròng, chi tiêu tháng này, ngân sách đã dùng và các giao dịch gần đây.",
                "Bấm vào ô Ví hoặc thẻ Tài sản ròng để xem chi tiết từng ví và biểu đồ theo tháng.",
                "Ngân sách, Sổ Nợ, Bảo mật và Dữ liệu nằm trong tab Cài đặt.",
            ),
        ),
        GuideSection(
            id = "add",
            title = "Thêm giao dịch",
            summary = "Nút tròn ở giữa thanh dưới là cách nhanh nhất để ghi một khoản thu hoặc chi.",
            steps = listOf(
                "Bấm nút cộng để mở màn Thêm giao dịch.",
                "Chọn Chi, Thu, Chuyển khoản hoặc Nợ, nhập số tiền. Có thể gõ tắt như 45k hoặc 1,5tr.",
                "Chọn ví, danh mục, ngày giờ, thêm ghi chú hoặc ảnh hoá đơn nếu cần, rồi bấm Lưu.",
                "Muốn sửa hoặc xoá, bấm vào giao dịch trong danh sách ở tab Tổng quan.",
            ),
            tip = "Vuốt nút giữa lên hoặc xuống để đổi giữa Thêm, Quét ảnh biên lai và Ghi âm giao dịch.",
        ),
        GuideSection(
            id = "voice",
            title = "Ghi bằng giọng nói hoặc một câu",
            summary = "Nói hoặc gõ tự nhiên, app tự tách số tiền và tự chọn danh mục.",
            steps = listOf(
                "Vuốt nút giữa tới Ghi âm giao dịch rồi bấm, sau đó nói, ví dụ: ăn phở 45 nghìn, đổ xăng 80 nghìn.",
                "Hoặc gõ câu vào ô nhập nhanh trên tab Tổng quan.",
                "Xem lại danh sách app đề xuất, sửa nếu cần, rồi bấm Lưu.",
            ),
            tip = "Một câu có thể chứa nhiều khoản, app sẽ tách thành nhiều giao dịch.",
        ),
        GuideSection(
            id = "capture",
            title = "Tự ghi từ thông báo ngân hàng",
            summary = "App đọc thông báo biến động số dư của ngân hàng và ví điện tử, tự ghi giao dịch cho bạn.",
            steps = listOf(
                "Vào Cài đặt, chọn Tuỳ chỉnh, rồi Thiết lập Quét tự động.",
                "Bấm cấp quyền Truy cập thông báo và bật cho Smart Finance.",
                "Đặt Pin của app ở chế độ Không hạn chế. Trên máy Xiaomi, bật thêm Tự khởi động.",
                "Mỗi tối lúc 21 giờ 30, app nhắc bạn duyệt các giao dịch tự ghi để thêm ghi chú.",
            ),
            tip = "Nếu app báo đã ngừng đọc thông báo, hãy tắt rồi bật lại quyền Truy cập thông báo.",
        ),
        GuideSection(
            id = "scan",
            title = "Quét ảnh biên lai chuyển khoản",
            summary = "App đọc chữ trên ảnh chụp màn hình chuyển khoản và tạo giao dịch.",
            steps = listOf(
                "Vuốt nút giữa tới Quét ảnh biên lai rồi bấm.",
                "Cho phép app xem ảnh khi được hỏi.",
                "Chọn quét ảnh Hôm nay hoặc 7 ngày qua, chờ app báo kết quả.",
            ),
            tip = "Khoản đã được ghi từ thông báo ngân hàng sẽ tự bỏ qua, không bị ghi đôi.",
        ),
        GuideSection(
            id = "wallet",
            title = "Ví và Tiết kiệm",
            summary = "Mỗi ví, thẻ hay sổ tiết kiệm có số dư riêng, tính từ các giao dịch.",
            steps = listOf(
                "Ở tab Tổng quan, bấm ô Ví để xem danh sách ví và sổ tiết kiệm.",
                "Bấm menu ba chấm của một ví để đổi tên, sửa số dư hoặc lưu trữ ví.",
                "Ở sổ tiết kiệm, nút Rút để rút một phần hoặc rút hết kèm tiền lãi; nút Tùy chọn để gửi thêm, sửa lãi suất, kỳ hạn hoặc gửi tiếp kỳ mới.",
                "Khi sổ đáo hạn, app nhắc trên màn chính để bạn tất toán hoặc gửi tiếp.",
            ),
        ),
        GuideSection(
            id = "budget",
            title = "Ngân sách và Sổ Nợ",
            summary = "Đặt hạn mức chi mỗi tháng và theo dõi ai đang nợ bạn.",
            steps = listOf(
                "Vào Cài đặt, chọn Ngân sách, đặt hạn mức cho từng danh mục.",
                "Thanh tiến độ đổi màu khi bạn chi gần hết hoặc vượt hạn mức; mũi tên chỉ vị trí của ngày hôm nay trong tháng.",
                "Vào Cài đặt, chọn Sổ Nợ và Cho Vay để thêm khoản nợ, ghi nhận trả nợ cho từng người.",
            ),
        ),
        GuideSection(
            id = "report",
            title = "Báo cáo và Thống kê",
            summary = "Xem tiền đi đâu, theo tháng hoặc theo năm.",
            steps = listOf(
                "Mở tab Báo cáo, chọn Theo tháng hoặc Theo năm.",
                "Xem biểu đồ Thu, Chi, tỷ lệ tiết kiệm và cơ cấu chi theo danh mục.",
                "Chạm vào một lát của biểu đồ tròn để xem các giao dịch thuộc lát đó.",
                "Bấm Thống kê Thu Chi để xem kỷ lục, nguồn thu và so sánh các mốc thời gian.",
            ),
        ),
        GuideSection(
            id = "invest",
            title = "Đầu tư và Tự do tài chính",
            summary = "Theo dõi chứng khoán, tiền mã hoá, vàng và lộ trình tự do tài chính.",
            steps = listOf(
                "Mở tab Đầu tư, thêm tài sản với số lượng và giá mua.",
                "Giá chứng khoán và tiền mã hoá được tự cập nhật khi có mạng; app hiện lãi lỗ của từng khoản.",
                "Vào Cài đặt, chọn Tự do tài chính để xem số tiền cần có và số năm còn lại.",
            ),
        ),
        GuideSection(
            id = "ai",
            title = "Trợ lý AI và Gợi ý thông minh",
            summary = "AI giúp phân loại giao dịch và gợi ý danh mục, ngân sách hợp với cách bạn chi tiêu.",
            steps = listOf(
                "Vào Cài đặt, chọn Tuỳ chỉnh, rồi Trợ lý AI. Chọn nhà cung cấp và dán API Key của bạn.",
                "Không có API Key, app vẫn dùng chế độ Offline ngay trên máy.",
                "Vào Cài đặt, chọn Gợi ý thông minh để nhận đề xuất danh mục và ngân sách.",
            ),
            tip = "Trước khi gửi lên AI, app tự che số tài khoản, số thẻ, số điện thoại và tên người.",
        ),
        GuideSection(
            id = "data",
            title = "Sao lưu và Dữ liệu",
            summary = "Giữ dữ liệu an toàn khi đổi máy hoặc cài lại app.",
            steps = listOf(
                "Vào Cài đặt, chọn Dữ liệu để nhập hoặc xuất tệp Excel.",
                "Đăng nhập Google để sao lưu lên Google Drive; app tự đồng bộ 15 phút sau khi có giao dịch mới.",
                "Muốn đẩy giao dịch lên Google Sheets, xem mục Đồng bộ Google Sheets trong màn Quét tự động.",
            ),
        ),
        GuideSection(
            id = "security",
            title = "Bảo mật",
            summary = "Khoá app để người khác không xem được số liệu của bạn.",
            steps = listOf(
                "Vào Cài đặt, chọn Bảo mật, đặt mã PIN.",
                "Bật mở khoá bằng vân tay nếu máy hỗ trợ.",
                "App tự khoá khi bạn rời khỏi app.",
            ),
            tip = "Hãy nhớ mã PIN và thường xuyên sao lưu lên Google Drive.",
        ),
    )

    fun section(id: String): GuideSection? = sections.firstOrNull { it.id == id }
}
