package tw.drill.roster.ui

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.RoundedCornerShape
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.EventBusy
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import tw.drill.roster.GUARD_ID
import tw.drill.roster.MEAL_ID
import tw.drill.roster.mmdd
import java.time.LocalDate
import tw.drill.roster.weekday

/** 選人視窗要編輯的對象。 */
sealed interface PickTarget {
    data class Absence(val typeId: String) : PickTarget
    data class Task(val taskId: String) : PickTarget
}

/** 主畫面左右留白 */
internal val Gutter = 20.dp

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
    val notice = rememberNoticeState()

    var picker by remember { mutableStateOf<PickTarget?>(null) }
    var personSheet by remember { mutableStateOf<String?>(null) }
    var showPreview by remember { mutableStateOf(initialPreview) }
    var showDate by remember { mutableStateOf(false) }
    var showAuto by remember { mutableStateOf(false) }
    var pendingSend by remember { mutableStateOf<(() -> Unit)?>(null) }
    /** 正在改的勤務列：(勤務 id, 第幾列；null＝新增) */
    var dutyEdit by remember { mutableStateOf<Pair<String, Int?>?>(null) }
    var pasting by remember { mutableStateOf<String?>(null) }

    /** 改資料並顯示可以復原的提示。 */
    fun act(message: String, f: (AppData) -> AppData) {
        val before = data
        onUpdate(f)
        notice.show(message) { onUpdate { before } }
    }

    fun toast(message: String) = notice.show(message)

    /** 有人沒分配時先確認，避免漏人。 */
    fun guarded(action: () -> Unit) {
        if (data.missing.isNotEmpty()) pendingSend = action else action()
    }

    val doCopy: () -> Unit = {
        copyText(context, data.toText())
        toast("已複製，可以直接貼到群組")
    }
    val doShare: () -> Unit = { shareText(context, data.toText()) }
    val half = if (data.isPm) "下午" else if (data.split) "上午" else ""

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0),
        // 小提示膠囊：在底部按鈕上方置中，不佔整列
        snackbarHost = { NoticePill(notice, Modifier.padding(bottom = 8.dp)) },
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
        LazyColumn(contentPadding = PaddingValues(bottom = pad.calculateBottomPadding() + 32.dp)) {
            item(key = "header") {
                Header(
                    data = data,
                    onPickDate = { showDate = true },
                    onSelect = { id -> onUpdate { it.select(id) } },
                    onAddRoster = { onOpenSettings(ListRef.Rosters) },
                    onSettings = { onOpenSettings(null) },
                    onClearAbsences = { act("已清除事故") { it.clearAbsences() } },
                    onClearAssign = { act("已清除${data.title}$half") { it.clearAssign() } },
                    onClearDuties = { act("已清除今天的勤務") { it.clearDutyDay() } },
                    onToggleSplit = { data.current?.let { r -> onUpdate { it.setSplit(r.id, !r.split) } } },
                )
            }

            if (data.people.isEmpty()) {
                item {
                    EmptyRoster(
                        onSettings = { onOpenSettings(ListRef.People) },
                        onSample = { onUpdate { it.addNames(ListRef.People, AppData.SAMPLE_NAMES).first } },
                    )
                }
                return@LazyColumn
            }

            // ---------- 事故 ----------
            item(key = "absence-title") {
                SectionHeader(Icons.Rounded.EventBusy, "事故", "${data.absentCount} 人", MaterialTheme.colorScheme.tertiary)
            }
            val activeTypes = data.absenceTypes.filter { data.absentOf(it.id).isNotEmpty() }
            val dutyAbsences = data.dutyAbsences
            if (activeTypes.isNotEmpty() || dutyAbsences.isNotEmpty()) {
                item(key = "absence-card") {
                    GroupedCard(Modifier.animateItem()) {
                        // 餐勤等算事故的勤務：人在下方勤務表排，這裡只顯示
                        dutyAbsences.forEachIndexed { i, (d, ps) ->
                            if (i > 0) RowDivider()
                            GroupRow(
                                title = d.name,
                                members = ps,
                                fallback = MaterialTheme.colorScheme.secondaryContainer,
                                countColor = MaterialTheme.colorScheme.tertiary,
                                emptyHint = "",
                                onAdd = { toast("${d.name}的人在下方「${d.name}」表修改") },
                                onMember = { personSheet = it.id },
                            )
                        }
                        if (dutyAbsences.isNotEmpty() && activeTypes.isNotEmpty()) RowDivider()
                        activeTypes.forEachIndexed { i, t ->
                            if (i > 0) RowDivider()
                            GroupRow(
                                title = t.name,
                                members = data.absentOf(t.id),
                                fallback = MaterialTheme.colorScheme.tertiaryContainer,
                                countColor = MaterialTheme.colorScheme.tertiary,
                                emptyHint = "",
                                onAdd = { picker = PickTarget.Absence(t.id) },
                                onMember = { personSheet = it.id },
                            )
                        }
                    }
                }
            }
            val idleTypes = data.absenceTypes.filter { data.absentOf(it.id).isEmpty() }
            if (idleTypes.isNotEmpty()) {
                item(key = "idle-types") {
                    FlowRow(
                        Modifier.padding(horizontal = Gutter)
                            .padding(top = if (activeTypes.isEmpty() && dutyAbsences.isEmpty()) 0.dp else 10.dp).animateItem(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        idleTypes.forEach { t -> AddPill(t.name) { picker = PickTarget.Absence(t.id) } }
                    }
                }
            }

            // ---------- 編組 ----------
            item(key = "task-title") {
                val done = data.present.size - data.unassigned.size
                SectionHeader(
                    icon = Icons.Rounded.Groups,
                    title = data.title,
                    meta = if (data.tasks.isEmpty()) "" else "$done / ${data.present.size}",
                    tint = MaterialTheme.colorScheme.primary,
                    action = data.current?.let { r -> "編輯項目" to { onOpenSettings(ListRef.Tasks(r.id)) } },
                )
            }
            if (data.split) {
                item(key = "half") {
                    HalfSwitch(
                        pm = data.isPm,
                        amLeft = data.missing.firstOrNull { it.first == "上午" }?.second?.size ?: 0,
                        pmLeft = data.missing.firstOrNull { it.first == "下午" }?.second?.size ?: 0,
                        onPm = { v -> onUpdate { it.setPm(v) } },
                        modifier = Modifier.animateItem(),
                    )
                }
                if (data.isPm && data.assign.isEmpty() && data.current?.assign?.isNotEmpty() == true) {
                    item(key = "copy-am") {
                        TextButton(
                            onClick = { act("下午已照上午排") { it.copyAmToPm() } },
                            modifier = Modifier.padding(horizontal = Gutter - 12.dp).animateItem(),
                        ) { Text("下午照上午排") }
                    }
                }
            }
            if (data.tasks.isNotEmpty()) {
                item(key = "progress") {
                    val done = data.present.size - data.unassigned.size
                    val progress by animateFloatAsState(
                        if (data.present.isEmpty()) 1f else done.toFloat() / data.present.size, label = "p",
                    )
                    val color by animateColorAsState(
                        if (data.unassigned.isEmpty()) LocalExtra.current.ok else MaterialTheme.colorScheme.primary, label = "c",
                    )
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = Gutter).padding(bottom = 12.dp).height(4.dp).clip(CircleShape),
                        color = color,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        drawStopIndicator = {},
                        gapSize = 0.dp,
                    )
                }
                item(key = "pool") {
                    PoolCard(
                        data = data,
                        onPerson = { personSheet = it.id },
                        onAuto = { showAuto = true },
                        modifier = Modifier.animateItem(),
                    )
                }
                item(key = "tasks-" + data.currentId + data.isPm) {
                    GroupedCard(Modifier.animateItem()) {
                        data.tasks.forEachIndexed { i, t ->
                            if (i > 0) RowDivider()
                            GroupRow(
                                title = t.name,
                                members = data.membersOf(t.id),
                                fallback = LocalExtra.current.chip,
                                countColor = MaterialTheme.colorScheme.primary,
                                emptyHint = "尚未指派",
                                onAdd = { picker = PickTarget.Task(t.id) },
                                onMember = { personSheet = it.id },
                            )
                        }
                    }
                }
            } else {
                item(key = "no-tasks") { NoTasksNote(data, Modifier.animateItem()) }
            }

            // ---------- 衛哨、餐勤…（今天） ----------
            data.duties.forEach { d ->
                item(key = "duty-title-${d.id}") {
                    val rows = data.dutyRows(d.id)
                    SectionHeader(
                        icon = when (d.id) {
                            GUARD_ID -> Icons.Rounded.Shield
                            MEAL_ID -> Icons.Rounded.Restaurant
                            else -> Icons.Rounded.TaskAlt
                        },
                        title = d.name,
                        meta = when {
                            d.isSingle -> "${data.peopleOf(rows.first()).size + rows.first().others.size} 人"
                            rows.isEmpty() -> ""
                            else -> "${rows.count { !it.isEmpty }} / ${rows.size}"
                        } +
                            if (d.countsAsAbsence) "．算事故" else "",
                        tint = MaterialTheme.colorScheme.secondary,
                        action = "貼上整週" to { pasting = d.id },
                    )
                }
                item(key = "duty-${d.id}") {
                    DutyCard(
                        data = data,
                        duty = d,
                        onRow = { i -> dutyEdit = d.id to i },
                        onAddRow = { dutyEdit = d.id to null },
                        onSlots = { onOpenSettings(ListRef.Slots(d.id)) },
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }
    }

    // ---------- 視窗 ----------

    when (val target = picker) {
        null -> Unit
        is PickTarget.Absence -> {
            val type = data.absenceTypes.firstOrNull { it.id == target.typeId }
            if (type == null) picker = null else {
                PickerSheet(
                    title = type.name,
                    groups = listOf(
                        "在營人員" to data.people.filter { it.id !in data.absences || data.absences[it.id] == type.id },
                        "其他事故（選了會改成${type.name}）" to data.people.filter { it.id in data.absences && data.absences[it.id] != type.id },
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
                PickerSheet(
                    title = if (half.isEmpty()) task.name else "$half・${task.name}",
                    groups = listOf(
                        "待分配" to (mine + free).sortedBy { data.people.indexOf(it) },
                        "已在其他組（選了會移過來）" to data.present.filter { it !in free && it !in mine },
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

    personSheet?.let { id ->
        val person = data.people.firstOrNull { it.id == id }
        if (person == null) personSheet = null else {
            PersonSheet(
                data = data,
                person = person,
                half = half,
                onDismiss = { personSheet = null },
                onAssign = { taskId -> onUpdate { it.markAbsent(id, null).assignOne(id, taskId) }; personSheet = null },
                onAbsent = { typeId -> onUpdate { it.markAbsent(id, typeId) }; personSheet = null },
                onToggleDuty = { dutyId, i -> onUpdate { it.markAbsent(id, null).toggleDuty(dutyId, i, id) } },
                onColor = { key -> onUpdate { it.setColor(id, key) } },
            )
        }
    }

    if (showPreview) {
        PreviewSheet(
            text = data.toText(),
            unassigned = data.missing.sumOf { it.second.size },
            separator = data.separator,
            showSeparator = data.duties.any { d -> !d.countsAsAbsence && data.dutyRows(d.id).any { !it.isEmpty } },
            onSeparator = { sep -> onUpdate { it.setSeparator(sep) } },
            onDismiss = { showPreview = false },
            onCopy = { showPreview = false; guarded(doCopy) },
            onShare = { showPreview = false; guarded(doShare) },
        )
    }

    dutyEdit?.let { (dutyId, index) ->
        val duty = data.duty(dutyId)
        if (duty == null) dutyEdit = null else key(dutyId, index) {
            DutyRowSheet(
                data = data,
                duty = duty,
                index = index,
                onDismiss = { dutyEdit = null },
                onSave = { label, sel, others ->
                    onUpdate {
                        if (index == null) it.addDutyRow(dutyId, label, sel, others)
                        else it.setDutyRow(dutyId, index, label, sel, others)
                    }
                    dutyEdit = null
                },
                onDelete = {
                    val label = index?.let { data.dutyRows(dutyId).getOrNull(it)?.label }.orEmpty()
                    dutyEdit = null
                    if (index != null) act("已刪除${duty.name} $label") { it.removeDutyRow(dutyId, index) }
                },
            )
        }
    }

    pasting?.let { dutyId ->
        val duty = data.duty(dutyId)
        if (duty == null) pasting = null else {
            PasteDutySheet(
                data = data,
                duty = duty,
                onDismiss = { pasting = null },
                onImport = { days ->
                    pasting = null
                    val range = days.keys.sorted().let { k ->
                        val a = LocalDate.ofEpochDay(k.first()); val b = LocalDate.ofEpochDay(k.last())
                        if (k.size == 1) mmdd(a) else "${mmdd(a)}～${mmdd(b)}"
                    }
                    val note = if (data.dateEpochDay in days) "" else "（不含今天這頁的日期，換日期就看得到）"
                    act("已加入 $range 的${duty.name}$note") { it.importDuty(dutyId, days) }
                },
            )
        }
    }

    if (showAuto) {
        AutoDialog(
            data = data,
            onDismiss = { showAuto = false },
            onConfirm = { ids ->
                showAuto = false
                act("已平均分配 ${data.unassigned.size} 人") { it.autoDistribute(ids) }
            },
        )
    }

    pendingSend?.let { action ->
        val total = data.missing.sumOf { it.second.size }
        AlertDialog(
            onDismissRequest = { pendingSend = null },
            title = { Text("還有 $total 人沒有任務") },
            text = {
                Text(
                    data.missing.joinToString("\n") { (label, ps) ->
                        (if (label.isEmpty()) "" else "$label：") + ps.joinToString("、") { it.name }
                    } + "\n\n每個人都要有事情，確定要先送出嗎？",
                )
            },
            confirmButton = { TextButton(onClick = { pendingSend = null; action() }) { Text("仍要送出") } },
            dismissButton = { Button(onClick = { pendingSend = null }) { Text("回去分配") } },
        )
    }

    // 更新後第一次打開：顯示這次更新了什麼
    val unseen = data.unseenReleases
    if (unseen.isNotEmpty()) {
        ReleaseNotesDialog(
            title = "已更新到 v${unseen.first().version}",
            releases = unseen,
            onDismiss = { onUpdate { it.markSeen() } },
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
private fun Header(
    data: AppData,
    onPickDate: () -> Unit,
    onSelect: (String) -> Unit,
    onAddRoster: () -> Unit,
    onSettings: () -> Unit,
    onClearAbsences: () -> Unit,
    onClearAssign: () -> Unit,
    onClearDuties: () -> Unit,
    onToggleSplit: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val cs = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 8.dp, bottom = 8.dp)) {
        Row(Modifier.padding(start = Gutter, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(
                Modifier.weight(1f).clip(MaterialTheme.shapes.small).clickable(onClick = onPickDate).padding(vertical = 4.dp),
            ) {
                Text("編組助手", style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(mmdd(data.date), style = MaterialTheme.typography.headlineLarge)
                    Text(
                        "  週${weekday(data.date)}",
                        style = MaterialTheme.typography.titleMedium,
                        color = cs.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }
            }
            Box {
                RoundIconButton(Icons.Rounded.MoreHoriz, "更多") { menu = true }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    if (data.tasks.isNotEmpty()) {
                        DropdownMenuItem(
                            text = { Text(if (data.split) "${data.title}改成不分上下午" else "${data.title}改成分上下午") },
                            leadingIcon = { Icon(Icons.Rounded.Schedule, null) },
                            onClick = { menu = false; onToggleSplit() },
                        )
                        HorizontalDivider()
                    }
                    DropdownMenuItem(
                        text = { Text("清除所有事故") },
                        leadingIcon = { Icon(Icons.Rounded.EventBusy, null) },
                        onClick = { menu = false; onClearAbsences() },
                    )
                    DropdownMenuItem(
                        text = { Text("清除${data.title}" + if (data.isPm) "下午" else if (data.split) "上午" else "") },
                        leadingIcon = { Icon(Icons.Rounded.DeleteSweep, null) },
                        onClick = { menu = false; onClearAssign() },
                    )
                    DropdownMenuItem(
                        text = { Text("清除今天的勤務") },
                        leadingIcon = { Icon(Icons.Rounded.Shield, null) },
                        onClick = { menu = false; onClearDuties() },
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            RoundIconButton(Icons.Rounded.Settings, "名單設定", onClick = onSettings)
            Spacer(Modifier.width(12.dp))
        }

        Spacer(Modifier.height(12.dp))
        RosterTabs(data.rosters, data.current?.id, onSelect, onAddRoster)
        Spacer(Modifier.height(16.dp))
        Stats(data, Modifier.padding(horizontal = Gutter))
    }
}

/** 編組種類：可以左右滑，最後一個「＋」新增。 */
@Composable
private fun RosterTabs(rosters: List<Roster>, currentId: String?, onSelect: (String) -> Unit, onAdd: () -> Unit) {
    val state = rememberLazyListState()
    val index = rosters.indexOfFirst { it.id == currentId }
    LaunchedEffect(index) { if (index >= 0) state.animateScrollToItem(index) }
    val extra = LocalExtra.current
    val cs = MaterialTheme.colorScheme
    LazyRow(
        state = state,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = Gutter),
    ) {
        items(rosters, key = { it.id }) { r ->
            val selected = r.id == currentId
            val bg by animateColorAsState(if (selected) extra.ink else cs.surfaceContainerLowest, label = "bg")
            Surface(
                onClick = { onSelect(r.id) },
                shape = CircleShape,
                color = bg,
                contentColor = if (selected) extra.onInk else cs.onSurface,
                border = if (selected) null else BorderStroke(1.dp, cs.outlineVariant),
            ) {
                Text(
                    r.name.removeSuffix("編組").ifEmpty { r.name },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                )
            }
        }
        item(key = "add") {
            Surface(
                onClick = onAdd,
                shape = CircleShape,
                color = Color.Transparent,
                contentColor = cs.onSurfaceVariant,
                border = BorderStroke(1.dp, cs.outlineVariant),
            ) {
                Icon(Icons.Rounded.Add, "新增編組", modifier = Modifier.padding(9.dp).size(20.dp))
            }
        }
    }
}

@Composable
private fun Stats(data: AppData, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(cs.surfaceContainerLowest)
            .border(1.dp, cs.outlineVariant, MaterialTheme.shapes.medium)
            .padding(vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Stat("實到", data.actual, cs.onSurface, Modifier.weight(1f))
        StatDivider()
        Stat("應到", data.expected, cs.onSurface, Modifier.weight(1f))
        StatDivider()
        Stat("事故", data.absentCount, if (data.absentCount > 0) cs.tertiary else cs.onSurface, Modifier.weight(1f))
    }
}

@Composable
private fun Stat(label: String, value: Int, color: Color, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("$value", color = color, fontSize = 32.sp, lineHeight = 36.sp, fontWeight = FontWeight.SemiBold)
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun StatDivider() = Box(Modifier.width(1.dp).height(32.dp).background(MaterialTheme.colorScheme.outlineVariant))

// ---------- 區塊 ----------

@Composable
private fun SectionHeader(
    icon: ImageVector,
    title: String,
    meta: String,
    tint: Color,
    action: Pair<String, () -> Unit>? = null,
) {
    Row(
        Modifier.fillMaxWidth().padding(start = Gutter, end = 8.dp, top = 28.dp, bottom = 10.dp).heightIn(min = 40.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBadge(icon, tint)
        Spacer(Modifier.width(10.dp))
        Text(title, style = MaterialTheme.typography.titleLarge)
        if (meta.isNotEmpty()) {
            Spacer(Modifier.width(8.dp))
            Text(meta, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.weight(1f))
        if (action != null) TextButton(onClick = action.second) { Text(action.first) }
    }
}

/** 白底細框的分組卡片，裡面一列一列用細線隔開。 */
@Composable
internal fun GroupedCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
            .animateContentSize(),
    ) { content() }
}

@Composable
internal fun RowDivider() = HorizontalDivider(Modifier.padding(start = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GroupRow(
    title: String,
    members: List<Item>,
    fallback: Color,
    countColor: Color,
    emptyHint: String,
    onAdd: () -> Unit,
    onMember: (Item) -> Unit,
) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onAdd).padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.width(8.dp))
            Text(
                "${members.size}",
                style = MaterialTheme.typography.labelLarge,
                color = if (members.isEmpty()) MaterialTheme.colorScheme.outline else countColor,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.weight(1f))
            AddButton("選擇$title 人員", onClick = onAdd)
        }
        if (members.isEmpty()) {
            if (emptyHint.isNotEmpty()) {
                Text(emptyHint, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.outline)
            }
        } else {
            FlowRow(
                Modifier.padding(end = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                members.forEach { p -> NameChip(p, fallback) { onMember(p) } }
            }
        }
    }
}

/** 人名小標籤；有設定底色就用設定的顏色。 */
@Composable
fun NameChip(person: Item, fallback: Color, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = personColor(person.color, fallback),
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Text(
            person.name,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.heightIn(min = 34.dp).padding(horizontal = 14.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun AddPill(label: String, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = Color.Transparent,
        contentColor = cs.onSurfaceVariant,
        border = BorderStroke(1.dp, cs.outlineVariant),
    ) {
        Row(Modifier.padding(start = 10.dp, end = 14.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(label, style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** 上午／下午切換，旁邊顯示還有幾人沒排。 */
@Composable
private fun HalfSwitch(pm: Boolean, amLeft: Int, pmLeft: Int, onPm: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val extra = LocalExtra.current
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = Gutter)
            .padding(bottom = 12.dp)
            .clip(CircleShape)
            .background(cs.surfaceContainerHigh)
            .padding(3.dp),
    ) {
        listOf(false to amLeft, true to pmLeft).forEach { (isPm, left) ->
            val selected = isPm == pm
            val bg by animateColorAsState(if (selected) cs.surfaceContainerLowest else Color.Transparent, label = "h")
            Row(
                Modifier
                    .weight(1f)
                    .clip(CircleShape)
                    .background(bg)
                    .clickable { onPm(isPm) }
                    .padding(vertical = 9.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (isPm) "下午" else "上午",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (selected) cs.onSurface else cs.onSurfaceVariant,
                )
                Spacer(Modifier.width(6.dp))
                if (left == 0) {
                    Icon(Icons.Rounded.Check, "排好了", tint = extra.ok, modifier = Modifier.size(16.dp))
                } else {
                    Text("缺 $left", style = MaterialTheme.typography.labelMedium, color = cs.tertiary)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PoolCard(data: AppData, onPerson: (Item) -> Unit, onAuto: () -> Unit, modifier: Modifier = Modifier) {
    val left = data.unassigned
    val extra = LocalExtra.current
    val cs = MaterialTheme.colorScheme
    if (data.present.isEmpty()) return
    if (left.isEmpty()) {
        Row(
            modifier.fillMaxWidth().padding(horizontal = Gutter).padding(bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Check, null, tint = extra.ok, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                "在營 ${data.present.size} 人都排好了",
                style = MaterialTheme.typography.bodyMedium,
                color = extra.ok,
            )
        }
        return
    }
    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 12.dp)
            .clip(MaterialTheme.shapes.medium)
            .background(cs.tertiaryContainer.copy(alpha = if (extra.dark) 0.6f else 0.55f))
            .padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("待分配", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.width(8.dp))
            Text("${left.size}", style = MaterialTheme.typography.labelLarge, color = cs.tertiary, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onAuto) {
                Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("平均分配")
            }
        }
        FlowRow(
            Modifier.padding(end = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            left.forEach { p -> NameChip(p, cs.surfaceContainerLowest) { onPerson(p) } }
        }
    }
}

@Composable
private fun NoTasksNote(data: AppData, modifier: Modifier = Modifier) {
    Text(
        "不分項目，在營 ${data.present.size} 人都參加。需要分組再點「編輯項目」新增。",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(horizontal = Gutter),
    )
}

@Composable
private fun EmptyRoster(onSettings: () -> Unit, onSample: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Rounded.Groups, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(48.dp))
        Spacer(Modifier.height(16.dp))
        Text("先建立人員名單", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(8.dp))
        Text(
            "名單只要輸入一次，之後編組都用點選的。\n可以從 LINE 複製整串名字一次貼上。",
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(24.dp))
        Button(
            onClick = onSettings,
            modifier = Modifier.fillMaxWidth().height(52.dp),
            colors = ButtonDefaults.buttonColors(containerColor = LocalExtra.current.ink, contentColor = LocalExtra.current.onInk),
        ) { Text("輸入人員名單") }
        TextButton(onClick = onSample) { Text("先用範例名單試試看") }
    }
}

@Composable
private fun ActionBar(onPreview: () -> Unit, onCopy: () -> Unit, onShare: () -> Unit) {
    val extra = LocalExtra.current
    Surface(color = MaterialTheme.colorScheme.background) {
        Column {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedIconButton(
                    onClick = onPreview,
                    modifier = Modifier.size(52.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) { Icon(Icons.Rounded.Visibility, "預覽") }
                OutlinedIconButton(
                    onClick = onShare,
                    modifier = Modifier.size(52.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) { Icon(Icons.Rounded.Share, "分享") }
                Button(
                    onClick = onCopy,
                    modifier = Modifier.weight(1f).height(52.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = extra.ink, contentColor = extra.onInk),
                ) {
                    Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("複製文字", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun AutoDialog(data: AppData, onDismiss: () -> Unit, onConfirm: (List<String>) -> Unit) {
    val chosen = remember { mutableStateListOf<String>().apply { addAll(data.tasks.map { it.id }) } }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.AutoAwesome, null) },
        title = { Text("平均分配 ${data.unassigned.size} 人") },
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
        confirmButton = { Button(onClick = { onConfirm(chosen.toList()) }, enabled = chosen.isNotEmpty()) { Text("分配") } },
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

// ---------- 圖示元件 ----------

/** 區塊標題的圖示：淡色圓角方塊裡放圖示。 */
@Composable
fun IconBadge(icon: ImageVector, tint: Color, size: Dp = 32.dp) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(10.dp)).background(tint.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(size * 0.56f))
    }
}

/** 加人按鈕：小圓形「＋」，按下時縮一下。 */
@Composable
fun AddButton(description: String, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.88f else 1f, spring(dampingRatio = 0.5f), label = "add")
    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = cs.surfaceContainerHigh,
            contentColor = cs.onSurface,
            interactionSource = source,
            modifier = Modifier.size(32.dp).graphicsLayer { scaleX = scale; scaleY = scale },
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Add, description, modifier = Modifier.size(20.dp))
            }
        }
    }
}

/** 頂部的圓形外框圖示按鈕（跟底部預覽、分享按鈕同樣式）。 */
@Composable
fun RoundIconButton(icon: ImageVector, description: String, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = cs.surfaceContainerLowest,
        contentColor = cs.onSurface,
        border = BorderStroke(1.dp, cs.outlineVariant),
        modifier = Modifier.size(44.dp),
    ) {
        Box(contentAlignment = Alignment.Center) { Icon(icon, description, modifier = Modifier.size(22.dp)) }
    }
}
