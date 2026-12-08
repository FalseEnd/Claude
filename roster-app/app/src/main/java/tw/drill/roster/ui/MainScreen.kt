package tw.drill.roster.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.border
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import tw.drill.roster.AppData
import tw.drill.roster.Item
import tw.drill.roster.ListRef
import tw.drill.roster.Roster
import tw.drill.roster.mmdd
import tw.drill.roster.weekday

/** 選人視窗要編輯的對象。 */
sealed interface PickTarget {
    data class Absence(val typeId: String) : PickTarget
    data class Task(val taskId: String) : PickTarget
    data class Guard(val slotId: String) : PickTarget
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MainScreen(
    data: AppData,
    onUpdate: ((AppData) -> AppData) -> Unit,
    onOpenSettings: (ListRef?) -> Unit,
    initialPreview: Boolean = false,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var picker by remember { mutableStateOf<PickTarget?>(null) }
    var personSheet by remember { mutableStateOf<String?>(null) }
    var showPreview by remember { mutableStateOf(initialPreview) }
    var showDate by remember { mutableStateOf(false) }
    var showAuto by remember { mutableStateOf(false) }
    var pendingSend by remember { mutableStateOf<(() -> Unit)?>(null) }

    /** 改資料並顯示可以復原的提示。 */
    fun act(message: String, f: (AppData) -> AppData) {
        val before = data
        onUpdate(f)
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            if (snackbar.showSnackbar(message, "復原", withDismissAction = false) == SnackbarResult.ActionPerformed) {
                onUpdate { before }
            }
        }
    }

    fun toast(message: String) = scope.launch {
        snackbar.currentSnackbarData?.dismiss()
        snackbar.showSnackbar(message)
    }

    /** 有人沒分配時先確認，避免漏人。 */
    fun guarded(action: () -> Unit) {
        if (data.unassigned.isNotEmpty() && data.present.isNotEmpty()) pendingSend = action else action()
    }

