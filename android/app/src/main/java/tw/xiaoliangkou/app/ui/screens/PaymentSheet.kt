package tw.xiaoliangkou.app.ui.screens

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import tw.xiaoliangkou.app.core.Catalog
import tw.xiaoliangkou.app.core.PaymentMethods
import tw.xiaoliangkou.app.core.PaymentParser
import tw.xiaoliangkou.app.core.paymentExamples
import tw.xiaoliangkou.app.service.AutoBookkeeping
import tw.xiaoliangkou.app.service.PaymentListener
import tw.xiaoliangkou.app.ui.AppViewModel
import tw.xiaoliangkou.app.ui.Fmt
import tw.xiaoliangkou.app.ui.components.*
import tw.xiaoliangkou.app.ui.theme.Cute
import java.time.Instant

/** 跳到本 App 的授權頁，沒有支援個別頁面的裝置則使用通知存取權清單。 */
internal fun openPaymentAccess(context: Context) {
    if (Build.VERSION.SDK_INT >= 30) {
        val component = ComponentName(context, PaymentListener::class.java)
        val direct = Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
            .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, component.flattenToString())
        if (runCatching { context.startActivity(direct) }.isSuccess) return
    }
    runCatching { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
        .onFailure { openAppSettings(context) }
}

@Composable
private fun paymentAccess(): Boolean {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var granted by remember { mutableStateOf(PaymentListener.granted(context)) }
    DisposableEffect(context, lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) granted = PaymentListener.granted(context)
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    return granted
}

@Composable
fun ParseTestSheet(vm: AppViewModel, edit: ((String) -> Unit)? = null, close: () -> Unit) {
    val prefs by vm.container.prefs.collectAsState()
    val log by vm.container.autoBookkeeping.entries.collectAsState()
    val connected by PaymentListener.connected.collectAsState()
    val granted = paymentAccess()
    val enabled = prefs?.autoBookkeeping == true
    val demo = vm.demo != null
    val ready = enabled && granted && connected && !demo
    val state = when {
        demo -> "示範模式"
        !enabled -> "已關閉"
        !granted -> "待授權"
        !connected -> "等待連線"
        else -> "偵測中"
    }
    val pending = log.count { it.pending }
    var page by rememberSaveable {
        mutableStateOf(when {
            pending > 0 -> "history"
            demo -> "examples"
            !ready -> "settings"
            log.isNotEmpty() -> "history"
            else -> "examples"
        })
    }
    val focus = LocalFocusManager.current
    val selected = rememberSaveable { mutableIntStateOf(0) }
    // 手動試算的原文不寫進 SavedState、檔案或網路。
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var method by remember { mutableStateOf<String?>(null) }
    ReceiptPanel(page, header = {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("自動記帳", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            Pill(state, if (ready) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                if (ready) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                if (ready) Icons.Rounded.CheckCircle else Icons.Rounded.Notifications)
        }
        Segmented(listOf("examples" to "範例", "paste" to "貼上", "history" to "紀錄", "settings" to "設定"), page, tabHeight = 48.dp) {
            focus.clearFocus()
            page = it
        }
    }) {
        if (pending > 0 && page != "history") {
            TextButton(onClick = { focus.clearFocus(); page = "history" }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.CloudOff, null, Modifier.size(20.dp))
                Text("  有 $pending 筆待補記，查看紀錄")
            }
        }
        when (page) {
            "examples" -> SampleReceipts(vm, selected.intValue) { selected.intValue = it }
            "paste" -> TryReceipt(vm, title, body, method, { title = it }, { body = it }, { method = it }, log, close)
            "history" -> PaymentHistory(vm, log, enabled, pending, edit) { page = it }
            "settings" -> PaymentSettings(vm, enabled, granted, connected, demo)
        }
    }
}

/** 切換範例或貼上內容時保持分頁的位置。橫放或鍵盤佔滿畫面時可將標頭一起捲走。 */
@Composable
private fun ReceiptPanel(page: String, header: @Composable () -> Unit, body: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth().heightIn(max = 840.dp).fillMaxHeight()) {
        val compact = maxHeight < 300.dp
        val scroll = rememberScrollState()
        LaunchedEffect(page) { scroll.scrollTo(0) }
        Column(Modifier.fillMaxSize().then(if (compact) Modifier.verticalScroll(scroll) else Modifier),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            header()
            Column(
                if (compact) Modifier else Modifier.weight(1f).verticalScroll(scroll),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) { body() }
        }
    }
}

