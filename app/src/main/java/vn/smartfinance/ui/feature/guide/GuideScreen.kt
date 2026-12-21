package vn.smartfinance.ui.feature.guide

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import vn.smartfinance.domain.guide.GuideNarration
import vn.smartfinance.domain.guide.GuidePart
import vn.smartfinance.domain.guide.GuideSection
import vn.smartfinance.domain.guide.UserGuide
import vn.smartfinance.ui.components.BackTopBar

/** Màn "Hướng dẫn sử dụng": các mục có thể mở/thu gọn, mỗi mục có nút nghe thuyết minh tiếng Việt (D111). */
@Composable
fun GuideScreen(onBack: () -> Unit) {
    val speaker = rememberVietnameseSpeaker()
    val sections = UserGuide.sections
    val expanded = remember { mutableStateListOf(sections.first().id) }
    val listState = rememberLazyListState()
    val readingSection = speaker.current?.sectionId
    // Đang đọc tới mục nào thì mở mục đó và cuộn tới (mục 0 của danh sách là thẻ Nghe hướng dẫn).
    LaunchedEffect(readingSection) {
        val id = readingSection ?: return@LaunchedEffect
        if (id !in expanded) expanded.add(id)
        listState.animateScrollToItem(sections.indexOfFirst { it.id == id } + 1)
    }
    Scaffold(topBar = { BackTopBar("Hướng dẫn sử dụng", "Cài đặt", onBack) }) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier.padding(padding),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { ListenCard(speaker) }
            itemsIndexed(sections, key = { _, s -> s.id }) { index, section ->
                SectionItem(
                    number = index + 1,
                    section = section,
                    isOpen = section.id in expanded,
                    reading = speaker.current?.takeIf { it.sectionId == section.id }?.part,
                    canSpeak = speaker.status == SpeakerStatus.READY,
                    onToggle = { if (!expanded.remove(section.id)) expanded.add(section.id) },
                    onListen = {
                        if (readingSection == section.id) speaker.stop() else speaker.play(GuideNarration.utterances(section))
                    },
                )
            }
        }
    }
}

@Composable
private fun SectionItem(
    number: Int,
    section: GuideSection,
    isOpen: Boolean,
    reading: GuidePart?,
    canSpeak: Boolean,
    onToggle: () -> Unit,
    onListen: () -> Unit,
) {
    val active = reading != null
    Card(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(if (active) 2.dp else 1.dp, if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onToggle).padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("$number. ${section.title}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            if (canSpeak) {
                IconButton(onClick = onListen) {
                    Icon(
                        if (active) Icons.Outlined.Stop else Icons.AutoMirrored.Outlined.VolumeUp,
                        contentDescription = if (active) "Dừng đọc" else "Nghe mục ${section.title}",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            Icon(
                if (isOpen) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                contentDescription = if (isOpen) "Thu gọn" else "Mở rộng",
                modifier = Modifier.padding(12.dp),
            )
        }
        if (isOpen) SectionBody(section, reading)
    }
}

@Composable
private fun SectionBody(section: GuideSection, reading: GuidePart?) {
    Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Highlight(reading == GuidePart.Intro) {
            Text(section.summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        section.steps.forEachIndexed { i, step ->
            Highlight(reading == GuidePart.Step(i)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("${i + 1}", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    Text(step, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        section.tip?.let { tip ->
            Highlight(reading == GuidePart.Tip) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.Lightbulb, contentDescription = "Mẹo", tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(20.dp))
                    Text(tip, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/** Tô nền câu đang được đọc để người nghe dõi theo. */
@Composable
private fun Highlight(on: Boolean, content: @Composable () -> Unit) {
    val shape = MaterialTheme.shapes.small
    Column(
        Modifier.fillMaxWidth().clip(shape)
            .then(if (on) Modifier.background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)) else Modifier)
            .padding(6.dp),
    ) { content() }
}