    val doCopy: () -> Unit = {
        copyText(context, data.toText())
        toast("已複製，可以直接貼到群組")
    }
    val doShare: () -> Unit = { shareText(context, data.toText()) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (data.people.isNotEmpty()) {
                ActionBar(
                    onPreview = { showPreview = true },
                    onCopy = { guarded(doCopy) },
                    onShare = { guarded(doShare) },
                )
            }
        },
    ) { pad ->
        LazyColumn(
            contentPadding = PaddingValues(bottom = pad.calculateBottomPadding() + 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Hero(
                    data = data,
                    onPickDate = { showDate = true },
                    onSelect = { id -> onUpdate { it.select(id) } },
                    onAddRoster = { onOpenSettings(ListRef.Rosters) },
                    onSettings = { onOpenSettings(null) },
                    onClearAbsences = { act("已清除事故") { it.clearAbsences() } },
                    onClearAssign = { act("已清除${data.title}") { it.clearAssign() } },
                    onClearGuard = { act("已清除衛哨") { it.clearGuard() } },
                )
            }

            if (data.people.isEmpty()) {
                item {
                    EmptyRoster(
                        onSettings = { onOpenSettings(ListRef.People) },
                        onSample = { onUpdate { AppData.sample().copy(dateEpochDay = it.dateEpochDay, mode = it.mode) } },
                    )
                }
                return@LazyColumn
            }

            // ---------- 事故 ----------
            item {
                SectionTitle(
                    icon = Icons.Default.EventBusy,
                    title = "事故",
                    trailing = "共 ${data.absentCount} 人",
                    tint = MaterialTheme.colorScheme.tertiary,
                )
            }
            val activeTypes = data.absenceTypes.filter { data.absentOf(it.id).isNotEmpty() }
            items(activeTypes, key = { "a-" + it.id }) { t ->
                GroupCard(
                    title = t.name,
                    members = data.absentOf(t.id),
                    accent = MaterialTheme.colorScheme.tertiary,
                    chipColor = MaterialTheme.colorScheme.tertiaryContainer,
                    onChipColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    emptyHint = "",
                    onAdd = { picker = PickTarget.Absence(t.id) },
                    onMember = { personSheet = it.id },
                    modifier = Modifier.animateItem(),
                )
            }
            val idleTypes = data.absenceTypes.filter { data.absentOf(it.id).isEmpty() }
            if (idleTypes.isNotEmpty()) {
                item(key = "idle-types") {
                    Column(Modifier.padding(horizontal = 16.dp).animateItem()) {
                        if (activeTypes.isEmpty()) {
                            Text(
                                "今天沒有事故的話可以跳過；有的話點下面的類別選人。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 8.dp, start = 4.dp),
                            )
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            idleTypes.forEach { t ->
                                AddPill(t.name) { picker = PickTarget.Absence(t.id) }
                            }
                        }
                    }
                }
            }

            // ---------- 編組 ----------
            item { Column {
                Spacer(Modifier.height(4.dp))
                val done = data.present.size - data.unassigned.size
                Row(Modifier.padding(start = 20.dp, end = 8.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Groups, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(data.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (data.tasks.isEmpty()) "" else "已分配 $done / ${data.present.size}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    data.current?.let { r ->
                        TextButton(onClick = { onOpenSettings(ListRef.Tasks(r.id)) }) {
                            Icon(Icons.Default.Edit, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("編輯項目")
                        }
                    }
                }
                val progress by animateFloatAsState(
                    if (data.present.isEmpty()) 1f else done.toFloat() / data.present.size, label = "p",
                )
                if (data.tasks.isNotEmpty()) LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 8.dp).height(6.dp)
                        .clip(CircleShape),
                    color = if (data.unassigned.isEmpty()) LocalExtra.current.ok else MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    drawStopIndicator = {},
                )
            } }
            item(key = "pool") {
                Box(Modifier.animateItem()) {
                    PoolCard(
                        data = data,
                        onPerson = { personSheet = it.id },
                        onAuto = { showAuto = true },
                    )
                }
            }
            if (data.tasks.isEmpty()) {
                item(key = "no-tasks") {
                    Surface(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).animateItem(),
                        shape = MaterialTheme.shapes.medium,
                        color = LocalExtra.current.okContainer,
                        contentColor = LocalExtra.current.onOkContainer,
                    ) {
                        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.CheckCircle, null, tint = LocalExtra.current.ok)
                            Spacer(Modifier.width(10.dp))
                            Text(
                                "${data.title}不分項目，在營 ${data.present.size} 人都參加。需要分組再點「編輯項目」新增。",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            }
            items(data.tasks, key = { "t-" + data.currentId + it.id }) { t ->
                GroupCard(
                    title = t.name,
                    members = data.membersOf(t.id),
                    accent = MaterialTheme.colorScheme.primary,
                    chipColor = MaterialTheme.colorScheme.primaryContainer,
                    onChipColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    emptyHint = "點右邊 ＋ 選人",
                    onAdd = { picker = PickTarget.Task(t.id) },
                    onMember = { personSheet = it.id },
                    modifier = Modifier.animateItem(),
                )
            }

            // ---------- 衛哨 ----------
            item(key = "guard-title") {
                Row(
                    Modifier.padding(start = 20.dp, end = 8.dp, top = 8.dp).animateItem(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Default.Shield, null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("衛哨", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "${data.guardSlots.count { data.guardOf(it.id).isNotEmpty() }} / ${data.guardSlots.size} 班",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { onOpenSettings(ListRef.Guard) }) {
                        Icon(Icons.Default.Schedule, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("編輯時段")
                    }
                }
            }
            item(key = "guard") {
                GuardCard(
                    data = data,
                    onSlot = { picker = PickTarget.Guard(it) },
                    onAddSlot = { onOpenSettings(ListRef.Guard) },
                    modifier = Modifier.animateItem(),
                )
            }
        }
    }

    // ---------- 視窗 ----------

    picker?.let { target ->
        when (target) {
            is PickTarget.Guard -> Unit
            is PickTarget.Absence -> {
                val type = data.absenceTypes.firstOrNull { it.id == target.typeId }
                if (type == null) picker = null else {
                    val others = data.people.filter { it.id in data.absences && data.absences[it.id] != type.id }
                    PickerSheet(
                        title = "${type.name}：選擇人員",
                        groups = listOf(
                            "在營人員" to data.people.filter { it.id !in data.absences || data.absences[it.id] == type.id },
                            "其他事故（選了會改成${type.name}）" to others,
                        ),
                        initial = data.absentOf(type.id).map { it.id }.toSet(),
                        statusOf = { p -> data.absences[p.id]?.takeIf { it != type.id }?.let(data::nameOf) ?: data.assign[p.id]?.let(data::nameOf) },
                        quickLabel = null,
                        quickIds = emptySet(),
                        onDismiss = { picker = null },
                        onConfirm = { sel ->
                            onUpdate { it.setAbsenceMembers(type.id, sel) }
                            picker = null
                        },
                    )
                }
            }
            is PickTarget.Task -> {
                val task = data.tasks.firstOrNull { it.id == target.taskId }
                if (task == null) picker = null else {
                    val free = data.unassigned
                    val mine = data.membersOf(task.id)
                    val elsewhere = data.present.filter { it !in free && it !in mine }
                    PickerSheet(
                        title = "${task.name}：選擇人員",
                        groups = listOf(
                            "待分配" to (mine + free).sortedBy { data.people.indexOf(it) },
                            "已在其他組（選了會移過來）" to elsewhere,
                        ),
                        initial = mine.map { it.id }.toSet(),
                        statusOf = { p -> data.assign[p.id]?.takeIf { it != task.id }?.let(data::nameOf) },
                        quickLabel = "全選待分配",
                        quickIds = free.map { it.id }.toSet(),
                        onDismiss = { picker = null },
                        onConfirm = { sel ->
                            onUpdate { it.setTaskMembers(task.id, sel) }
                            picker = null
                        },
                    )
                }
            }
        }
    }

    (picker as? PickTarget.Guard)?.let { target ->
        val slot = data.guardSlots.firstOrNull { it.id == target.slotId }
        if (slot == null) picker = null else {
            PickerSheet(
                title = "衛哨 ${slot.name}",
                groups = listOf("在營人員" to data.present),
                initial = data.guardOf(slot.id).map { it.id }.toSet(),
                statusOf = { p ->
                    data.guardSlotsOf(p.id).filter { it.id != slot.id }.joinToString(" ") { it.name }.ifEmpty { null }
                        ?: data.assign[p.id]?.let(data::nameOf)
                },
                quickLabel = null,
                quickIds = emptySet(),
                onDismiss = { picker = null },
                onConfirm = { sel ->
                    onUpdate { it.setGuardMembers(slot.id, sel) }
                    picker = null
                },
            )
        }
    }

    personSheet?.let { id ->
        val person = data.people.firstOrNull { it.id == id }
        if (person == null) personSheet = null else {
            PersonSheet(
                data = data,
                person = person,
                onDismiss = { personSheet = null },
                onAssign = { taskId -> onUpdate { it.markAbsent(id, null).assignOne(id, taskId) }; personSheet = null },
                onAbsent = { typeId -> onUpdate { it.markAbsent(id, typeId) }; personSheet = null },
                onToggleGuard = { slotId -> onUpdate { it.markAbsent(id, null).toggleGuard(slotId, id) } },
            )
        }
    }

    if (showPreview) {
        PreviewSheet(
            text = data.toText(),
            unassigned = data.unassigned.size,
            onDismiss = { showPreview = false },
            onCopy = { showPreview = false; guarded(doCopy) },
            onShare = { showPreview = false; guarded(doShare) },
        )
    }

    if (showAuto) {
        AutoDialog(
            data = data,
            onDismiss = { showAuto = false },
            onConfirm = { ids ->
                showAuto = false
                act("已平均分配 ${data.unassigned.size} 員") { it.autoDistribute(ids) }
            },
        )
    }

    pendingSend?.let { action ->
        AlertDialog(
            onDismissRequest = { pendingSend = null },
            icon = { Icon(Icons.Default.Groups, null) },
            title = { Text("還有 ${data.unassigned.size} 員沒有任務") },
            text = { Text(data.unassigned.joinToString("、") { it.name } + "\n\n每個人都要有事情，確定要先送出嗎？") },
            confirmButton = { TextButton(onClick = { pendingSend = null; action() }) { Text("仍要送出") } },
            dismissButton = { Button(onClick = { pendingSend = null }) { Text("回去分配") } },
        )
    }

    if (showDate) {
        val state = rememberDatePickerState(initialSelectedDateMillis = data.dateEpochDay * 86_400_000L)
        DatePickerDialog(
            onDismissRequest = { showDate = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { ms -> onUpdate { it.copy(dateEpochDay = ms / 86_400_000L) } }
                    showDate = false
                }) { Text("確定") }
            },
            dismissButton = { TextButton(onClick = { showDate = false }) { Text("取消") } },
        ) { DatePicker(state = state, showModeToggle = false) }
    }
}

