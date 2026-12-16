package vn.smartfinance.domain.model

/** 4 lớp tài sản đầu tư (lưu TEXT theo tên hằng — không đổi tên khi chưa có Migration). */
enum class AssetClass(val label: String, val unitLabel: String) {
    STOCK("Chứng khoán", "cổ phiếu"),
    SAVING("Tiết kiệm", ""),
    GOLD("Vàng", "chỉ"),
    CRYPTO("Crypto", "coin"),
    ;

    /** Lớp định giá theo thị trường (số lượng × giá); Tiết kiệm tính theo lãi suất. */
    val isMarket: Boolean get() = this != SAVING
}

/**
 * Một tài sản đầu tư người dùng tự nhập/cập nhật.
 * - Chứng khoán / Vàng / Crypto: giá trị = [quantityMicros] / 1_000_000 × [unitPrice].
 * - Tiết kiệm (sổ ngoài app): giá trị = gốc [costBasis] + lãi đơn [interestRateBps] tính từ [startAt] tới hôm nay
 *   (dừng ở ngày đáo hạn nếu có [termMonths]).
 */
data class Investment(
    val id: Long = 0,
    val profileId: Long,
    val assetClass: AssetClass,
    val name: String,
    /** Số lượng × 1_000_000 (0,5 BTC = 500_000); 0 với Tiết kiệm. */
    val quantityMicros: Long = 0,
    /** Giá hiện tại của MỘT đơn vị (đồng). */
    val unitPrice: Long = 0,
    /** Vốn đã bỏ ra (đồng); với Tiết kiệm là tiền gốc. */
    val costBasis: Long,
    /** Lãi suất năm theo điểm cơ bản (6,5% = 650). */
    val interestRateBps: Int = 0,
    val startAt: Long,
    val termMonths: Int = 0,
    val note: String? = null,
    val updatedAt: Long,
)
