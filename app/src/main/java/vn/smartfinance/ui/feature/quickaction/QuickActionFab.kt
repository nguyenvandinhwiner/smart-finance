package vn.smartfinance.ui.feature.quickaction

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

val QuickAction.icon: ImageVector
    get() = when (this) {
        QuickAction.ADD -> Icons.Filled.Add
        QuickAction.SCAN -> Icons.Filled.DocumentScanner
        QuickAction.VOICE -> Icons.Filled.Mic
    }

/**
 * Nút tròn giữa thanh dưới: vuốt lên/xuống trên nút để đổi giữa Thêm (+) · Quét ảnh · Ghi âm, chạm để làm.
 * Ba chấm dưới icon cho biết đang ở thao tác nào; đổi thao tác thì hiện tên ngắn phía trên nút.
 */
@Composable
fun QuickActionFab(selected: QuickAction, onSelect: (QuickAction) -> Unit, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val haptics = LocalHapticFeedback.current
    val stepPx = with(LocalDensity.current) { STEP.toPx() }
    var dragged by remember { mutableFloatStateOf(0f) }
    var hintVisible by remember { mutableStateOf(false) }
    LaunchedEffect(selected) {
        if (!hintVisible && selected == QuickAction.ADD) return@LaunchedEffect
        hintVisible = true
        delay(HINT_MILLIS)
        hintVisible = false
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        // offset không đổi kích thước Box ⇒ nhãn nổi phía trên nút mà không đẩy nút xuống.
        AnimatedVisibility(hintVisible, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.TopCenter).offset(y = HINT_OFFSET)) {
            Text(
                selected.label,
                color = MaterialTheme.colorScheme.inverseOnSurface,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                modifier = Modifier.background(MaterialTheme.colorScheme.inverseSurface, RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
        FloatingActionButton(
            onClick = onClick,
            shape = CircleShape,
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 0.dp),
            modifier = Modifier.size(FAB_SIZE)
                .shadow(16.dp, CircleShape, ambientColor = MaterialTheme.colorScheme.primary, spotColor = MaterialTheme.colorScheme.primary)
                .pointerInput(selected) {
                    detectVerticalDragGestures(onDragEnd = { dragged = 0f }, onDragCancel = { dragged = 0f }) { change, amount ->
                        change.consume()
                        dragged += amount
                        if (kotlin.math.abs(dragged) >= stepPx) {
                            onSelect(selected.step(forward = dragged < 0))
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            dragged = 0f
                        }
                    }
                }
                .semantics {
                    contentDescription = "${selected.label}. Vuốt lên hoặc xuống để đổi thao tác"
                    customActions = QuickAction.entries.filter { it != selected }.map { action ->
                        CustomAccessibilityAction("Chuyển sang ${action.label}") { onSelect(action); true }
                    }
                },
        ) { FabFace(selected) }
    }
}

@Composable
private fun FabFace(selected: QuickAction) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        AnimatedContent(
            targetState = selected,
            transitionSpec = {
                val up = targetState.ordinal > initialState.ordinal
                (slideInVertically { if (up) it else -it } + fadeIn()) togetherWith (slideOutVertically { if (up) -it else it } + fadeOut())
            },
            label = "quick-action",
        ) { action -> Icon(action.icon, contentDescription = null, modifier = Modifier.size(30.dp)) }
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            QuickAction.entries.forEach { action ->
                val alpha = if (action == selected) 1f else 0.4f
                Box(Modifier.size(5.dp).background(MaterialTheme.colorScheme.onPrimary.copy(alpha = alpha), CircleShape))
            }
        }
    }
}

private val FAB_SIZE = 64.dp
private val STEP = 20.dp
private val HINT_OFFSET = (-40).dp
private const val HINT_MILLIS = 1_200L