// ---------- 頂部 ----------

@Composable
private fun Hero(
    data: AppData,
    onPickDate: () -> Unit,
    onSelect: (String) -> Unit,
    onAddRoster: () -> Unit,
    onSettings: () -> Unit,
    onClearAbsences: () -> Unit,
    onClearAssign: () -> Unit,
    onClearGuard: () -> Unit,
) {
    val extra = LocalExtra.current
    var menu by remember { mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
            .background(Brush.verticalGradient(listOf(extra.heroTop, extra.heroBottom)))
            .statusBarsPadding()
            .padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("編組助手", color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.labelLarge)
                Row(
                    Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = onPickDate).padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "${mmdd(data.date)}（${weekday(data.date)}）",
                        color = Color.White,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.Default.CalendarMonth, "改日期", tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(20.dp))
                }
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "更多", tint = Color.White) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text("清除所有事故") },
                        leadingIcon = { Icon(Icons.Default.EventBusy, null) },
                        onClick = { menu = false; onClearAbsences() },
                    )
                    DropdownMenuItem(
                        text = { Text("清除本次${data.title}") },
                        leadingIcon = { Icon(Icons.Default.DeleteSweep, null) },
                        onClick = { menu = false; onClearAssign() },
                    )
                    DropdownMenuItem(
                        text = { Text("清除衛哨") },
                        leadingIcon = { Icon(Icons.Default.Shield, null) },
                        onClick = { menu = false; onClearGuard() },
                    )
                }
            }
            IconButton(onClick = onSettings) { Icon(Icons.Default.Settings, "名單設定", tint = Color.White) }
        }

        Spacer(Modifier.height(14.dp))
        RosterChips(data.rosters, data.current?.id, onSelect, onAddRoster)
        Spacer(Modifier.height(18.dp))

        Row(Modifier.fillMaxWidth().padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Stat("實到", data.actual, Color.White, Modifier.weight(1f))
            StatDivider()
            Stat("應到", data.expected, Color.White.copy(alpha = 0.9f), Modifier.weight(1f))
            StatDivider()
            Stat("事故", data.absentCount, Color(0xFFFFC7A8), Modifier.weight(1f))
        }
    }
}