@Composable
private fun Picker(label: String, value: String, options: List<String>, choose: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TidyText(label, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
        Box(Modifier.widthIn(max = 184.dp)) {
            TextButton(onClick = { open = true }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(value, Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Icon(Icons.Rounded.ExpandMore, "切換$label", Modifier.size(20.dp))
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                options.forEachIndexed { i, item ->
                    DropdownMenuItem(
                        text = { Text(item, color = if (value == item) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface) },
                        onClick = { open = false; choose(i) },
                    )
                }
            }
        }
    }
}

@Composable
private fun SampleReceipts(vm: AppViewModel, selected: Int, choose: (Int) -> Unit) {
    val sample = paymentExamples.getOrElse(selected) { paymentExamples.first() }
    val groups = remember { paymentExamples.map { it.group }.distinct() }
    val notice = remember(sample) { sample.notice() }
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth()) {
        groups.forEach { group ->
            val on = group == sample.group
            Column(Modifier.weight(1f).heightIn(min = 48.dp).semantics { this.selected = on }
                .clickable(role = Role.Tab) { choose(paymentExamples.indexOfFirst { it.group == group }) },
                horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.heightIn(min = 44.dp), contentAlignment = Alignment.Center) {
                    Text(group.take(2), style = MaterialTheme.typography.labelLarge,
                        color = if (on) colors.primary else colors.onSurfaceVariant)
                }
                Box(Modifier.fillMaxWidth(if (on) 0.65f else 1f).height(3.dp)
                    .background(if (on) colors.primary else Color.Transparent, RoundedCornerShape(3.dp)))
            }
        }
    }
    val options = paymentExamples.withIndex().filter { it.value.group == sample.group }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        options.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { (index, item) ->
                    val on = item == sample
                    Box(Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(18.dp))
                        .background(if (on) colors.primary else colors.surfaceVariant)
                        .semantics { this.selected = on }
                        .clickable(role = Role.RadioButton) { choose(index) }
                        .padding(horizontal = 6.dp, vertical = 6.dp), contentAlignment = Alignment.Center) {
                        Text(item.label, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            style = MaterialTheme.typography.labelLarge, color = if (on) colors.onPrimary else colors.onSurface)
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
    ReceiptResult(remember(notice) { parseReceipt(vm, notice) })
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Cute.colors.card).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Rounded.Notifications, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
            Text(sample.title, style = MaterialTheme.typography.titleSmall)
        }
        TidyText(sample.body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    ReceiptHint("這是模擬通知，只在手機上試算，不會加入帳本。")
}

private fun parseReceipt(vm: AppViewModel, n: PaymentParser.Notice): PaymentParser.Result =
    when (val r = PaymentParser.parseNotification(n)) {
        is PaymentParser.Result.Payment -> PaymentParser.Result.Payment(vm.container.merchants.apply(r.parsed))
        is PaymentParser.Result.Skipped -> r
    }

@Composable
private fun TryReceipt(
    vm: AppViewModel, title: String, body: String, method: String?,
    onTitle: (String) -> Unit, onBody: (String) -> Unit, onMethod: (String?) -> Unit,
    log: List<AutoBookkeeping.Entry>, close: () -> Unit,
) {
    val templates = remember { paymentExamples.distinctBy { it.method } }
    val source = templates.firstOrNull { it.method == method }
    Picker("通知來源", source?.label ?: "自動辨識", listOf("自動辨識") + templates.map { it.label }) { i ->
        onMethod(templates.getOrNull(i - 1)?.method)
    }
    CuteField(title, { onTitle(it.take(160)) }, "通知標題", placeholder = "例如 LINE錢包")
    CuteField(body, { onBody(it.take(4096)) }, "通知內文", singleLine = false,
        placeholder = "貼上已去除個資的付款通知", modifier = Modifier.heightIn(min = 112.dp, max = 218.dp))
    if (body.isBlank() && title.isBlank()) {
        ReceiptHint("試算不會儲存原文。請先移除卡號、驗證碼與個人資訊。只有店名和金額時，請先選擇錢包。")
        return
    }
    val result = remember(title, body, source) {
        val pkg = source?.pkg.orEmpty()
        // 不能帶入範例通知的標題，例如 Google 錢包的標題是範例店名。
        val hint = if (pkg == PaymentParser.LINE_APP) "LINE錢包" else source?.label.orEmpty()
        parseReceipt(vm, PaymentParser.Notice(pkg, title.ifBlank { hint }, listOf(body), PaymentMethods.label(pkg)))
    }
    ReceiptResult(result)
    val p = (result as? PaymentParser.Result.Payment)?.parsed
    if (p != null) {
        val existing = log.any { (it.recorded || it.pending || it.duplicate) && it.amount == p.amount &&
            it.merchant == p.merchant && System.currentTimeMillis() - it.at in 0..AutoBookkeeping.SAME_PURCHASE_MS }
        if (existing) ReceiptHint("最近已有同店同額的消費，請先到「紀錄」確認，避免重複記帳。")
        else {
            ReceiptHint("確認金額和商家後再加入。這筆會套用目前的開銷分享設定。")
            CuteButton("加入我的帳本", Modifier.fillMaxWidth(), enabled = !vm.busy, icon = Icons.Rounded.Add) {
                vm.act("已記下 " + p.merchant + " " + Fmt.money(p.amount), onDone = close) {
                    it.saveExpense(null, buildJsonObject {
                        put("merchant", p.merchant.take(60)); put("amount", p.amount)
                        put("category", p.category); put("source", "notification")
                    })
                }
            }
        }
    }
    TextButton(onClick = { onTitle(""); onBody(""); onMethod(null) }, modifier = Modifier.fillMaxWidth()) {
        Text("清空輸入")
    }
}

