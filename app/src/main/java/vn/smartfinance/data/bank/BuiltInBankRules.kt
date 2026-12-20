package vn.smartfinance.data.bank

/**
 * Quy tắc có sẵn cho 8 ngân hàng/ví phổ biến. Mẫu thông báo dựa trên định dạng công khai phổ biến;
 * khi ngân hàng đổi định dạng, ghi đè bằng quy tắc cùng `bankId` trong tệp JSON (assets hoặc từ xa).
 */
object BuiltInBankRules {
    private const val AMT = """(?<amount>\d{1,3}(?:[.,]\d{3})+|\d+)"""
    private const val SIGN = """(?<sign>[+\-−])"""
    private const val ACC = """(?<acc>[\dxX*]+)"""

    /** "17/12/26 10:15", "17/12/2026 10:15:30" hoặc "10:15 17/12/2026". */
    private const val TIME = """(?<time>\d{2}/\d{2}/\d{2,4}\s+\d{2}:\d{2}(?::\d{2})?|\d{2}:\d{2}(?::\d{2})?\s+\d{2}/\d{2}/\d{4})"""
    private val TIME_FORMATS = listOf(
        "dd/MM/yyyy HH:mm:ss", "dd/MM/yyyy HH:mm", "dd/MM/yy HH:mm:ss", "dd/MM/yy HH:mm",
        "HH:mm:ss dd/MM/yyyy", "HH:mm dd/MM/yyyy",
    )

    private val WALLET_IN = listOf("nhan duoc", "da nhan", "nhan tien", "hoan tien")
    private val WALLET_OUT = listOf("thanh toan", "da chuyen", "chuyen tien", "rut tien")
    private const val WALLET_AMOUNT = """$SIGN?\s*$AMT\s*(?:d|vnd)\b"""
    private const val WALLET_PARTY = """\b(?:tu|den|cho|tai)\s+(?<name>[^.\n]{2,60}?)\s*(?:\.|\n|$)"""
    private const val WALLET_MESSAGE = """Loi nhan\s*:?\s*(?<msg>.+)"""

    val MB_BANK = BankRule(
        bankId = "mbbank", displayName = "MBBank",
        packageNames = listOf("com.mbmobile"), smsSenders = listOf("MBBank", "MB"),
        keywords = listOf("gd:"),
        amountPattern = """GD:\s*$SIGN\s*$AMT\s*VND""",
        timePattern = TIME, timeFormats = TIME_FORMATS,
        accountPattern = """TK\s*$ACC""",
        messagePattern = """ND:\s*(?<msg>.+)""",
    )

    val VIETCOMBANK = BankRule(
        bankId = "vietcombank", displayName = "Vietcombank",
        packageNames = listOf("com.VCB"), smsSenders = listOf("Vietcombank", "VCB"),
        keywords = listOf("so du tk"),
        amountPattern = """TK\s*VCB\s*[\dxX*]+\s*$SIGN\s*$AMT\s*VND""",
        timePattern = """(?<time>\d{2}-\d{2}-\d{4}\s+\d{2}:\d{2}:\d{2})""", timeFormats = listOf("dd-MM-yyyy HH:mm:ss"),
        accountPattern = """TK\s*VCB\s*$ACC""",
        messagePattern = """Ref\s+(?<msg>.+)""",
    )

    val TECHCOMBANK = BankRule(
        bankId = "techcombank", displayName = "Techcombank",
        packageNames = listOf("vn.com.techcombank.bb.app"), smsSenders = listOf("Techcombank", "TCB"),
        keywords = listOf("so tien"),
        amountPattern = """So tien\s*:?\s*$SIGN\s*(?:VND\s*)?$AMT""",
        timePattern = TIME, timeFormats = TIME_FORMATS,
        accountPattern = """(?:TK|Tai khoan)\s*:?\s*$ACC""",
        messagePattern = """Noi dung\s*:?\s*(?<msg>.+)""",
    )