/** 編組種類：可以左右滑，最後一個「＋」新增。 */
@Composable
private fun RosterChips(rosters: List<Roster>, currentId: String?, onSelect: (String) -> Unit, onAdd: () -> Unit) {
    val state = rememberLazyListState()
    val index = rosters.indexOfFirst { it.id == currentId }
    LaunchedEffect(index) { if (index >= 0) state.animateScrollToItem(index) }
    LazyRow(
        state = state,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(end = 12.dp),
    ) {
        items(rosters, key = { it.id }) { r ->
            val selected = r.id == currentId
            Box(
                Modifier
                    .clip(CircleShape)
                    .background(if (selected) Color.White else Color.Black.copy(alpha = 0.18f))
                    .clickable { onSelect(r.id) }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Text(
                    r.name,
                    color = if (selected) LocalExtra.current.heroTop else Color.White.copy(alpha = 0.9f),
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    style = MaterialTheme.typography.titleSmall,
                )
            }
        }
        item(key = "add") {
            Box(
                Modifier
                    .clip(CircleShape)
                    .border(1.dp, Color.White.copy(alpha = 0.45f), CircleShape)
                    .clickable(onClick = onAdd)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Add, null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(2.dp))
                    Text("編組", color = Color.White, style = MaterialTheme.typography.titleSmall)
                }
            }
        }
    }
}

