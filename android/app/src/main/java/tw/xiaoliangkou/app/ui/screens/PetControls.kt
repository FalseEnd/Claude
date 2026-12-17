package tw.xiaoliangkou.app.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tw.xiaoliangkou.app.core.Pet
import tw.xiaoliangkou.app.core.Pet.Species
import tw.xiaoliangkou.app.data.AppState
import tw.xiaoliangkou.app.data.PetResponse
import tw.xiaoliangkou.app.ui.components.CareIllustration
import tw.xiaoliangkou.app.ui.components.CatFace
import tw.xiaoliangkou.app.ui.components.TidyText
import tw.xiaoliangkou.app.ui.components.bouncyClick
import tw.xiaoliangkou.app.ui.theme.Cute

@Composable
internal fun SpeciesTabs(s: AppState, active: Species, onSelect: (Species) -> Unit) {
    val pill = RoundedCornerShape(22.dp)
    val largeType = LocalDensity.current.fontScale > 1.15f
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.selectableGroup().fillMaxWidth().clip(pill).background(colors.surfaceVariant).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Species.entries.forEach { sp ->
            val pet = s.petOf(sp)?.pet
            val selected = sp == active
            val bg by animateColorAsState(if (selected) Cute.colors.card else Color.Transparent, tween(150), label = "tab")
            val text = if (pet != null) "${pet.name}（${sp.label}）" else "${sp.label}・還沒領養"
            Row(
                Modifier.weight(1f).clip(pill).background(bg)
                    .selectable(selected, role = Role.Tab) { if (!selected) onSelect(sp) }
                    .heightIn(min = 48.dp).padding(horizontal = 6.dp, vertical = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!largeType) PetFigure(sp, pet?.coat ?: if (sp == Species.DOG) "shiba" else "orange", pet?.coat2,
                    4, CatFace.OK, Modifier.size(38.dp).clearAndSetSemantics { }, animated = false)
                TidyText(text, Modifier.weight(1f, fill = false),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal),
                    textAlign = TextAlign.Center,
                    color = if (selected) colors.primary else colors.onSurfaceVariant,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** A compact, labelled set of meters. The numbers are always available to TalkBack. */
@Composable
internal fun PetMeters(state: Pet.State, compact: Boolean = false) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(if (compact) 9.dp else 16.dp)) {
        Meter("kibble", "飽足", state.fullness, Color(0xFFF09A4E), Modifier.weight(1f), compact)
        Meter("heart", "開心", state.happiness, Color(0xFFE9688E), Modifier.weight(1f), compact)
        Meter("water", "乾淨", state.cleanliness, Color(0xFF4FABC5), Modifier.weight(1f), compact)
    }
}

@Composable
private fun Meter(icon: String, label: String, value: Double, color: Color, modifier: Modifier, compact: Boolean) {
    val amount = value.toInt().coerceIn(0, 100)
    val fraction by animateFloatAsState((value.toFloat() / 100).coerceIn(0f, 1f), tween(470), label = label)
    val low = value < 25
    val tint = if (low) MaterialTheme.colorScheme.error else color
    val stacked = !compact && LocalDensity.current.fontScale > 1.2f
    Column(modifier.clearAndSetSemantics { contentDescription = "$label $amount / 100" },
        verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)) {
            CareIllustration(icon, Modifier.size(if (compact) 16.dp else 19.dp))
            if (!compact) Text(label, Modifier.weight(1f, fill = !stacked), style = MaterialTheme.typography.labelMedium)
            if (!stacked) MetricValue(amount, low, compact)
        }
        if (stacked) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { MetricValue(amount, low, compact = false) }
        val rounded = RoundedCornerShape(50)
        Box(Modifier.fillMaxWidth().height(if (compact) 5.dp else 7.dp).clip(rounded).background(tint.copy(.16f))) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(fraction).clip(rounded).background(tint))
        }
    }
}

@Composable
private fun MetricValue(amount: Int, low: Boolean, compact: Boolean) {
    Text(amount.toString(), fontWeight = FontWeight.Bold,
        color = if (low) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        style = if (compact) MaterialTheme.typography.bodySmall else MaterialTheme.typography.labelLarge)
}

private val actions = listOf("feed" to "餵食", "play" to "陪玩", "pet" to "摸摸", "bath" to "洗澡", "brush" to "梳毛")

