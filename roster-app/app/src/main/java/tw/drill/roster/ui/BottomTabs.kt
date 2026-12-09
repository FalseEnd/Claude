package tw.drill.roster.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** 底部分頁的一格：選中時用實心圖示。 */
class BottomTab(val title: String, val count: Int, val icon: ImageVector, val selectedIcon: ImageVector)

private val IndicatorWidth = 56.dp
private val IndicatorHeight = 32.dp

/**
 * 底部分頁列：選中的圖示底下有一顆膠囊，換分頁時膠囊滑過去，
 * 圖示彈一下並換成實心，數字變動時上下滑動。
 */
@Composable
fun BottomTabs(tabs: List<BottomTab>, selected: Int, onSelect: (Int) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val extra = LocalExtra.current
    val haptic = LocalHapticFeedback.current
    Column(Modifier.fillMaxWidth().background(cs.background)) {
        HorizontalDivider(color = cs.outlineVariant)
        BoxWithConstraints(Modifier.fillMaxWidth().navigationBarsPadding().height(68.dp)) {
            val itemWidth = maxWidth / tabs.size
            // 滑動的膠囊
            val x by animateDpAsState(
                targetValue = itemWidth * selected + (itemWidth - IndicatorWidth) / 2,
                animationSpec = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMediumLow),
                label = "indicator",
            )
            Box(
                Modifier
                    .offset(x = x, y = 8.dp)
                    .size(IndicatorWidth, IndicatorHeight)
                    .clip(CircleShape)
                    .background(extra.ink),
            )
            Row(Modifier.fillMaxWidth().fillMaxHeight()) {
                tabs.forEachIndexed { i, t ->
                    TabItem(
                        tab = t,
                        selected = i == selected,
                        modifier = Modifier.width(itemWidth),
                        onClick = {
                            if (i != selected) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelect(i)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun TabItem(tab: BottomTab, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val extra = LocalExtra.current
    // 選中時彈一下
    val scale by animateFloatAsState(
        targetValue = if (selected) 1.12f else 1f,
        animationSpec = spring(dampingRatio = 0.35f, stiffness = Spring.StiffnessMedium),
        label = "scale",
    )
    val iconColor by animateColorAsState(if (selected) extra.onInk else cs.onSurfaceVariant, tween(220), label = "icon")
    val textColor by animateColorAsState(if (selected) cs.onSurface else cs.onSurfaceVariant, tween(220), label = "text")
    Column(
        modifier
            .fillMaxHeight()
            .selectable(
                selected = selected,
                onClick = onClick,
                role = Role.Tab,
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = false, radius = 36.dp),
            )
            .padding(top = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(IndicatorWidth, IndicatorHeight), contentAlignment = Alignment.Center) {
            Crossfade(selected, animationSpec = tween(180), label = "icon") { on ->
                Icon(
                    if (on) tab.selectedIcon else tab.icon,
                    contentDescription = null,
                    tint = iconColor,
                    modifier = Modifier.size(22.dp).graphicsLayer { scaleX = scale; scaleY = scale },
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            Text(
                tab.title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = textColor,
                maxLines = 1,
            )
            Spacer(Modifier.width(3.dp))
            // 數字變多往上滑、變少往下滑
            AnimatedContent(
                targetState = tab.count,
                transitionSpec = {
                    val up = targetState > initialState
                    (slideInVertically { h -> if (up) h else -h } + fadeIn()) togetherWith
                        (slideOutVertically { h -> if (up) -h else h } + fadeOut())
                },
                label = "count",
            ) { n ->
                Text(
                    "$n",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) cs.primary else cs.outline,
                    maxLines = 1,
                )
            }
        }
    }
}
