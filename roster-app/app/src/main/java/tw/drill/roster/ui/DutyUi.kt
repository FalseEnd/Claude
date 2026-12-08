package tw.drill.roster.ui

import android.content.ClipboardManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.WarningAmber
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import tw.drill.roster.AppData
import tw.drill.roster.DutyList
import tw.drill.roster.mmdd
import tw.drill.roster.parseDuty
import tw.drill.roster.weekday
import java.time.LocalDate

/** 主畫面上一種勤務（衛哨、餐勤…）今天的表。點一列就能改。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DutyCard(
    data: AppData,
    duty: DutyList,
    onRow: (Int) -> Unit,
    onAddRow: () -> Unit,
    onSlots: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val rows = data.dutyRows(duty.id)
    GroupedCard(modifier) {
        rows.forEachIndexed { i, e ->
            if (i > 0) RowDivider()
            val people = data.peopleOf(e)
            val empty = e.isEmpty
            Row(
                Modifier.fillMaxWidth().clickable { onRow(i) }.heightIn(min = 52.dp)
                    .padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 不分時段的勤務（餐勤）不用時段欄，直接列人
                if (!duty.isSingle) {
                    Text(
                        e.label,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (empty) cs.outline else cs.onSurface,
                        modifier = Modifier.width(88.dp),
                    )
                }
                if (empty) {
                    Text(if (duty.isSingle) "還沒有人，點這裡選" else "—", style = MaterialTheme.typography.bodyMedium, color = cs.outline, modifier = Modifier.weight(1f))
                } else {
                    FlowRow(
                        Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        people.forEach { p -> NameChip(p, cs.secondaryContainer) { onRow(i) } }
                        e.others.forEach { n -> OtherChip(n) { onRow(i) } }
                    }
                }
                IconButton(onClick = { onRow(i) }) {
                    Icon(
                        Icons.AutoMirrored.Outlined.PlaylistAdd,
                        "編輯${duty.name}" + if (duty.isSingle) "" else e.label,
                        tint = cs.onSurfaceVariant,
                    )
                }
            }
        }
        if (duty.isSingle) return@GroupedCard
        if (rows.isNotEmpty()) RowDivider()
        Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onAddRow) {
                Icon(Icons.Default.Add, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("新增時段")
            }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onSlots) { Text("預設時段", color = cs.onSurfaceVariant) }
        }
    }
}

/** 名單外的名字（貼上時找不到的人）：虛框，提醒不在名單裡。 */
@Composable
fun OtherChip(name: String, trailing: (@Composable () -> Unit)? = null, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = Color.Transparent,
        contentColor = cs.onSurfaceVariant,
        border = BorderStroke(1.dp, cs.outline),
    ) {
        Row(
            Modifier.heightIn(min = 34.dp).padding(start = 14.dp, end = if (trailing != null) 8.dp else 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(name, style = MaterialTheme.typography.labelLarge)
            if (trailing != null) {
                Spacer(Modifier.width(4.dp))
                trailing()
            }
        }
    }
}

