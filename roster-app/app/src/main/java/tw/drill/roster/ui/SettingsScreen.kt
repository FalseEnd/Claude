package tw.drill.roster.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.EventBusy
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EventBusy
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import tw.drill.roster.AppData
import tw.drill.roster.CURRENT_RELEASE
import tw.drill.roster.RELEASES
import tw.drill.roster.Item
import tw.drill.roster.ListRef
import tw.drill.roster.parseNames

private fun hint(ref: ListRef, data: AppData) = when (ref) {
    ListRef.People -> "全部人員就是「應到」。可以從 LINE 複製整串名字一次貼上。"
    ListRef.Absence -> "休假、公差、病假等，事故的人不算在實到裡。"
    ListRef.Rosters -> "主畫面上方可以切換的編組。點「項目」設定每種編組要分派的工作、波次或梯次。"
    ListRef.Duties -> "衛哨、餐勤等每天要排的勤務。點「時段」設定空白表格預設有哪些時段；主畫面可以貼上整週名單。"
    is ListRef.Tasks -> "選「${data.roster(ref.rosterId)?.name}」時可以分派的項目，例如射擊波次、測驗梯次。"
    is ListRef.Slots -> data.duty(ref.dutyId).let { d ->
        if (d?.isSingle == true) "${d.name}每天直接列人，不用設定時段。"
        else "還沒排的日期，${d?.name}會先列出這些時段。點一下可以改時間，上下箭頭調順序。"
    }
}

/** 分頁圖示：(沒選中的外框圖示, 選中的實心圖示) */
private fun tabIcons(ref: ListRef): Pair<ImageVector, ImageVector> = when (ref) {
    ListRef.People -> Icons.Outlined.Groups to Icons.Rounded.Groups
    ListRef.Absence -> Icons.Outlined.EventBusy to Icons.Rounded.EventBusy
    ListRef.Rosters -> Icons.Outlined.Dashboard to Icons.Rounded.Dashboard
    else -> Icons.Outlined.Shield to Icons.Rounded.Shield
}