/** Keep the five tools in the same place when changing food or toys. */
@Composable
internal fun CareControls(
    sp: Species, picker: String?, active: String?, busy: Boolean,
    toggle: (String) -> Unit, care: (String, String?) -> Unit,
) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        actions.forEach { (key, label) ->
            val canPick = key == "feed" || key == "play"
            val highlighted = (picker ?: active) == key
            val illustration = if (key == "play") {
                if (sp == Species.DOG) "ball" else "yarn"
            } else key
            val shape = RoundedCornerShape(18.dp)
            val colors = MaterialTheme.colorScheme
            val background by animateColorAsState(
                if (highlighted) colors.primaryContainer else Color.Transparent, tween(150), label = "toolBackground")
            Column(
                Modifier.weight(1f).clip(shape).background(background)
                    .semantics { selected = highlighted }
                    .bouncyClick(enabled = !busy || canPick, haptic = true) {
                        if (canPick) toggle(key) else care(key, null)
                    }.padding(vertical = 7.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                CareIllustration(illustration, Modifier.size(40.dp))
                Text(label, style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp),
                    color = if (highlighted) colors.onPrimaryContainer else colors.onSurface,
                    textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
internal fun ItemTray(
    bundle: PetResponse, picker: String, busy: Boolean, compact: Boolean,
    toggle: (String) -> Unit, close: () -> Unit, care: (String, String?) -> Unit,
) {
    val sp = bundle.pet?.kind ?: return
    val food = picker == "feed"
    val items = if (food) Pet.foodsOf(sp) else Pet.toysOf(sp)
    val left = (Pet.TREATS_PER_DAY - bundle.today.treats).coerceAtLeast(0)
    val colors = MaterialTheme.colorScheme
    val bring = remember { BringIntoViewRequester() }
    LaunchedEffect(picker) { bring.bringIntoView() }
    Column(Modifier.fillMaxWidth().bringIntoViewRequester(bring).clip(RoundedCornerShape(24.dp))
        .background(Cute.colors.card).padding(start = 10.dp, end = 10.dp, bottom = 12.dp)) {
        Row(Modifier.fillMaxWidth().padding(start = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (compact) {
                Row(Modifier.weight(1f).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    actions.take(2).forEach { (key, label) ->
                        val selected = picker == key
                        Box(Modifier.weight(1f).clip(RoundedCornerShape(16.dp))
                            .background(if (selected) colors.primaryContainer else Color.Transparent)
                            .selectable(selected, role = Role.Tab) { toggle(key) }.heightIn(min = 48.dp),
                            contentAlignment = Alignment.Center) {
                            Text(label, style = MaterialTheme.typography.labelLarge,
                                color = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant)
                        }
                    }
                }
            } else {
                Text(if (food) "想吃什麼？" else "想玩什麼？",
                    style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                if (food) TreatsLeft(left)
            }
            IconButton(close) { Icon(Icons.Rounded.Close, "收起選單", Modifier.size(20.dp)) }
        }
        if (compact && food) {
            Box(Modifier.fillMaxWidth().padding(vertical = 3.dp), contentAlignment = Alignment.Center) { TreatsLeft(left) }
        }
        Row(Modifier.fillMaxWidth().padding(top = if (compact) 4.dp else 0.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items.forEach { item ->
                val shape = RoundedCornerShape(17.dp)
                val allowed = !Pet.isTreat(item.key) || left > 0
                val shade = if (food) Cute.colors.peach else Cute.colors.sky
                val effects = listOfNotNull(
                    item.fullness.takeIf { it != 0 }?.let { "飽足 ${signed(it)}" },
                    item.happiness.takeIf { it != 0 }?.let { "開心 ${signed(it)}" },
                    item.cleanliness.takeIf { it != 0 }?.let { "乾淨 ${signed(it)}" },
                )
                Column(
                    Modifier.weight(1f).clip(shape).background(if (allowed) shade.copy(.14f) else colors.surfaceVariant)
                        .bouncyClick(enabled = !busy && allowed, haptic = true) { care(picker, item.key) }
                        .padding(horizontal = 4.dp, vertical = 9.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    CareIllustration(item.key, Modifier.size(36.dp))
                    Text(item.label, style = MaterialTheme.typography.titleSmall)
                    if (!allowed) {
                        TidyText("已達今日上限", style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
                    } else {
                        Column(Modifier.clearAndSetSemantics { text = AnnotatedString(effects.joinToString(" · ")) },
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            effects.forEach { effect ->
                                Text(effect, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TreatsLeft(left: Int) {
    Text(if (left > 0) "零食今天還能給 $left 次" else "零食明天再給",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

private fun signed(n: Int) = if (n > 0) "+$n" else "$n"
