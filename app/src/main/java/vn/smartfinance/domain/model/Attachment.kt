package vn.smartfinance.domain.model

/** Ảnh đính kèm một giao dịch (hoá đơn, giấy vay…); [fileName] là tên tệp trong bộ nhớ riêng của app. */
data class Attachment(val id: Long, val transactionId: Long, val fileName: String)