    val VIB = BankRule(
        bankId = "vib", displayName = "VIB",
        packageNames = listOf("com.vib.myvib2", "com.vib.myvib"), smsSenders = listOf("VIB"),
        keywords = listOf("so du"),
        amountPattern = """TK\s*[\dxX*]+\s*:?\s*$SIGN\s*$AMT\s*VND""",
        timePattern = TIME, timeFormats = TIME_FORMATS,
        accountPattern = """TK\s*$ACC""",
        messagePattern = """(?:ND|Noi dung)\s*:\s*(?<msg>.+)""",
    )

    val ACB = BankRule(
        bankId = "acb", displayName = "ACB",
        packageNames = listOf("mobile.acb.com.vn"), smsSenders = listOf("ACB"),
        keywords = listOf("so du"),
        amountPattern = """TK\s*[\dxX*]+\s*\(VND\)\s*$SIGN\s*$AMT""",
        timePattern = TIME, timeFormats = TIME_FORMATS,
        accountPattern = """TK\s*$ACC""",
        messagePattern = """GD\s*:\s*(?<msg>.+)""",
    )

    val BIDV = BankRule(
        bankId = "bidv", displayName = "BIDV",
        packageNames = listOf("com.vnpay.bidv"), smsSenders = listOf("BIDV"),
        keywords = listOf("so du"),
        amountPattern = """tai\s+BIDV\s*$SIGN\s*$AMT\s*VND""",
        timePattern = TIME, timeFormats = TIME_FORMATS,
        accountPattern = """TK\s*$ACC""",
        messagePattern = """ND\s*:\s*(?<msg>.+)""",
    )

    val MOMO = BankRule(
        bankId = "momo", displayName = "MoMo",
        packageNames = listOf("com.mservice.momotransfer"),
        keywords = listOf("thanh cong", "nhan duoc", "da nhan", "da chuyen", "da thanh toan"),
        amountPattern = WALLET_AMOUNT, incomingKeywords = WALLET_IN, outgoingKeywords = WALLET_OUT,
        counterpartyPattern = WALLET_PARTY, messagePattern = WALLET_MESSAGE,
    )

    val ZALOPAY = BankRule(
        bankId = "zalopay", displayName = "ZaloPay",
        packageNames = listOf("vn.com.vng.zalopay"),
        keywords = listOf("thanh cong", "nhan duoc", "da nhan", "da chuyen", "da thanh toan"),
        amountPattern = WALLET_AMOUNT, incomingKeywords = WALLET_IN, outgoingKeywords = WALLET_OUT,
        counterpartyPattern = WALLET_PARTY, messagePattern = WALLET_MESSAGE,
    )

    val ALL: List<BankRule> = listOf(MB_BANK, VIETCOMBANK, TECHCOMBANK, VIB, ACB, BIDV, MOMO, ZALOPAY)

    /**
     * Mẫu chung cho ngân hàng chưa có quy tắc riêng (hoặc đã đổi định dạng) — xét SAU mọi quy tắc riêng (D96).
     * Chặt để tránh nhận nhầm: phải có chữ "số dư"/"SD:" VÀ số tiền có dấu +/− với phân cách hàng nghìn ("+500,000 VND").
     */
    val GENERIC = BankRule(
        bankId = "generic", displayName = "Ngân hàng khác",
        packageNames = emptyList(),
        keywords = listOf("so du", "sd:"),
        amountPattern = """$SIGN\s*(?:VND\s*)?(?<amount>\d{1,3}(?:[.,]\d{3})+)(?:[.,]\d{1,2}(?!\d))?""",
        timePattern = """(?<time>\d{2}[/-]\d{2}[/-]\d{2,4}\s+\d{2}:\d{2}(?::\d{2})?|\d{2}:\d{2}(?::\d{2})?\s+\d{2}/\d{2}/\d{4})""",
        timeFormats = TIME_FORMATS + listOf("dd-MM-yyyy HH:mm:ss", "dd-MM-yyyy HH:mm"),
        accountPattern = """\b(?:TK|Tai khoan)\s*(?:[A-Z]{2,5}\s*)?:?\s*(?<acc>[\dxX*]{4,})""",
        messagePattern = """\b(?:ND|Noi dung|Loi nhan|Ref)\b\s*:?\s*(?<msg>.+)""",
    )
}