@Composable
private fun Stat(label: String, value: Int, color: Color, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.labelLarge)
        Row(verticalAlignment = Alignment.Bottom) {
            Text("$value", color = color, fontSize = 38.sp, fontWeight = FontWeight.Black, lineHeight = 42.sp)
        }
    }
}

@Composable
private fun StatDivider() =
    Box(Modifier.width(1.dp).height(36.dp).background(Color.White.copy(alpha = 0.2f)))

// ---------- 區塊 ----------

@Composable
private fun SectionTitle(icon: ImageVector, title: String, trailing: String, tint: Color) {
    Row(Modifier.padding(horizontal = 20.dp).padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(8.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        Text(trailing, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GroupCard(
    title: String,
    members: List<Item>,
    accent: Color,
    chipColor: Color,
    onChipColor: Color,
    emptyHint: String,
    onAdd: () -> Unit,
    onMember: (Item) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        shadowElevation = 1.dp,
    ) {
        Row(Modifier.animateContentSize()) {
            Box(Modifier.width(5.dp).heightIn(min = 64.dp).background(if (members.isEmpty()) accent.copy(alpha = 0.25f) else accent))
            Column(Modifier.weight(1f).padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(8.dp))
                    CountBadge(members.size, accent)
                    Spacer(Modifier.weight(1f))
                    FilledTonalIconButton(
                        onClick = onAdd,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = chipColor, contentColor = onChipColor),
                    ) { Icon(Icons.AutoMirrored.Filled.PlaylistAdd, "選擇$title 人員") }
                }
                if (members.isEmpty()) {
                    if (emptyHint.isNotEmpty()) {
                        Text(emptyHint, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.outline)
                    }
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(top = 2.dp, end = 6.dp),
                    ) {
                        members.forEach { p -> NameChip(p.name, chipColor, onChipColor) { onMember(p) } }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GuardCard(data: AppData, onSlot: (String) -> Unit, onAddSlot: () -> Unit, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp),
        shape = MaterialTheme.shapes.medium,
        color = cs.surfaceContainerLowest,
        shadowElevation = 1.dp,
    ) {
        Column {
            if (data.guardSlots.isEmpty()) {
                TextButton(onClick = onAddSlot, modifier = Modifier.padding(8.dp)) { Text("還沒有衛哨時段，點這裡新增") }
            }
            data.guardSlots.forEachIndexed { i, slot ->
                val people = data.guardOf(slot.id)
                Row(
                    Modifier.fillMaxWidth().clickable { onSlot(slot.id) }.heightIn(min = 52.dp)
                        .padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        slot.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (people.isEmpty()) cs.outline else cs.secondary,
                        modifier = Modifier.width(96.dp),
                    )
                    if (people.isEmpty()) {
                        Text("未排", style = MaterialTheme.typography.bodyMedium, color = cs.outlineVariant, modifier = Modifier.weight(1f))
                    } else {
                        FlowRow(
                            Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            people.forEach { p -> NameChip(p.name, cs.secondaryContainer, cs.onSecondaryContainer) { onSlot(slot.id) } }
                        }
                    }
                    IconButton(onClick = { onSlot(slot.id) }) {
                        Icon(Icons.AutoMirrored.Filled.PlaylistAdd, "選擇${slot.name}衛哨人員", tint = cs.secondary)
                    }
                }
                if (i < data.guardSlots.lastIndex) HorizontalDivider(color = cs.surfaceContainerHigh)
            }
        }
    }
}

@Composable
private fun CountBadge(n: Int, color: Color) {
    Box(
        Modifier.clip(CircleShape).background(if (n == 0) color.copy(alpha = 0.12f) else color).padding(horizontal = 9.dp, vertical = 2.dp),
    ) {
        Text(
            "$n",
            color = if (n == 0) color else MaterialTheme.colorScheme.surface,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
fun NameChip(name: String, container: Color, content: Color, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = CircleShape, color = container, contentColor = content) {
        Text(
            name,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.heightIn(min = 34.dp).padding(horizontal = 14.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun AddPill(label: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        contentColor = MaterialTheme.colorScheme.tertiary,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f)),
    ) {
        Row(Modifier.padding(start = 10.dp, end = 14.dp, top = 7.dp, bottom = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Add, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text(label, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PoolCard(data: AppData, onPerson: (Item) -> Unit, onAuto: () -> Unit) {
    val left = data.unassigned
    val extra = LocalExtra.current
    if (data.present.isEmpty() || data.tasks.isEmpty()) return
    if (left.isEmpty()) {
        Surface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            shape = MaterialTheme.shapes.medium,
            color = extra.okContainer,
            contentColor = extra.onOkContainer,
        ) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.CheckCircle, null, tint = extra.ok)
                Spacer(Modifier.width(10.dp))
                Text("在營 ${data.present.size} 員都有任務了，可以送出", fontWeight = FontWeight.Medium)
            }
        }
        return
    }
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Column(Modifier.padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("待分配 ${left.size} 員", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("點名字直接指派，或一鍵平均分配", style = MaterialTheme.typography.bodySmall)
                }
                if (data.tasks.isNotEmpty()) {
                    FilledTonalButton(
                        onClick = onAuto,
                        contentPadding = PaddingValues(horizontal = 14.dp),
                    ) {
                        Icon(Icons.Default.AutoAwesome, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("平均分配")
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                left.forEach { p ->
                    NameChip(p.name, MaterialTheme.colorScheme.surfaceContainerLowest, MaterialTheme.colorScheme.onSurface) { onPerson(p) }
                }
            }
        }
    }
}

@Composable
private fun EmptyRoster(onSettings: () -> Unit, onSample: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
        Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier.size(72.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Default.Groups, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(38.dp)) }
            Spacer(Modifier.height(16.dp))
            Text("先建立人員名單", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(
                "名單只要輸入一次，之後編組都用點選的。\n可以從 LINE 複製整串名字一次貼上。",
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(20.dp))
            Button(onClick = onSettings, modifier = Modifier.fillMaxWidth().height(48.dp)) { Text("輸入人員名單") }
            TextButton(onClick = onSample) { Text("先用範例名單試試看") }
        }
    }
}

@Composable
private fun ActionBar(onPreview: () -> Unit, onCopy: () -> Unit, onShare: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shadowElevation = 8.dp) {
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedButton(onClick = onPreview, modifier = Modifier.weight(1f).height(52.dp)) {
                Icon(Icons.Default.Visibility, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("預覽")
            }
            Button(onClick = onCopy, modifier = Modifier.weight(1.4f).height(52.dp)) {
                Icon(Icons.Default.ContentCopy, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("複製文字", fontWeight = FontWeight.Bold)
            }
            FilledTonalButton(onClick = onShare, modifier = Modifier.weight(1f).height(52.dp)) {
                Icon(Icons.Default.Share, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("分享")
            }
        }
    }
}

@Composable
private fun AutoDialog(data: AppData, onDismiss: () -> Unit, onConfirm: (List<String>) -> Unit) {
    val chosen = remember { mutableStateListOf<String>().apply { addAll(data.tasks.map { it.id }) } }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.AutoAwesome, null) },
        title = { Text("平均分配 ${data.unassigned.size} 員") },
        text = {
            Column {
                Text("要分到哪些項目？已分好的人不會動。", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(8.dp))
                LazyColumn(Modifier.heightIn(max = 320.dp)) {
                    items(data.tasks, key = { it.id }) { t ->
                        Row(
                            Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small)
                                .clickable { if (t.id in chosen) chosen.remove(t.id) else chosen.add(t.id) },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = t.id in chosen, onCheckedChange = null, modifier = Modifier.padding(12.dp))
                            Text(t.name, modifier = Modifier.weight(1f))
                            Text("目前 ${data.membersOf(t.id).size}", color = MaterialTheme.colorScheme.outline, style = MaterialTheme.typography.labelMedium)
                            Spacer(Modifier.width(8.dp))
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(chosen.toList()) }, enabled = chosen.isNotEmpty()) { Text("分配") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

// ---------- 複製 / 分享 ----------

fun copyText(context: Context, text: String) {
    context.getSystemService(ClipboardManager::class.java)
        ?.setPrimaryClip(ClipData.newPlainText("編組", text))
}

fun shareText(context: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(send, "分享編組").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
