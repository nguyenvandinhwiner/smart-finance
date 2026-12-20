package vn.smartfinance.domain.finance

import vn.smartfinance.domain.model.TransactionSource
import java.security.MessageDigest

/** Định danh tối thiểu để so trùng một giao dịch trong cùng hồ sơ. */
data class DedupKey(val timestamp: Long, val amount: Long, val walletId: Long)

/** Số giao dịch + lần sửa mới nhất của một hồ sơ: đổi ⇒ có giao dịch thêm/sửa/xoá (D109). */
data class TransactionStamp(val count: Int, val lastUpdated: Long)

/** Giao dịch gần thời điểm cần so, kèm ghi chú + nguồn để đối chiếu nội dung chuyển khoản (D108). */
data class NearbyTransaction(val key: DedupKey, val note: String?, val source: TransactionSource)

/**
 * Chống ghi trùng cho mọi đường nhập tự động (CLAUDE.md §3).
 * - Import Excel: so khớp CHÍNH XÁC theo đa tập (multiset) — nhập lại cùng tệp không thêm dòng nào,
 *   nhưng 2 giao dịch giống hệt nhau có thật trong tệp vẫn được giữ đủ.
 * - Nguồn thông báo/OCR/AI: coi là trùng nếu cùng số tiền + ví trong cửa sổ ±5 phút (D20) — một khoản
 *   chuyển thường sinh cả thông báo app ngân hàng, SMS và ảnh chụp biên lai cách nhau vài phút.
 */
object DedupChecker {
    const val WINDOW_MILLIS = 5 * 60 * 1000L

    /**
     * Ảnh biên lai (D107): chụp/lưu có thể trễ vài phút so với thông báo, và ảnh không cho biết ví (biên lai in
     * ngân hàng NGƯỜI NHẬN) ⇒ so cùng số tiền trong ±15 phút ở MỌI ví.
     */
    const val OCR_WINDOW_MILLIS = 15 * 60 * 1000L

    /**
     * Trả về chỉ số các phần tử của [incoming] cần thêm mới.
     * Mỗi khoá đã có trong [existing] "tiêu" một lần xuất hiện của khoá đó trong [incoming].
     */
    fun filterNew(existing: Collection<DedupKey>, incoming: List<DedupKey>): List<Int> {
        val remaining = existing.groupingBy { it }.eachCount().toMutableMap()
        return incoming.indices.filter { index ->
            val left = remaining[incoming[index]] ?: 0
            if (left > 0) {
                remaining[incoming[index]] = left - 1
                false
            } else {
                true
            }
        }
    }

    /**
     * Trùng gần đúng cho nguồn tự động: cùng ví, cùng số tiền, lệch thời gian ≤ 5 phút.
     * [sameOrigin]: giao dịch vừa ghi từ CHÍNH nơi phát này với nội dung khác — một app ngân hàng không báo
     * một khoản hai lần bằng hai nội dung khác nhau, nên chúng không "che" giao dịch mới (2 khoản cùng số tiền
     * liên tiếp vẫn được ghi đủ); bản app + SMS của cùng một khoản vẫn bị coi là trùng (D104).
     */
    fun isNearDuplicate(
        candidate: DedupKey,
        existing: Collection<DedupKey>,
        sameOrigin: Collection<DedupKey> = emptyList(),
        anyWallet: Boolean = false,
        window: Long = WINDOW_MILLIS,
    ): Boolean {
        fun near(k: DedupKey) = (anyWallet || k.walletId == candidate.walletId) && k.amount == candidate.amount &&
            kotlin.math.abs(k.timestamp - candidate.timestamp) <= window
        return existing.count(::near) > sameOrigin.count(::near)
    }

    /** Băm nội dung cho nguồn thông báo: cùng nội dung (kể cả thông báo được đăng lại/gộp) ⇒ cùng hash. */
    fun contentHash(profileId: Long, source: TransactionSource, fingerprint: String): String =
        sha256("$profileId|${source.name}|$fingerprint")

    fun sha256(raw: String): String = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray())
        .joinToString("") { "%02x".format(it) }

    /**
     * Băm SHA-256 lưu vào `dedupHash` (unique theo hồ sơ) — chặn trùng ở tầng DB khi chạy song song.
     * [occurrence] phân biệt các giao dịch giống hệt nhau hợp lệ trong cùng một tệp.
     */
    fun hash(profileId: Long, key: DedupKey, source: TransactionSource, occurrence: Int = 0): String =
        sha256("$profileId|${key.amount}|${key.walletId}|${key.timestamp}|${source.name}|$occurrence")
}
