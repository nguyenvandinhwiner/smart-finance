package vn.smartfinance.ui.feature.lock

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import vn.smartfinance.domain.security.AppLockPolicy

private val KEY_SIZE = 72.dp
private const val DELETE = "⌫"
private const val SUBMIT = "OK"
private val KEYS = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", DELETE, "0", SUBMIT)

/**
 * Bàn phím nhập mã PIN dùng chung cho màn khoá và màn Bảo mật. Mã dài 4–8 số nên có phím OK thay vì tự gửi
 * khi đủ số (không phải lưu độ dài mã). Gửi xong tự xoá ô nhập.
 */
@Composable
fun PinPad(
    title: String,
    subtitle: String?,
    error: String?,
    busy: Boolean,
    enabled: Boolean,
    onSubmit: (String) -> Unit,
    modifier: Modifier = Modifier,
    footer: @Composable () -> Unit = {},
) {
    var pin by rememberSaveable { mutableStateOf("") }
    Column(
        modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        subtitle?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 320.dp).padding(top = 8.dp))
        }
        Spacer(Modifier.height(28.dp))
        PinDots(pin.length)
        Box(Modifier.height(48.dp), contentAlignment = Alignment.Center) {
            when {
                busy -> CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                error != null -> Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center)
            }
        }
        Keypad(enabled = enabled && !busy) { key ->
            when (key) {
                DELETE -> pin = pin.dropLast(1)
                SUBMIT -> if (pin.length >= AppLockPolicy.MIN_PIN) { onSubmit(pin); pin = "" }
                else -> if (pin.length < AppLockPolicy.MAX_PIN) pin += key
            }
        }
        Spacer(Modifier.height(16.dp))
        footer()
    }
}

@Composable
private fun PinDots(count: Int) {
    val slots = maxOf(AppLockPolicy.MIN_PIN, count)
    Row(
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.semantics { contentDescription = "Đã nhập $count chữ số" },
    ) {
        repeat(slots) { i ->
            val filled = i < count
            Box(
                Modifier.size(14.dp).clip(CircleShape)
                    .background(if (filled) MaterialTheme.colorScheme.primary else Color.Transparent)
                    .border(1.5.dp, if (filled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape),
            )
        }
    }
}

@Composable
private fun Keypad(enabled: Boolean, onKey: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        KEYS.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                row.forEach { key -> Key(key, enabled) { onKey(key) } }
            }
        }
    }
}

@Composable
private fun Key(key: String, enabled: Boolean, onClick: () -> Unit) {
    val digit = key.length == 1 && key[0].isDigit()
    val label = when (key) {
        DELETE -> "Xoá"
        SUBMIT -> "Xác nhận"
        else -> key
    }
    Box(
        Modifier.size(KEY_SIZE).clip(CircleShape)
            .background(if (digit) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent)
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            key,
            style = if (digit) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleMedium,
            color = if (key == SUBMIT) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        )
    }
}
