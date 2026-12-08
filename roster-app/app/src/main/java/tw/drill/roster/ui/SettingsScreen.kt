package tw.drill.roster.ui

import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import tw.drill.roster.AppData
import tw.drill.roster.Item
import tw.drill.roster.ListKind
import tw.drill.roster.parseNames

private fun hint(kind: ListKind) = when (kind) {
    ListKind.PEOPLE -> "全部人員就是「應到」。可以從 LINE 複製整串名字一次貼上。"
    ListKind.ABSENCE -> "休假、公差、病假等，事故的人不算在實到裡。"
    ListKind.DRILL -> "選「操課編組」時可以分派的項目。"
    ListKind.SHOOT -> "選「射擊編組」時可以分派的波次。"
    ListKind.MAINT -> "選「週保養編組」時可以分派的項目。"
    ListKind.GUARD -> "衛哨的時段，點一下可以改時間，上下箭頭調順序。"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    data: AppData,
    onUpdate: ((AppData) -> AppData) -> Unit,
    onBack: () -> Unit,
    initialTab: Int = 0,
) {
    var tab by remember { mutableIntStateOf(initialTab) }
    var adding by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<Item?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val kind = ListKind.entries[tab]
    val list = data.list(kind)

    fun say(message: String, undo: AppData? = null) = scope.launch {
        snackbar.currentSnackbarData?.dismiss()
        val r = snackbar.showSnackbar(message, if (undo != null) "復原" else null)
        if (r == SnackbarResult.ActionPerformed && undo != null) onUpdate { undo }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            Column {
                TopAppBar(
                    title = { Text("名單設定", fontWeight = FontWeight.Bold) },
                    navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回") } },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                )
                PrimaryScrollableTabRow(
                    selectedTabIndex = tab,
                    containerColor = MaterialTheme.colorScheme.background,
                    edgePadding = 8.dp,
                ) {
                    ListKind.entries.forEachIndexed { i, k ->
                        Tab(
                            selected = tab == i,
                            onClick = { tab = i },
                            text = {
                                Text(
                                    "${k.title} ${data.list(k).size}",
                                    fontWeight = if (tab == i) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 1,
                                )
                            },
                        )
                    }
                }
            }
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { adding = true },
                icon = { Icon(Icons.Default.Add, null) },
                text = { Text("新增${kind.title}") },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            )
        },
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        ) {
            item {
                Row(Modifier.padding(start = 4.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Info, null, tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(hint(kind), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (list.isEmpty()) {
                item {
                    Column(Modifier.fillMaxWidth().padding(vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("還沒有${kind.title}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.outline)
                        if (kind == ListKind.PEOPLE) {
                            TextButton(onClick = {
                                onUpdate { d -> d.addNames(ListKind.PEOPLE, AppData.sample().people.joinToString("\n") { it.name }).first }
                            }) { Text("載入 20 人範例名單") }
                        }
                    }
                }
            }
            itemsIndexed(list, key = { _, it -> it.id }) { i, item ->
                val shape = when {
                    list.size == 1 -> MaterialTheme.shapes.medium
                    i == 0 -> MaterialTheme.shapes.medium.copy(bottomStart = androidx.compose.foundation.shape.CornerSize(0), bottomEnd = androidx.compose.foundation.shape.CornerSize(0))
                    i == list.lastIndex -> MaterialTheme.shapes.medium.copy(topStart = androidx.compose.foundation.shape.CornerSize(0), topEnd = androidx.compose.foundation.shape.CornerSize(0))
                    else -> androidx.compose.ui.graphics.RectangleShape
                }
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
                            Text(item.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                            IconButton(onClick = { onUpdate { it.move(kind, item.id, -1) } }, enabled = i > 0) {
                                Icon(Icons.Default.KeyboardArrowUp, "上移")
                            }
                            IconButton(onClick = { onUpdate { it.move(kind, item.id, 1) } }, enabled = i < list.lastIndex) {
                                Icon(Icons.Default.KeyboardArrowDown, "下移")
                            }
                            IconButton(onClick = {
                                val before = data
                                onUpdate { it.remove(kind, item.id) }
                                say("已刪除「${item.name}」", undo = before)
                            }) { Icon(Icons.Default.DeleteOutline, "刪除", tint = MaterialTheme.colorScheme.error) }
                        }
                        if (i < list.lastIndex) HorizontalDivider(Modifier.padding(start = 44.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh)
                    }
                }
            }
        }
    }

    if (adding) {
        AddDialog(
            kind = kind,
            onDismiss = { adding = false },
            onConfirm = { raw ->
                adding = false
                var n = 0
                onUpdate { d -> d.addNames(kind, raw).also { n = it.second }.first }
                val dup = parseNames(raw).size - n
                say("已加入 $n ${kind.unit}" + if (dup > 0) "，$dup 個重複略過" else "")
            },
        )
    }

    renaming?.let { item ->
        var text by remember(item.id) { mutableStateOf(item.name) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text(if (kind == ListKind.GUARD) "修改時間" else "修改名稱") },
            text = { OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true, modifier = Modifier.fillMaxWidth()) },
            confirmButton = {
                Button(onClick = { onUpdate { it.rename(kind, item.id, text) }; renaming = null }, enabled = text.isNotBlank()) { Text("儲存") }
            },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("取消") } },
        )
    }
}

@Composable
private fun AddDialog(kind: ListKind, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    val count = parseNames(text).size
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("新增${kind.title}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    minLines = 5,
                    maxLines = 10,
                    placeholder = {
                        Text(
                            when (kind) {
                                ListKind.PEOPLE -> "王小明\n李大華\n陳志明"
                                ListKind.GUARD -> "0600-0800\n0800-1000"
                                ListKind.SHOOT -> "第五波\n第六波"
                                else -> "一行一個"
                            },
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    "一行一個，或用逗號、頓號分隔，可以一次加很多個。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(text) }, enabled = count > 0) { Text(if (count > 0) "加入 $count ${kind.unit}" else "加入") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}
