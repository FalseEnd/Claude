package tw.drill.roster.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import tw.drill.roster.AppData
import tw.drill.roster.Item
import tw.drill.roster.SEPARATORS

/**
 * 從名單點選人員。groups 依序顯示（例如「週保養」「已在其他組」），
 * statusOf 讓已經有歸屬的人顯示目前在哪。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PickerSheet(
    title: String,
    groups: List<Pair<String, List<Item>>>,
    initial: Set<String>,
    statusOf: (Item) -> String?,
    quickLabel: String?,
    quickIds: Set<String>,
    onDismiss: () -> Unit,
    onConfirm: (Set<String>) -> Unit,
) {
    val selected = remember { mutableStateListOf<String>().apply { addAll(initial) } }
    var query by remember { mutableStateOf("") }
    val total = groups.sumOf { it.second.size }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background,
    ) {
        Column(Modifier.navigationBarsPadding()) {
            Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleLarge)
                    Text(
                        "已選 ${selected.size} 人．點名字選取或取消",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (quickLabel != null && quickIds.isNotEmpty()) {
                    TextButton(onClick = { quickIds.forEach { if (it !in selected) selected.add(it) } }) { Text(quickLabel) }
                }
                if (selected.isNotEmpty()) {
                    TextButton(onClick = { selected.clear() }) { Text("清除") }
                }
            }
            if (total > 15) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("搜尋名字") },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Close, "清除搜尋") }
                    },
                    singleLine = true,
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            LazyColumn(
                Modifier.weight(1f, fill = false),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                groups.forEach { (label, people) ->
                    val shown = people.filter { query.isBlank() || query.trim() in it.name }
                    if (shown.isEmpty()) return@forEach
                    item(key = "h-$label") {
                        Text(
                            "$label（${shown.size}）",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 2.dp),
                        )
                    }
                    item(key = "g-$label") {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            shown.forEach { p ->
                                SelectChip(
                                    person = p,
                                    status = statusOf(p),
                                    selected = p.id in selected,
                                    onClick = { if (p.id in selected) selected.remove(p.id) else selected.add(p.id) },
                                )
                            }
                        }
                    }
                }
                if (total == 0) {
                    item { Text("沒有可以選的人", color = MaterialTheme.colorScheme.outline, modifier = Modifier.padding(8.dp)) }
                }
            }
            Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f).height(52.dp)) { Text("取消") }
                Button(
                    onClick = { onConfirm(selected.toSet()) },
                    modifier = Modifier.weight(2f).height(52.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = LocalExtra.current.ink, contentColor = LocalExtra.current.onInk),
                ) {
                    Icon(Icons.Rounded.Check, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("確定（${selected.size} 人）", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

/**
 * 選人用的名字膠囊。選中不加打勾（寬度不變）：底色變成深色、字變粗；
 * 有設定底色的人，選中時外圈保留自己的顏色。顏色切換有動畫，按下時輕輕縮一下。
 */
@Composable
fun SelectChip(person: Item, status: String?, selected: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val extra = LocalExtra.current
    val own = person.color?.let { personColor(it, cs.surfaceContainerLowest) }
    val bg by animateColorAsState(if (selected) extra.ink else own ?: cs.surfaceContainerLowest, tween(160), label = "bg")
    val fg by animateColorAsState(if (selected) extra.onInk else cs.onSurface, tween(160), label = "fg")
    val ring = when {
        selected && own != null -> BorderStroke(3.dp, own)
        !selected && own == null -> BorderStroke(1.dp, cs.outlineVariant)
        else -> null
    }
    val pressed = remember { MutableInteractionSource() }
    val isPressed by pressed.collectIsPressedAsState()
    val scale by animateFloatAsState(if (isPressed) 0.94f else 1f, spring(dampingRatio = 0.5f), label = "press")
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = bg,
        contentColor = fg,
        border = ring,
        interactionSource = pressed,
        modifier = Modifier.graphicsLayer { scaleX = scale; scaleY = scale }.semantics { this.selected = selected },
    ) {
        Row(
            Modifier.heightIn(min = 40.dp).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 粗細不同字寬會變：用同一個字重，選中靠顏色區分
            Text(person.name, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            if (status != null) {
                Spacer(Modifier.width(6.dp))
                Text(
                    status,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) extra.onInk.copy(alpha = 0.7f) else cs.onSurfaceVariant,
                )
            }
        }
    }
}

