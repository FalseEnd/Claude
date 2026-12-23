package tw.drill.roster.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tw.drill.roster.AppData
import tw.drill.roster.Backup
import tw.drill.roster.BackupResult
import tw.drill.roster.backupFileName
import tw.drill.roster.exportBackup
import tw.drill.roster.mmdd
import tw.drill.roster.parseBackup
import tw.drill.roster.restoreAll
import tw.drill.roster.restoreSettings
import java.io.File
import java.time.LocalDate

private const val MIME = "application/json"
/** 匯入檔的大小上限：誤選影片之類的大檔時不要整個讀進來。 */
private const val MAX_BYTES = 5 * 1024 * 1024

/**
 * 匯出匯入。要一直留在畫面上（open 只控制面板開關），
 * 系統的存檔、選檔畫面回來時才接得到結果。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupHost(
    data: AppData,
    open: Boolean,
    onClose: () -> Unit,
    onUpdate: ((AppData) -> AppData) -> Unit,
    say: (String, AppData?) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var full by rememberSaveable { mutableStateOf(false) }
    var incoming by remember { mutableStateOf<Backup?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    fun today() = LocalDate.now().toEpochDay()

    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(MIME)) { uri ->
        if (uri != null) scope.launch {
            val text = exportBackup(data, full, today())
            if (writeText(context, uri, text)) say("已匯出", null) else error = "檔案寫不進去，請換個位置再試一次。"
        }
    }
    // 不限檔案類型：從 LINE、雲端存下來的檔案，類型常常不是 json
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val text = readText(context, uri)
            if (text == null) error = "檔案讀不到，或是太大。"
            else when (val r = withContext(Dispatchers.Default) { parseBackup(text, today()) }) {
                is BackupResult.Ok -> incoming = r.backup
                is BackupResult.Error -> error = r.message
            }
        }
    }

    if (open) {
        val ink = LocalExtra.current.ink
        val onInk = LocalExtra.current.onInk
        ModalBottomSheet(
            onDismissRequest = onClose,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.background,
        ) {
            Column(Modifier.navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                SheetTitle("匯出", "名單、事故、編組項目、勤務時段和分隔線存成一個檔案，可以備份或傳到另一支手機。檔案裡有人員姓名，請留意傳給誰。")
                Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerLowest) {
                    Row(
                        Modifier.fillMaxWidth().clickable { full = !full }.padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("連排好的內容一起", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "加上目前的事故、編組，以及各天的衛哨、餐勤",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(checked = full, onCheckedChange = { full = it })
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        modifier = Modifier.weight(1f),
                        onClick = {
                            onClose()
                            scope.launch {
                                val ok = shareBackup(context, exportBackup(data, full, today()), backupFileName(full, today()))
                                if (!ok) error = "無法分享檔案，請改用「存成檔案」。"
                            }
                        },
                    ) { IconLabel(Icons.Rounded.Share, "分享") }
                    Button(
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = ink, contentColor = onInk),
                        onClick = {
                            onClose()
                            runCatching { saver.launch(backupFileName(full, today())) }
                                .onFailure { error = "這支手機沒有可以存檔的程式，請改用「分享」。" }
                        },
                    ) { IconLabel(Icons.Rounded.SaveAlt, "存成檔案") }
                }
                Spacer(Modifier.padding(top = 24.dp))
                SheetTitle("匯入", "選擇匯出的檔案，會先讓你看內容再決定要不要匯入。從 LINE 收到的檔案，先在 LINE 裡存到手機。")
                OutlinedButton(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp),
                    onClick = {
                        onClose()
                        runCatching { picker.launch(arrayOf("*/*")) }
                            .onFailure { error = "這支手機沒有可以選檔案的程式。" }
                    },
                ) { IconLabel(Icons.Rounded.FileOpen, "選擇檔案") }
            }
        }
    }

    incoming?.let { b ->
        fun import(all: Boolean) {
            incoming = null
            val before = data
            onUpdate { if (all) it.restoreAll(b, today()) else it.restoreSettings(b) }
            say(if (all) "已匯入全部" else "已匯入設定", before)
        }
        AlertDialog(
            onDismissRequest = { incoming = null },
            title = { Text("匯入這個檔案？") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val day = runCatching { mmdd(LocalDate.ofEpochDay(b.exportedDay)) }.getOrDefault("？")
                    Text("$day 匯出（v${b.version}）", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        "人員 ${b.data.people.size}、事故 ${b.data.absenceTypes.size}、編組 ${b.data.rosters.size}、勤務 ${b.data.duties.size}",
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text("目前的名單和設定會換成檔案裡的。只匯入設定時，名字對得到的人，排好的內容會留著。")
                    if (b.full) Text("「全部匯入」會連排好的事故、編組、衛哨、餐勤一起換掉。")
                }
            },
            confirmButton = {
                Button(
                    onClick = { import(b.full) },
                    colors = ButtonDefaults.buttonColors(containerColor = LocalExtra.current.ink, contentColor = LocalExtra.current.onInk),
                ) { Text(if (b.full) "全部匯入" else "匯入設定") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { incoming = null }) { Text("取消") }
                    if (b.full) TextButton(onClick = { import(false) }) { Text("只匯入設定") }
                }
            },
        )
    }

    error?.let { msg ->
        AlertDialog(
            onDismissRequest = { error = null },
            title = { Text("沒有完成") },
            text = { Text(msg) },
            confirmButton = { TextButton(onClick = { error = null }) { Text("知道了") } },
        )
    }
}

@Composable
private fun SheetTitle(title: String, note: String) {
    Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp))
    Text(
        note,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 12.dp),
    )
}

@Composable
private fun IconLabel(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String) {
    Icon(icon, null, modifier = Modifier.size(18.dp))
    Spacer(Modifier.width(8.dp))
    Text(label)
}

private suspend fun writeText(context: Context, uri: Uri, text: String): Boolean = withContext(Dispatchers.IO) {
    // wt：選到既有的檔案時先清空，不然舊內容比較長會殘留在後面
    runCatching { context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) } }.isSuccess
}

private suspend fun readText(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
    runCatching {
        context.contentResolver.openInputStream(uri)!!.use { input ->
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                out.write(buf, 0, n)
                if (out.size() > MAX_BYTES) return@runCatching null
            }
            String(out.toByteArray(), Charsets.UTF_8)
        }
    }.getOrNull()
}

private suspend fun shareBackup(context: Context, text: String, name: String): Boolean = runCatching {
    val uri = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "export")
        // 分享用的暫存檔只留最新一份
        dir.deleteRecursively()
        dir.mkdirs()
        val file = File(dir, name).apply { writeText(text) }
        FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    }
    val send = Intent(Intent.ACTION_SEND).apply {
        type = MIME
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newRawUri(name, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, "分享設定檔"))
}.isSuccess
