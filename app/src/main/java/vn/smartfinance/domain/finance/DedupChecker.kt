package vn.smartfinance.domain.finance

import vn.smartfinance.domain.model.TransactionSource
import java.security.MessageDigest

/** Định danh tối thiểu để so trùng một giao dịch trong cùng hồ sơ. */
data class DedupKey(val timestamp: Long, val amount: Long, val walletId: Long)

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

    /** Trùng gần đúng cho nguồn tự động: cùng ví, cùng số tiền, lệch thời gian ≤ 5 phút. */
    fun isNearDuplicate(candidate: DedupKey, existing: Collection<DedupKey>): Boolean = existing.any {
        it.walletId == candidate.walletId && it.amount == candidate.amount &&
            kotlin.math.abs(it.timestamp - candidate.timestamp) <= WINDOW_MILLIS
    }

    /**
     * Băm SHA-256 lưu vào `dedupHash` (unique theo hồ sơ) — chặn trùng ở tầng DB khi chạy song song.
     * [occurrence] phân biệt các giao dịch giống hệt nhau hợp lệ trong cùng một tệp.
     */
    fun hash(profileId: Long, key: DedupKey, source: TransactionSource, occurrence: Int = 0): String {
        val raw = "$profileId|${key.amount}|${key.walletId}|${key.timestamp}|${source.name}|$occurrence"
        return MessageDigest.getInstance("SHA-256").digest(raw.toByteArray())
            .joinToString("") { "%02x".format(it) }
    }
}
