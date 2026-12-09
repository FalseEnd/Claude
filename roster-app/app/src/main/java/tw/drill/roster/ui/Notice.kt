package tw.drill.roster.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 一則提示：訊息，加上可以按的「復原」。 */
class Notice(val message: String, val undo: (() -> Unit)?)

/**
 * 小提示的狀態。取代佔掉整列的 Snackbar：一個小膠囊，幾秒後自己消失。
 * 有復原的提示停 6 秒，一般提示 2.5 秒。
 */
@Stable
class NoticeState(private val scope: CoroutineScope) {
    var current by mutableStateOf<Notice?>(null)
        private set
    private var job: Job? = null

    fun show(message: String, undo: (() -> Unit)? = null) {
        job?.cancel()
        val n = Notice(message, undo)
        current = n
        job = scope.launch {
            delay(if (undo != null) 6_000 else 2_500)
            if (current === n) current = null
        }
    }

    fun dismiss() {
        job?.cancel()
        current = null
    }
}

@Composable
fun rememberNoticeState(): NoticeState {
    val scope = rememberCoroutineScope()
    return remember { NoticeState(scope) }
}

/** 顯示目前的提示；有復原時整顆可以按。 */
@Composable
fun NoticePill(state: NoticeState, modifier: Modifier = Modifier, maxWidth: Dp = 280.dp) {
    val now = state.current
    // 消失動畫時還要顯示上一則的內容
    val last = remember { arrayOfNulls<Notice>(1) }
    if (now != null) last[0] = now
    val shown = now ?: last[0]
    val extra = LocalExtra.current
    AnimatedVisibility(
        visible = now != null,
        modifier = modifier,
        enter = fadeIn() + scaleIn(initialScale = 0.9f),
        exit = fadeOut() + scaleOut(targetScale = 0.9f),
    ) {
        if (shown == null) return@AnimatedVisibility
        val undo = shown.undo
        val content: @Composable () -> Unit = {
            Row(
                Modifier.heightIn(min = 40.dp).padding(start = 16.dp, end = if (undo != null) 12.dp else 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    shown.message,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (undo != null) {
                    Spacer(Modifier.width(10.dp))
                    Icon(Icons.AutoMirrored.Rounded.Undo, null, tint = MaterialTheme.colorScheme.inversePrimary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        "復原",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.inversePrimary,
                    )
                }
            }
        }
        if (undo != null) {
            Surface(
                onClick = { state.dismiss(); undo() },
                shape = CircleShape,
                color = extra.ink,
                contentColor = extra.onInk,
                shadowElevation = 3.dp,
                modifier = Modifier.widthIn(max = maxWidth),
                content = content,
            )
        } else {
            Surface(
                shape = CircleShape,
                color = extra.ink,
                contentColor = extra.onInk,
                shadowElevation = 3.dp,
                modifier = Modifier.widthIn(max = maxWidth),
                content = content,
            )
        }
    }
}