/** 點單一人員：直接指派工作、標記事故或移出。 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PersonSheet(
    data: AppData,
    person: Item,
    half: String,
    onDismiss: () -> Unit,
    onAssign: (String?) -> Unit,
    onAbsent: (String?) -> Unit,
    onToggleDuty: (dutyId: String, index: Int) -> Unit,
    onColor: (String?) -> Unit,
) {
    val absentType = data.absences[person.id]
    val task = data.assign[person.id]?.takeIf { absentType == null }
    // 今天排在算事故的勤務（餐勤）
    val dutyAbsent = if (absentType == null && person.id in data.dutyAbsentIds) {
        data.dutiesOf(person.id).filter { it.first.countsAsAbsence }
            .joinToString("、") { (d, _, e) -> if (d.isSingle) d.name else "${d.name} ${e.label}" }
    } else null
    val status = when {
        absentType != null -> "事故：${data.nameOf(absentType)}"
        dutyAbsent != null -> "事故：$dutyAbsent"
        task != null -> "${half.ifEmpty { "目前" }}：${data.nameOf(task)}"
        data.autoJoin -> "${half.ifEmpty { "目前" }}：${data.autoName}"
        else -> "還沒有任務"
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.background,
    ) {
        Column(
            Modifier.navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(48.dp).clip(CircleShape).background(personColor(person.color, LocalExtra.current.chip)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        person.name.takeLast(2),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(person.name, style = MaterialTheme.typography.titleLarge)
                    Text(status, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            if (dutyAbsent != null && data.tasks.isNotEmpty()) {
                Spacer(Modifier.height(24.dp))
                Text(
                    "今天排了$dutyAbsent，算事故，不用分配編組。要改的話在下面取消勤務。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (data.tasks.isNotEmpty() && dutyAbsent == null) {
                Spacer(Modifier.height(24.dp))
                SheetLabel(if (half.isEmpty()) "指派到" else "${half}指派到")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    data.tasks.forEach { t ->
                        OptionPill(
                            label = "${t.name}  ${data.membersOf(t.id).size}",
                            selected = t.id == task,
                            color = LocalExtra.current.ink,
                            onColor = LocalExtra.current.onInk,
                        ) { onAssign(t.id) }
                    }
                }
            }

            // 今天的衛哨、餐勤…（可複選）
            data.duties.forEach { d ->
                val rows = data.dutyRows(d.id)
                if (rows.isEmpty()) return@forEach
                Spacer(Modifier.height(24.dp))
                SheetLabel("${d.name}（可複選）")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    rows.forEachIndexed { i, e ->
                        OptionPill(
                            label = e.label,
                            selected = person.id in e.people,
                            color = MaterialTheme.colorScheme.secondary,
                            onColor = MaterialTheme.colorScheme.onSecondary,
                        ) { onToggleDuty(d.id, i) }
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
            SheetLabel("事故")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                data.absenceTypes.forEach { t ->
                    OptionPill(
                        label = t.name,
                        selected = t.id == absentType,
                        color = MaterialTheme.colorScheme.tertiary,
                        onColor = MaterialTheme.colorScheme.onTertiary,
                    ) { onAbsent(t.id) }
                }
            }

            if (absentType != null || task != null) {
                Spacer(Modifier.height(20.dp))
                OutlinedButton(
                    onClick = { if (absentType != null) onAbsent(null) else onAssign(null) },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) { Text(if (absentType != null) "取消事故，回到在營" else "移出${data.nameOf(task!!)}，回到${data.poolName}") }
            }

            Spacer(Modifier.height(24.dp))
            SheetLabel("名字底色")
            ColorRow(selected = person.color, onPick = onColor)
        }
    }
}

@Composable
fun SheetLabel(text: String) = Text(
    text,
    style = MaterialTheme.typography.labelLarge,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.padding(bottom = 10.dp),
)

/** 選底色：第一個是「不設定」，後面是色票。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColorRow(selected: String?, onPick: (String?) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val extra = LocalExtra.current
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val swatches = listOf<Pair<String?, Color>>(null to cs.surfaceContainerLowest) +
            PersonColors.all.map { it.key to if (extra.dark) it.dark else it.light }
        swatches.forEach { (key, color) ->
            val isSel = key == selected
            Box(
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(color)
                    .border(if (isSel) 2.dp else 1.dp, if (isSel) extra.ink else cs.outlineVariant, CircleShape)
                    .clickable { onPick(key) },
                contentAlignment = Alignment.Center,
            ) {
                when {
                    isSel -> Icon(Icons.Rounded.Check, "已選", tint = cs.onSurface, modifier = Modifier.size(18.dp))
                    key == null -> Icon(Icons.Rounded.Close, "不設定底色", tint = cs.outline, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
fun OptionPill(label: String, selected: Boolean, color: Color, onColor: Color, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) color else MaterialTheme.colorScheme.surfaceContainerLowest,
        contentColor = if (selected) onColor else MaterialTheme.colorScheme.onSurface,
        border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.heightIn(min = 40.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        )
    }
}

/** 預覽要送出的文字。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PreviewSheet(
    text: String,
    unassigned: Int,
    separator: String,
    showSeparator: Boolean,
    onSeparator: (String) -> Unit,
    onDismiss: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
) {
    var custom by remember { mutableStateOf(false) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background,
    ) {
        Column(Modifier.navigationBarsPadding().padding(horizontal = 16.dp)) {
            Text(
                "預覽",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 4.dp, bottom = 12.dp),
            )
            if (unassigned > 0) {
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                ) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.WarningAmber, null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("還有 $unassigned 人沒有任務", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            if (showSeparator) {
                Text(
                    "編組和勤務之間的分隔線",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(bottom = 12.dp),
                ) {
                    items(SEPARATORS) { sep ->
                        OptionPill(
                            label = sep.ifEmpty { "只空一行" }.take(8),
                            selected = sep == separator,
                            color = LocalExtra.current.ink,
                            onColor = LocalExtra.current.onInk,
                        ) { onSeparator(sep) }
                    }
                    item {
                        val isCustom = separator !in SEPARATORS
                        OptionPill(
                            label = if (isCustom) "自訂：${separator.take(6)}" else "自訂…",
                            selected = isCustom,
                            color = LocalExtra.current.ink,
                            onColor = LocalExtra.current.onInk,
                        ) { custom = true }
                    }
                }
            }
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
            ) {
                SelectionContainer {
                    Text(
                        text,
                        style = MaterialTheme.typography.bodyLarge,
                        lineHeight = MaterialTheme.typography.bodyLarge.lineHeight * 1.1f,
                        modifier = Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
                    )
                }
            }
            Row(Modifier.padding(vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onCopy,
                    modifier = Modifier.weight(1f).height(52.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = LocalExtra.current.ink, contentColor = LocalExtra.current.onInk),
                ) {
                    Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("複製文字", fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(onClick = onShare, modifier = Modifier.weight(1f).height(52.dp)) {
                    Icon(Icons.Rounded.Share, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("分享到 LINE 等")
                }
            }
        }
    }

    if (custom) {
        var value by remember { mutableStateOf(if (separator in SEPARATORS) "" else separator) }
        AlertDialog(
            onDismissRequest = { custom = false },
            title = { Text("自訂分隔線") },
            text = {
                Column {
                    OutlinedTextField(
                        value = value,
                        onValueChange = { value = it.replace("\n", "") },
                        singleLine = true,
                        placeholder = { Text("例如 ～～～～～～ 或 ▲▲▲▲") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        "留空代表只空一行。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            },
            confirmButton = { Button(onClick = { onSeparator(value); custom = false }) { Text("使用") } },
            dismissButton = { TextButton(onClick = { custom = false }) { Text("取消") } },
        )
    }
}
