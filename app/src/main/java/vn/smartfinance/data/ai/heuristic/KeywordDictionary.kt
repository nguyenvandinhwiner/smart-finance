package vn.smartfinance.data.ai.heuristic

/**
 * Từ khoá (không dấu, theo từ) → tên danh mục trong bộ mẫu `default_categories.json`.
 * Khi nhiều từ khoá khớp, từ khoá DÀI NHẤT thắng ("tra sua" thắng "tra").
 */
internal object KeywordDictionary {

    val EXPENSE: Map<String, String> = buildMap {
        put("Ăn Uống", "banh mi, com, pho, bun, chao, mien, xoi, tra sua, tra da, cafe, ca phe, cf, an sang, an trua, an toi, an vat, an com, an che, che, kem, nuoc mia, sinh to, highlands, starbucks, phuc long, kfc, lotteria, jollibee, pizza, grabfood, shopeefood, baemin, nha hang, quan an, do an, an uong, bia, nhau, lau, nuong, banh")
        put("Đi Lại", "futa, futabuslines, phuong trang, vexere, grab, be, gojek, xanh sm, taxi, xang, do xang, gui xe, ve xe, ve tau, vetc, epass, rua xe, xe bus, xe buyt, xe om, sua xe, thay nhot")
        put("Đi Chợ & Siêu Thị", "di cho, sieu thi, winmart, vinmart, coopmart, co op, bach hoa xanh, bhx, lotte mart, aeon, emart, circle k, family mart, ministop, rau, thit, ca, trung, gao")
        put("Hoá Đơn", "tien dien, evn, tien nuoc, internet, wifi, fpt telecom, vnpt, viettel, mobifone, vinaphone, nap dien thoai, nap the dien thoai, cuoc dien thoai, tien nha, thue nha, phi quan ly, truyen hinh, hoa don")
        put("Bác Sĩ", "thuoc, nha thuoc, pharmacity, long chau, an khang, benh vien, phong kham, kham benh, bac si, nha khoa, xet nghiem")
        put("Thời Trang", "quan ao, ao, quan, giay, dep, tui xach, uniqlo, zara, shop thoi trang")
        put("Đồ Tiện Ích", "shopee, lazada, tiki, dien may xanh, the gioi di dong, do gia dung, do dung")
        put("Giải Trí", "netflix, spotify, youtube premium, xem phim, cgv, lotte cinema, bhd, game, steam, karaoke, ve concert")
        put("Du Lịch", "khach san, booking, agoda, traveloka, ve may bay, vietjet, vietnam airlines, bamboo airways, du lich, homestay, resort")
        put("Liên Hoan", "lien hoan, sinh nhat, tiec, moi an, moi nuoc, khao")
        put("Quà Tặng", "mua qua, tang qua, qua tang, qua sinh nhat, hoa tuoi")
        put("Hiếu/ Hỷ", "dam cuoi, dam ma, dam gio, mung cuoi, phong bi cuoi, vieng")
        put("Từ Thiện", "tu thien, quyen gop, ung ho")
        put("Học Tập", "hoc phi, sach, khoa hoc, udemy, coursera, hoc them")
        put("Cá Nhân", "cat toc, goi dau, my pham, spa, gym, nail")
        put("Phí & Lệ Phí", "phi thuong nien, phi dich vu, phi duy tri, le phi, phi sms")
        put("Biếu Bố Mẹ", "bieu bo me, gui bo me, bieu me, bieu bo, cho bo me")
        put("Bảo Trì & Sửa Chữa", "sua chua, bao tri, sua dien, sua nuoc, sua may")
    }.flatten()

    val INCOME: Map<String, String> = buildMap {
        put("Lương", "luong, salary, tien luong")
        put("Thưởng", "thuong, bonus, thuong tet")
        put("Lãi Suất", "lai suat, tien lai, lai tiet kiem, tra lai")
        put("Tiền Phong Bì", "li xi, lixi, mung tuoi, phong bi")
        put("Thu Nhập Khác", "hoan tien, refund, cashback, ban do")
    }.flatten()

    /** Từ khoá khớp dài nhất trong [words] (đã qua [HeuristicText.words]) → tên danh mục. */
    fun match(words: String, income: Boolean): String? =
        (if (income) INCOME else EXPENSE).entries
            .filter { HeuristicText.containsPhrase(words, it.key) }
            .maxByOrNull { it.key.length }?.value

    private fun Map<String, String>.flatten(): Map<String, String> =
        entries.flatMap { (category, keys) -> keys.split(",").map { it.trim() to category } }.toMap()
}