private fun placeholder(ref: ListRef) = when (ref) {
    ListRef.People -> "王小明\n李大華\n陳志明"
    ListRef.Rosters -> "夜間演習\n裝備檢查"
    ListRef.Duties -> "公差\n值星"
    is ListRef.Slots -> "06-08\n0630-0830"
    else -> "一行一個"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    data: AppData,
    onUpdate: ((AppData) -> AppData) -> Unit,
    onBack: () -> Unit,
    initial: ListRef = ListRef.People,
) {
    // 從主畫面「編輯項目」「預設時段」進來時，直接打開那一頁
    var tab by remember {
        val top = when (initial) {
            is ListRef.Tasks -> ListRef.Rosters
            is ListRef.Slots -> ListRef.Duties
            else -> initial
        }
        mutableIntStateOf(ListRef.tabs.indexOf(top).coerceAtLeast(0))
    }
    /** 子頁面：某種編組的項目，或某種勤務的時段（存 ListRef.key） */
    var editing by remember { mutableStateOf(initial.key.takeIf { initial is ListRef.Tasks || initial is ListRef.Slots }) }
    var adding by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<Item?>(null) }
    var coloring by remember { mutableStateOf<String?>(null) }
    var about by remember { mutableStateOf(false) }
    var backup by remember { mutableStateOf(false) }
    val notice = rememberNoticeState()
    val scope = rememberCoroutineScope()

    val subRef = editing?.let(ListRef::parse)?.takeIf {
        (it is ListRef.Tasks && data.roster(it.rosterId) != null) || (it is ListRef.Slots && data.duty(it.dutyId) != null)
    }
    val editingRoster = (subRef as? ListRef.Tasks)?.let { data.roster(it.rosterId) }
    val editingDuty = (subRef as? ListRef.Slots)?.let { data.duty(it.dutyId) }
    val ref: ListRef = subRef ?: ListRef.tabs[tab]
    // 不分時段的勤務（餐勤）沒有時段可以編輯
    val noSlots = editingDuty?.isSingle == true
    val list = if (noSlots) emptyList() else data.list(ref)
    val unitTitle = when (ref) {
        ListRef.Rosters -> "編組"
        ListRef.Duties -> "勤務"
        else -> ref.title
    }
    val pageTitle = when {
        editingRoster != null -> "${editingRoster.name}的項目"
        editingDuty != null -> "${editingDuty.name}設定"
        else -> "名單設定"
    }

    BackHandler(enabled = subRef != null) { editing = null }

    fun say(message: String, undo: AppData? = null) =
        notice.show(message, undo?.let { before -> { onUpdate { before } } })

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Text(pageTitle, fontWeight = FontWeight.Bold)
                    },
                    navigationIcon = {
                        IconButton(onClick = { if (subRef != null) editing = null else onBack() }) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "返回")
                        }
                    },
                    actions = {
                        if (subRef == null) {
                            TextButton(onClick = { backup = true }) { Text("匯出匯入") }
                            TextButton(onClick = { about = true }) {
                                Text("v${CURRENT_RELEASE.version}")
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                )
            }
        },
        // 分頁放在底部，單手好按；進到項目、時段子頁時隱藏
        bottomBar = {
            if (subRef == null) {
                BottomTabs(
                    tabs = ListRef.tabs.map { k -> tabIcons(k).let { (off, on) -> BottomTab(k.title, data.list(k).size, off, on) } },
                    selected = tab,
                    onSelect = { tab = it },
                )
            }
        },
        floatingActionButton = {
            // 提示膠囊放在新增按鈕左邊，有提示時按鈕縮成只有「＋」
            Row(verticalAlignment = Alignment.CenterVertically) {
                NoticePill(notice, maxWidth = 240.dp)
                if (!noSlots) {
                    Spacer(Modifier.width(10.dp))
                    ExtendedFloatingActionButton(
                        onClick = { adding = true },
                        expanded = notice.current == null,
                        icon = { Icon(Icons.Rounded.Add, "新增$unitTitle") },
                        text = { Text("新增$unitTitle") },
                        containerColor = LocalExtra.current.ink,
                        contentColor = LocalExtra.current.onInk,
                    )
                }
            }
        },
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        ) {
            item {
                Row(Modifier.padding(start = 4.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Info, null, tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(hint(ref, data), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (ref == ListRef.Rosters) {
                item(key = "auto-join") {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        modifier = Modifier.padding(bottom = 16.dp),
                    ) {
                        Row(
                            Modifier.fillMaxWidth().clickable { onUpdate { it.setAutoJoin(!it.autoJoin) } }
                                .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("自動排入編組", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    if (data.autoJoin) "沒有事故的人自動列在編組裡，例如「操課（18）：…」"
                                    else "要自己指派項目，沒指派的人列為未分配，送出前會提醒",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(checked = data.autoJoin, onCheckedChange = { v -> onUpdate { it.setAutoJoin(v) } })
                        }
                    }
                }
            }
            if (editingRoster != null) {
                item(key = "split") {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        modifier = Modifier.padding(bottom = 16.dp),
                    ) {
                        Row(
                            Modifier.fillMaxWidth().clickable { onUpdate { it.setSplit(editingRoster.id, !editingRoster.split) } }
                                .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("分上下午", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    "上午、下午各排一次，複製時分成【上午】【下午】",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(checked = editingRoster.split, onCheckedChange = { v -> onUpdate { it.setSplit(editingRoster.id, v) } })
                        }
                    }
                }
            }
            if (editingDuty != null) {
                item(key = "timed") {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        modifier = Modifier.padding(bottom = 8.dp),
                    ) {
                        Row(
                            Modifier.fillMaxWidth()
                                .clickable { onUpdate { it.setDutyTimed(editingDuty.id, editingDuty.isSingle) } }
                                .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("分時段", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    if (editingDuty.isSingle) "目前不分時段：每天直接列人，例如「${editingDuty.name}：王小明、李大華」"
                                    else "每天照下面的時段排，例如「06-08：王小明」",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = !editingDuty.isSingle,
                                onCheckedChange = { v -> onUpdate { it.setDutyTimed(editingDuty.id, v) } },
                            )
                        }
                    }
                }
                item(key = "as-absence") {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        modifier = Modifier.padding(bottom = 16.dp),
                    ) {
                        Row(
                            Modifier.fillMaxWidth()
                                .clickable { onUpdate { it.setDutyAsAbsence(editingDuty.id, !editingDuty.countsAsAbsence) } }
                                .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("算在事故", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    "排到的人算事故、不用分配編組，複製時列在事故裡（例如「${editingDuty.name}（2）：…」）；" +
                                        "關掉則接在編組後面另外列出",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = editingDuty.countsAsAbsence,
                                onCheckedChange = { v -> onUpdate { it.setDutyAsAbsence(editingDuty.id, v) } },
                            )
                        }
                    }
                }
            }
            if (list.isEmpty() && !noSlots) {
                item {
                    Column(Modifier.fillMaxWidth().padding(vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("還沒有$unitTitle", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.outline)
                        if (ref == ListRef.People) {
                            TextButton(onClick = { onUpdate { it.addNames(ListRef.People, AppData.SAMPLE_NAMES).first } }) {
                                Text("載入 20 人範例名單")
                            }
                        }
                    }
                }
            }
            itemsIndexed(list, key = { _, it -> it.id }) { i, item ->
                val shape = when {
                    list.size == 1 -> MaterialTheme.shapes.medium
                    i == 0 -> MaterialTheme.shapes.medium.copy(bottomStart = CornerSize(0), bottomEnd = CornerSize(0))
                    i == list.lastIndex -> MaterialTheme.shapes.medium.copy(topStart = CornerSize(0), topEnd = CornerSize(0))
                    else -> RectangleShape
                }
                val canDelete = ref != ListRef.Rosters || list.size > 1
                Surface(shape = shape, color = MaterialTheme.colorScheme.surfaceContainerLowest, modifier = Modifier.animateItem()) {
                    Column {
                        Row(
                            Modifier.fillMaxWidth().clickable { renaming = item }.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "${i + 1}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.outline,
                                modifier = Modifier.width(28.dp),
                            )
                            if (ref == ListRef.People) {
                                Box(
                                    Modifier
                                        .padding(end = 12.dp)
                                        .size(26.dp)
                                        .clip(CircleShape)
                                        .background(personColor(item.color, MaterialTheme.colorScheme.surfaceContainerLowest))
                                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                                        .clickable { coloring = item.id },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (item.color == null) {
                                        Icon(Icons.Rounded.Palette, "設定${item.name}的底色", tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(14.dp))
                                    }
                                }
                            }
                            if (ref == ListRef.Rosters || ref == ListRef.Duties) {
                                val isRoster = ref == ListRef.Rosters
                                Column(Modifier.weight(1f)) {
                                    Text(item.name, style = MaterialTheme.typography.bodyLarge)
                                    Row(
                                        Modifier.clip(MaterialTheme.shapes.small)
                                            .clickable { editing = (if (isRoster) ListRef.Tasks(item.id) else ListRef.Slots(item.id)).key }
                                            .padding(top = 2.dp, bottom = 2.dp, end = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            if (isRoster) "${data.roster(item.id)?.tasks?.size ?: 0} 個項目．編輯"
                                            else data.duty(item.id).let { d -> if (d?.isSingle == true) "不分時段．設定" else "${d?.slots?.size ?: 0} 個時段．編輯" },
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                        Icon(
                                            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                            "編輯${item.name}的" + if (isRoster) "項目" else "時段",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            } else {
                                Text(item.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                            }
                            IconButton(onClick = { onUpdate { it.move(ref, item.id, -1) } }, enabled = i > 0) {
                                Icon(Icons.Rounded.KeyboardArrowUp, "上移")
                            }
                            IconButton(onClick = { onUpdate { it.move(ref, item.id, 1) } }, enabled = i < list.lastIndex) {
                                Icon(Icons.Rounded.KeyboardArrowDown, "下移")
                            }
                            IconButton(
                                onClick = {
                                    val before = data
                                    onUpdate { it.remove(ref, item.id) }
                                    say("已刪除「${item.name}」", undo = before)
                                },
                                enabled = canDelete,
                            ) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    "刪除",
                                    tint = if (canDelete) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outlineVariant,
                                )
                            }
                        }
                        if (i < list.lastIndex) HorizontalDivider(Modifier.padding(start = 44.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh)
                    }
                }
            }
        }
    }

    if (adding) {
        AddDialog(
            title = unitTitle,
            ref = ref,
            onDismiss = { adding = false },
            onConfirm = { raw ->
                adding = false
                var n = 0
                onUpdate { d -> d.addNames(ref, raw).also { n = it.second }.first }
                val dup = parseNames(raw).size - n
                say("已加入 $n ${ref.unit}" + if (dup > 0) "，$dup 個重複略過" else "")
            },
        )
    }

    BackupHost(data, open = backup, onClose = { backup = false }, onUpdate = onUpdate, say = ::say)

    if (about) {
        ReleaseNotesDialog(title = "版本資訊", releases = RELEASES, onDismiss = { about = false }, button = "關閉")
    }

    coloring?.let { id ->
        val person = data.people.firstOrNull { it.id == id }
        if (person == null) coloring = null else {
            AlertDialog(
                onDismissRequest = { coloring = null },
                title = { Text("${person.name}的底色") },
                text = {
                    Column {
                        Text(
                            "選人和編組時名字會用這個顏色，例如幹部、各班用不同顏色。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 16.dp),
                        )
                        ColorRow(selected = person.color, onPick = { key -> onUpdate { it.setColor(id, key) }; coloring = null })
                    }
                },
                confirmButton = { TextButton(onClick = { coloring = null }) { Text("完成") } },
            )
        }
    }

    renaming?.let { item ->
        var text by remember(item.id) { mutableStateOf(item.name) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text(if (ref is ListRef.Slots) "修改時段" else "修改名稱") },
            text = { OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true, modifier = Modifier.fillMaxWidth()) },
            confirmButton = {
                Button(onClick = { onUpdate { it.rename(ref, item.id, text) }; renaming = null }, enabled = text.isNotBlank()) { Text("儲存") }
            },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("取消") } },
        )
    }
}

@Composable
private fun AddDialog(title: String, ref: ListRef, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    val count = parseNames(text).size
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("新增$title") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    minLines = 5,
                    maxLines = 10,
                    placeholder = { Text(placeholder(ref)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    "一行一個，或用逗號、頓號分隔，可以一次加很多個。" +
                        if (ref == ListRef.Rosters) "名稱後面會自動加上「編組」。" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(text) }, enabled = count > 0) { Text(if (count > 0) "加入 $count ${ref.unit}" else "加入") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}
