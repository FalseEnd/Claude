package tw.xiaoliangkou.app.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import tw.xiaoliangkou.app.core.Catalog
import tw.xiaoliangkou.app.ui.components.CuteButton
import tw.xiaoliangkou.app.ui.components.TidyText
import tw.xiaoliangkou.app.ui.components.homeCatPortrait
import tw.xiaoliangkou.app.ui.theme.Cute

/** Match the actual portrait on the home screen. Keep the group labels and the older database subset. */
@Composable
internal fun MoodPortraitPicker(selected: Catalog.Mood?, allowed: (Catalog.Mood) -> Boolean, choose: (Catalog.Mood) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = if (maxWidth >= 262.dp * LocalDensity.current.fontScale) 3 else 2
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            for (group in Catalog.moodGroups) {
                val moods = group.items.filter(allowed)
                if (moods.isEmpty()) continue
                Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(group.title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall)
                    HorizontalDivider(Modifier.weight(1f), color = MaterialTheme.colorScheme.outlineVariant)
                }
                for (row in moods.chunked(columns)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        row.forEach { mood ->
                            PortraitChoice(mood, mood == selected, Modifier.weight(1f)) { choose(mood) }
                        }
                        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun PortraitChoice(mood: Catalog.Mood, selected: Boolean, modifier: Modifier, pick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    val bg by animateColorAsState(if (selected) colors.primaryContainer else colors.surfaceVariant.copy(alpha = .46f),
        label = "moodTile")
    val scale by animateFloatAsState(if (selected) 1.12f else 1f, spring(dampingRatio = .69f), label = "moodCat")
    Row(modifier.clip(shape).background(bg).border(1.5.dp, if (selected) colors.primary else Color.Transparent, shape)
        .selectable(selected, role = Role.RadioButton, onClick = pick).heightIn(min = 54.dp)
        .padding(vertical = 4.dp, horizontal = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically) {
        Image(painterResource(homeCatPortrait(mood.key, partner = false)), null, Modifier.size(38.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale })
        Text(mood.label, style = MaterialTheme.typography.labelMedium, fontWeight = if (selected) FontWeight.Bold else null,
            color = if (selected) colors.onPrimaryContainer else colors.onSurface)
    }
}

/** Show the recipient before sending even if the note and sticker are off screen. */
@Composable
internal fun MoodFooter(selected: Catalog.Mood?, sharing: String, enabled: Boolean, submit: () -> Unit) {
    val large = LocalDensity.current.fontScale >= 1.2f
    Column(Modifier.fillMaxWidth().background(Cute.colors.card), horizontalAlignment = Alignment.CenterHorizontally) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(Modifier.widthIn(max = 604.dp).fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!large) Image(painterResource(homeCatPortrait(selected?.key, partner = false)), null, Modifier.size(56.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(selected?.let { "心情 · ${it.label}" } ?: "選個心情", style = MaterialTheme.typography.titleSmall)
                TidyText(sharing, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            CuteButton("更新心情", enabled = enabled && selected != null, onClick = submit)
        }
    }
}