/**
 * 改勤務的一列：時段名稱、人員、名單外的名字，也可以刪除這列。
 * index 為 null 時是新增一列。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DutyRowSheet(
    data: AppData,
    duty: DutyList,
    index: Int?,
    onDismiss: () -> Unit,
    onSave: (label: String, selected: Set<String>, others: List<String>) -> Unit,
    onDelete: () -> Unit,
) {
    val rows = data.dutyRows(duty.id)
    val entry = index?.let { rows.getOrNull(it) }
    var label by remember { mutableStateOf(entry?.label.orEmpty()) }
    val selected = remember { mutableStateListOf<String>().apply { addAll(entry?.people.orEmpty()) } }
    val others = remember { mutableStateListOf<String>().apply { addAll(entry?.others.orEmpty()) } }
    var query by remember { mutableStateOf("") }
    val extra = LocalExtra.current
    val cs = MaterialTheme.colorScheme

    // 這個人今天在同一種勤務的其他時段
    fun elsewhere(personId: String): String? =
        rows.withIndex().filter { (i, e) -> i != index && personId in e.people }.joinToString(" ") { it.value.label }.ifEmpty { null }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = cs.background,
    ) {
        Column(Modifier.navigationBarsPadding()) {
            Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "${mmdd(data.date)}（${weekday(data.date)}）${duty.name}",
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        "已選 ${selected.size + others.size} 人．點名字選取或取消",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                    )
                }
                if (selected.isNotEmpty() || others.isNotEmpty()) {
                    TextButton(onClick = { selected.clear(); others.clear() }) { Text("清除") }
                }
            }
            LazyColumn(
                Modifier.weight(1f, fill = false),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (!duty.isSingle) item(key = "label") {
                    OutlinedTextField(
                        value = label,
                        onValueChange = { label = it.replace("\n", "") },
                        label = { Text("時段") },
                        placeholder = { Text(if (duty.slots.any { it.name.contains("餐") }) "早餐" else "06-08") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (others.isNotEmpty()) {
                    item(key = "others-h") { SectionLabel("名單外的名字（點一下移除）") }
                    item(key = "others") {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            others.toList().forEach { n ->
                                OtherChip(n, trailing = { Icon(Icons.Default.Close, "移除$n", modifier = Modifier.size(16.dp)) }) {
                                    others.remove(n)
                                }
                            }
                        }
                    }
                }
                if (data.inCamp.size > 15) {
                    item(key = "search") {
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            placeholder = { Text("搜尋名字") },
                            leadingIcon = { Icon(Icons.Default.Search, null) },
                            trailingIcon = {
                                if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Default.Close, "清除搜尋") }
                            },
                            singleLine = true,
                            shape = CircleShape,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                val shown = data.inCamp.filter { query.isBlank() || query.trim() in it.name }
                item(key = "people-h") { SectionLabel("在營人員（${shown.size}）") }
                item(key = "people") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        shown.forEach { p ->
                            SelectChip(
                                person = p,
                                status = elsewhere(p.id),
                                selected = p.id in selected,
                                onClick = { if (p.id in selected) selected.remove(p.id) else selected.add(p.id) },
                            )
                        }
                    }
                }
            }
            Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (entry != null && !duty.isSingle) {
                    OutlinedButton(
                        onClick = onDelete,
                        modifier = Modifier.height(52.dp),
                        border = BorderStroke(1.dp, cs.outlineVariant),
                    ) {
                        Icon(Icons.Default.DeleteOutline, "刪除這個時段", tint = cs.error)
                    }
                } else {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f).height(52.dp)) { Text("取消") }
                }
                Button(
                    onClick = { onSave(label, selected.toSet(), others.toList()) },
                    enabled = label.isNotBlank(),
                    modifier = Modifier.weight(2f).height(52.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = extra.ink, contentColor = extra.onInk),
                ) {
                    Icon(Icons.Default.Check, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (entry == null) "新增" else "確定", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) = Text(
    text,
    style = MaterialTheme.typography.labelLarge,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.padding(start = 4.dp, top = 8.dp),
)

/**
 * 貼上整週的勤務表：邊打邊預覽解析結果，確定後加入（同一天原本的內容會被換掉）。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PasteDutySheet(
    data: AppData,
    duty: DutyList,
    onDismiss: () -> Unit,
    onImport: (Map<Long, List<tw.drill.roster.DutyEntry>>) -> Unit,
) {
    val context = LocalContext.current
    var text by remember { mutableStateOf("") }
    val parsed = remember(text, data.people, duty.slots, duty.isSingle) {
        parseDuty(text, data.people, duty.slots.map { it.name }, data.date, single = duty.name.takeIf { duty.isSingle })
    }
    val overwrite = parsed.days.keys.count { it in duty.days }
    val extra = LocalExtra.current
    val cs = MaterialTheme.colorScheme

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = cs.background,
    ) {
        Column(Modifier.navigationBarsPadding()) {
            Column(Modifier.padding(horizontal = 20.dp)) {
                Text("貼上整週${duty.name}", style = MaterialTheme.typography.titleLarge)
                Text(
                    "從 LINE 等複製整份${duty.name}表貼上，會自動找出日期、時段和人名，加入後還可以點每一列修改。",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                )
            }
            LazyColumn(
                Modifier.weight(1f, fill = false),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item(key = "input") {
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        minLines = 6,
                        maxLines = 12,
                        placeholder = {
                            Text(
                                if (duty.isSingle) "12/8（一） 王小明、李大華\n12/9（二） 陳志明\n12/10（三）\n林建宏 黃俊傑"
                                else "12/8（一）\n06-08 王小明\n08-10 李大華、陳志明\n12/9（二）\n06-08 林建宏",
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                item(key = "paste") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = {
                            context.getSystemService(ClipboardManager::class.java)?.primaryClip
                                ?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()
                                ?.let { text = it }
                        }) {
                            Icon(Icons.Default.ContentPaste, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("從剪貼簿貼上")
                        }
                        Spacer(Modifier.weight(1f))
                        if (text.isNotEmpty()) TextButton(onClick = { text = "" }) { Text("清空") }
                    }
                }
                if (text.isNotBlank()) {
                    item(key = "summary") {
                        Text(
                            if (parsed.days.isEmpty()) "還沒有找到時段和人名" else "找到 ${parsed.days.size} 天、${parsed.entryCount} 個時段",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(start = 4.dp, top = 4.dp),
                        )
                    }
                }
                parsed.days.toSortedMap().forEach { (day, entries) ->
                    val date = LocalDate.ofEpochDay(day)
                    item(key = "d$day") {
                        Column(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                            Text(
                                "${mmdd(date)}（${weekday(date)}）" + if (day == data.dateEpochDay) "．今天這頁" else "",
                                style = MaterialTheme.typography.labelLarge,
                                color = cs.primary,
                                modifier = Modifier.padding(start = 4.dp, bottom = 4.dp),
                            )
                            GroupedCardFlat {
                                entries.forEachIndexed { i, e ->
                                    if (i > 0) RowDivider()
                                    Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                                        if (!duty.isSingle) {
                                            Text(e.label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(88.dp))
                                        }
                                        Text(
                                            (data.peopleOf(e).map { it.name } + e.others.map { "$it?" }).joinToString("、"),
                                            style = MaterialTheme.typography.bodyMedium,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                if (parsed.days.values.any { l -> l.any { it.others.isNotEmpty() } }) {
                    item(key = "others-note") {
                        Note("有「?」的名字不在人員名單裡，會照原樣保留；可以到名單設定加入，或加入後點那一列移除。")
                    }
                }
                if (parsed.skipped.isNotEmpty()) {
                    item(key = "skipped") {
                        Note("有 ${parsed.skipped.size} 行找不到時段，已略過：\n" + parsed.skipped.take(8).joinToString("\n"))
                    }
                }
                if (overwrite > 0) {
                    item(key = "overwrite") { Note("其中 $overwrite 天原本已經排過，加入後會換成貼上的內容。") }
                }
            }
            Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f).height(52.dp)) { Text("取消") }
                Button(
                    onClick = { onImport(parsed.days) },
                    enabled = parsed.days.isNotEmpty(),
                    modifier = Modifier.weight(2f).height(52.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = extra.ink, contentColor = extra.onInk),
                ) {
                    Text(if (parsed.days.isEmpty()) "加入" else "加入 ${parsed.days.size} 天", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun GroupedCardFlat(content: @Composable () -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) { Column { content() } }
}

@Composable
private fun Note(text: String) {
    Surface(
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        shape = MaterialTheme.shapes.small,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(12.dp)) {
            Icon(Icons.Default.WarningAmber, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(text, style = MaterialTheme.typography.bodySmall)
        }
    }
}