@Composable
private fun ReceiptResult(result: PaymentParser.Result) {
    val parsed = (result as? PaymentParser.Result.Payment)?.parsed
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().testTag("payment-preview").clip(RoundedCornerShape(22.dp))
        .background(if (parsed == null) colors.surfaceVariant else colors.secondaryContainer).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (parsed != null) {
            val category = Catalog.category(parsed.category)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                EmojiBubble(category.emoji, Cute.colors.card, 44.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    TidyText(parsed.merchant, style = MaterialTheme.typography.titleMedium, color = colors.onSecondaryContainer)
                    TidyText(listOfNotNull(category.label, Catalog.sources[parsed.source]).joinToString(" · "),
                        color = colors.onSecondaryContainer, style = MaterialTheme.typography.bodySmall)
                }
            }
            HorizontalDivider(color = colors.secondary.copy(alpha = 0.18f))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("支出", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = colors.secondary)
                Text(Fmt.money(parsed.amount), style = MaterialTheme.typography.headlineSmall, color = colors.onSecondaryContainer)
            }
            if (!parsed.knownMerchant) TidyText("通知未提供店名，可在帳本補上。", style = MaterialTheme.typography.bodySmall,
                color = colors.onSecondaryContainer)
        } else if (result is PaymentParser.Result.Skipped) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.DoNotDisturbOn, null, Modifier.size(21.dp), tint = colors.primary)
                Text("不會記帳", style = MaterialTheme.typography.titleMedium)
            }
            TidyText(result.reason, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun ReceiptHint(text: String) = TidyText(text, style = MaterialTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun PaymentSettings(vm: AppViewModel, enabled: Boolean, granted: Boolean, connected: Boolean, demo: Boolean) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    if (demo) Note("示範模式只供試算。連上自己的 Supabase 後，才能接收付款通知並自動記帳。", "💡")
    CuteCard {
        ToggleRow("自動記帳", enabled, "收到可辨識的付款通知就記入我的帳本") {
            scope.launch { vm.container.setAutoBookkeeping(it) }
        }
        HorizontalDivider()
        SettingCheck("通知存取權", granted, "已允許", "未允許")
        SettingCheck("通知監聽", granted && connected, "已連線", "未連線")
        if (!granted) {
            ReceiptHint("在系統設定允許「小倆口自動記帳」。這項權限可讀取其他 App 的通知。")
            CuteButton("開啟通知存取權", Modifier.fillMaxWidth(), icon = Icons.Rounded.NotificationsActive) { openPaymentAccess(context) }
        } else {
            if (enabled && !connected) SoftButton("重新連線", Modifier.fillMaxWidth(), icon = Icons.Rounded.Refresh) {
                vm.toast(if (PaymentListener.reconnect(context)) "已請系統重新連線" else "請到通知存取權重新開啟")
            }
            TextButton(onClick = { openPaymentAccess(context) }) { Text("管理通知存取權") }
        }
    }
    Text("沒有記到消費？", style = MaterialTheme.typography.titleSmall)
    ReceiptHint("先確認支付 App 或銀行已開啟每筆交易推播，金額和店名能顯示在通知中。只有「您有新訊息」或沒有交易推播時，無法自動記帳。")
    ReceiptHint("Android 上的 Apple Pay 只能從銀行卡訊辨識。刷退、轉帳、儲值、繳卡費、驗證碼，以及沒有明確台幣金額的外幣交易會略過。")
    ReceiptHint("通知在手機上辨識，僅將支出資料送到自己的帳本，依現有開銷設定分享。關閉後停止處理新通知。")
}

@Composable
private fun SettingCheck(label: String, ok: Boolean, yes: String, no: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, null,
            Modifier.size(20.dp), tint = if (ok) Cute.colors.good else MaterialTheme.colorScheme.outline)
        TidyText(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(if (ok) yes else no, style = MaterialTheme.typography.labelLarge,
            color = if (ok) Cute.colors.good else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun PaymentHistory(
    vm: AppViewModel, log: List<AutoBookkeeping.Entry>, enabled: Boolean, pending: Int,
    edit: ((String) -> Unit)?, go: (String) -> Unit,
) {
    val state by vm.state.collectAsState()
    val expenses = remember(state.myExpenses) { state.myExpenses.associateBy { it.id } }
    var retrying by remember { mutableStateOf(false) }
    var clearing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    if (log.isEmpty()) {
        CuteCard {
            EmptyState("還沒有付款紀錄", "🧾")
            ReceiptHint("確認通知存取權與銀行推播都已開啟。示範模式可先試試各家通知格式。")
            SoftButton("檢查設定", Modifier.fillMaxWidth(), icon = Icons.Rounded.Settings) { go("settings") }
        }
        return
    }
    if (pending > 0) CuteCard(color = MaterialTheme.colorScheme.tertiaryContainer) {
        Text("$pending 筆待補記", style = MaterialTheme.typography.titleMedium)
        ReceiptHint(if (enabled) "下次開啟 App 會重試 24 小時內的紀錄，也可以現在補記。" else "自動記帳已關閉，請先到設定開啟再補記。")
        CuteButton(if (retrying) "補記中…" else "立即補記", Modifier.fillMaxWidth(), enabled = enabled && !retrying) {
            retrying = true
            scope.launch {
                try {
                    val count = vm.container.autoBookkeeping.retryPending()
                    vm.toast(if (count > 0) "已處理 $count 筆" else "目前無法補記，請確認連線和登入狀態")
                } finally { retrying = false }
            }
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        TidyText("最近的通知", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        TextButton(onClick = { clearing = true }) { Text("清除紀錄") }
    }
    ReceiptHint("這支手機保留待補記項目和最近 " + AutoBookkeeping.MAX_ENTRIES + " 則辨識結果。原文、卡號和驗證碼不保留，登出會清除紀錄。")
    log.forEach { entry ->
        val time = Instant.ofEpochMilli(entry.at)
        val expense = entry.expenseId?.let(expenses::get)
        val label = Catalog.sources[entry.source] ?: entry.app
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Cute.colors.card).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Pill(entry.outcome, if (entry.recorded) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                    if (entry.recorded) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant)
                TidyText(listOfNotNull(entry.app, label).distinct().joinToString(" · "), Modifier.weight(1f),
                    style = MaterialTheme.typography.labelLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (edit != null && expense != null) {
                    IconButton(onClick = { edit(expense.id) }, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Rounded.Edit, "編輯開銷 " + expense.merchant, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    }
                }
            }
            if (entry.amount != null) {
                TidyText(listOfNotNull(entry.merchant, Fmt.money(entry.amount)).joinToString("  "), style = MaterialTheme.typography.titleSmall)
            }
            ReceiptHint(Fmt.dayLabel(Fmt.localDate(time)) + " " + Fmt.time(time) + " · " + entry.detail)
        }
    }
    if (clearing) AlertDialog(
        onDismissRequest = { clearing = false },
        title = { Text("清除通知紀錄？") },
        text = { Text(if (pending > 0) "會一併移除 $pending 筆待補記。已經加入帳本的開銷會保留。" else "只會清除手機上的辨識結果，帳本中的開銷會保留。") },
        dismissButton = { TextButton(onClick = { clearing = false }) { Text("取消") } },
        confirmButton = { TextButton(onClick = {
            clearing = false
            scope.launch { vm.container.autoBookkeeping.clear() }
        }) { Text("確認清除", color = MaterialTheme.colorScheme.error) } },
    )
}
