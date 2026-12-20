package vn.smartfinance.ui.components

/** Chữ cái đầu của tối đa 2 từ ("A Toàn" ⇒ "AT") cho ảnh đại diện chữ; tên trống ⇒ "?". */
fun initials(name: String): String =
    name.trim().split(Regex("\\s+")).filter(String::isNotEmpty).take(2).joinToString("") { it.take(1).uppercase() }.ifEmpty { "?" }
