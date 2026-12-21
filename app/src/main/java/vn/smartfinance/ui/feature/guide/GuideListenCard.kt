package vn.smartfinance.ui.feature.guide

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import vn.smartfinance.domain.guide.GuideNarration
import vn.smartfinance.ui.components.ChoiceChips
import vn.smartfinance.ui.components.SectionCard

private val SPEEDS = listOf(0.8f to "Chậm", 1f to "Vừa", 1.25f to "Nhanh")

/** Thẻ đầu màn Hướng dẫn: nghe toàn bộ, chọn tốc độ đọc, báo khi máy thiếu giọng tiếng Việt. */
@Composable
internal fun ListenCard(speaker: VietnameseSpeaker) {
    SectionCard("Nghe hướng dẫn bằng tiếng Việt") {
        when (speaker.status) {
            SpeakerStatus.LOADING -> Hint("Đang chuẩn bị giọng đọc…")
            SpeakerStatus.READY -> ReadyControls(speaker)
            SpeakerStatus.NO_VIETNAMESE -> MissingVoice(speaker)
            SpeakerStatus.UNAVAILABLE -> Hint(
                "Máy chưa có bộ đọc văn bản (Text-to-Speech). Bạn vẫn đọc được hướng dẫn bên dưới; " +
                    "muốn nghe, hãy cài \"Dịch vụ lời nói của Google\" từ CH Play rồi mở lại màn này.",
            )
        }
    }
}

@Composable
private fun ReadyControls(speaker: VietnameseSpeaker) {
    var speed by rememberSaveable { mutableFloatStateOf(1f) }
    Hint("Bấm Nghe toàn bộ hoặc biểu tượng loa ở từng mục. Câu đang đọc được tô sáng.")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (speaker.current == null) {
            Button(onClick = { speaker.setSpeed(speed); speaker.play(GuideNarration.all()) }) {
                Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(6.dp))
                Text("Nghe toàn bộ")
            }
        } else {
            OutlinedButton(onClick = speaker::stop) {
                Icon(Icons.Outlined.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(6.dp))
                Text("Dừng đọc")
            }
        }
    }
    Text("Tốc độ đọc", style = MaterialTheme.typography.labelLarge)
    ChoiceChips(SPEEDS, speed) { speed = it; speaker.setSpeed(it) }
}

@Composable
private fun MissingVoice(speaker: VietnameseSpeaker) {
    val context = LocalContext.current
    var failed by rememberSaveable { mutableStateOf(false) }
    Hint(
        "Máy chưa tải giọng đọc tiếng Việt (hoặc đang mất mạng). Bấm nút dưới, tải giọng Tiếng Việt " +
            "để nghe không cần mạng, rồi quay lại màn này.",
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { failed = !speaker.openVoiceInstaller(context) }) { Text("Cài giọng tiếng Việt") }
        TextButton(onClick = speaker::recheckVoice) { Text("Thử lại") }
    }
    if (failed) Hint("Không mở được trang cài giọng đọc. Vào Cài đặt máy › Ngôn ngữ › Chuyển văn bản thành giọng nói để tải.")
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
