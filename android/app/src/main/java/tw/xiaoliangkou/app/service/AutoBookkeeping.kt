package tw.xiaoliangkou.app.service

import android.app.Notification
import android.content.Context
import android.util.AtomicFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import tw.xiaoliangkou.app.core.Catalog
import tw.xiaoliangkou.app.core.PaymentMethods
import tw.xiaoliangkou.app.core.PaymentParser
import tw.xiaoliangkou.app.core.PaymentRules
import tw.xiaoliangkou.app.data.MerchantMemory
import tw.xiaoliangkou.app.ui.Fmt
import java.io.File
import java.time.Instant

/** 通知只在手機上解析，保留最近的判斷結果。送到帳本的資料不含通知原文、卡號或驗證碼。 */
class AutoBookkeeping(
    private val context: Context,
    private val ledger: () -> Ledger?,
    private val enabled: () -> Boolean,
    private val memory: MerchantMemory? = null,
    private val account: () -> String? = { null },
) {
    interface Ledger {
        /** 回傳新記帳的 id；相同的去重鍵已經記過就是 null。 */
        suspend fun add(p: PaymentParser.Parsed, dedupeKey: String): String?
        suspend fun addAt(p: PaymentParser.Parsed, dedupeKey: String, at: Instant): String? = add(p, dedupeKey)
        suspend fun rename(id: String, merchant: String, category: String)
        fun canEnrich(id: String, originalCategory: String?) = true
    }

    @Serializable
    data class Entry(
        val at: Long,
        val app: String,
        val title: String,
        val outcome: String,
        val detail: String,
        val amount: Double? = null,
        val merchant: String? = null,
        val knownMerchant: Boolean = false,
        val expenseId: String? = null,
        val hash: String,
        val source: String? = null,
        val category: String? = null,
        val owner: String? = null,
        val origin: String? = null,
        val notificationKey: String? = null,
        val messageTime: Long? = null,
        val reference: String? = null,
        val card: String? = null,
        val minute: Int? = null,
        val dedupeKey: String? = null,
        val pending: Boolean = false,
        val duplicate: Boolean = false,
    ) {
        val recorded get() = expenseId != null
        fun parsed(): PaymentParser.Parsed? {
            if (amount == null || merchant == null || source == null || category == null) return null
            return PaymentParser.Parsed(amount, merchant, source, category, knownMerchant)
        }
    }

    private val file = AtomicFile(File(context.filesDir, "payment_log.json"))
    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = ListSerializer(Entry.serializer())
    private val lock = Mutex()
    private val _entries = MutableStateFlow(restore())
    val entries: StateFlow<List<Entry>> = _entries

    private fun restore(): List<Entry> {
        val bytes = runCatching { file.readFully() }.getOrNull() ?: return emptyList()
        val old = runCatching { json.decodeFromString(serializer, bytes.decodeToString()) }.getOrDefault(emptyList())
        if (old.all { it.origin != null } && old.isNotEmpty()) return old
        // 早期版本存了原文。升級後只保留時間、成敗與已入帳的金額，並覆寫舊檔。
        val safe = old.take(MAX_ENTRIES).map {
            if (it.origin != null) it
            else Entry(it.at, "付款通知", "", it.outcome, "舊版紀錄", it.amount.takeIf { _ -> it.recorded },
                expenseId = it.expenseId, hash = it.hash, origin = "legacy")
        }
        write(safe)
        return safe
    }

    private fun write(list: List<Entry>) {
        runCatching {
            val bytes = json.encodeToString(serializer, list).encodeToByteArray()
            val stream = file.startWrite()
            try {
                stream.write(bytes)
                file.finishWrite(stream)
            } catch (e: Exception) {
                file.failWrite(stream)
                throw e
            }
        }
    }

    private suspend fun save(list: List<Entry>) {
        // 待補記的消費與顯示用的紀錄分開計數，避免斷網時被之後的通知擠掉。
        var completed = 0
        val keep = list.filter { it.pending || ++completed <= MAX_ENTRIES }
        _entries.value = keep
        withContext(Dispatchers.IO) { write(keep) }
    }

    suspend fun clear() = lock.withLock { save(emptyList()) }

    private suspend fun log(e: Entry) = save(listOf(e) + _entries.value)

    private suspend fun replace(previous: Entry, updated: Entry) =
        save(_entries.value.map { if (it === previous) updated else it })

    private fun owner() = account()?.let(PaymentMatch::digest)
    private fun appName(pkg: String) = PaymentMethods.label(pkg) ?: runCatching {
        context.packageManager.run { getApplicationLabel(getApplicationInfo(pkg, 0)).toString().take(60) }
    }.getOrNull()

    suspend fun handle(pkg: String, notification: Notification, postedAt: Long, key: String? = null) {
        if (PaymentMethods.isPrivateApp(pkg)) return
        val user = owner()
        val label = appName(pkg)
        val origin = PaymentMatch.digest(pkg)
        val notificationKey = key?.let(PaymentMatch::digest)
        for (part in PaymentNotification.read(notification)) {
            // MessagingStyle 會把前幾天的訊息再送一次。只採用可信的訊息時間，不回補歷史對話。
            val time = part.messageTime?.takeIf { it >= MIN_MESSAGE_TIME && it <= postedAt + 60_000 }
            if (time != null && postedAt - time > DAY_MS) continue
            val n = PaymentParser.Notice(pkg, part.title, listOf(part.text), label)
            if (!PaymentMethods.isPaymentSender(n)) continue
            val raw = PaymentMethods.normalize(part.title.orEmpty() + "\n" + part.text)
            if (PaymentRules.sensitive(raw)) continue
            val result = PaymentParser.parseNotification(n)
            if (result is PaymentParser.Result.Skipped && !PaymentParser.looksPaymentRelated(n)) continue
            val p = (result as? PaymentParser.Result.Payment)?.parsed?.let { memory?.apply(it) ?: it }
            val app = PaymentMethods.label(pkg) ?: PaymentMethods.names[p?.source] ?: "付款通知"
            val safeTitle = if (pkg == PaymentParser.LINE_APP && part.title == "LINE錢包") "LINE錢包" else ""
            val base = Entry(
                at = time ?: postedAt, app = app, title = safeTitle, outcome = "沒記", detail = "",
                hash = PaymentMatch.digest("$pkg|$raw"), owner = user, origin = origin,
                notificationKey = notificationKey, messageTime = time,
                reference = PaymentMatch.reference(raw), card = PaymentMatch.card(raw), minute = PaymentMatch.time(raw),
            )
            lock.withLock {
                if (user != owner() || _entries.value.any { PaymentMatch.sameNotice(it, base) }) return@withLock
                when {
                    !enabled() -> log(base.copy(detail = "自動記帳已關閉"))
                    result is PaymentParser.Result.Skipped -> log(base.copy(detail = result.reason))
                    p != null -> record(base.copy(amount = p.amount, merchant = p.merchant, knownMerchant = p.knownMerchant,
                        source = p.source, category = p.category), p)
                }
            }
        }
    }

    private suspend fun record(e: Entry, p: PaymentParser.Parsed) {
        val r = ledger() ?: return log(e.copy(detail = "還沒登入 Supabase，示範模式不會自動記帳"))
        val same = _entries.value.asSequence().filter { it.recorded || it.pending || it.duplicate }
            .distinctBy { it.expenseId ?: it.dedupeKey ?: it.hash }
            .firstOrNull { PaymentMatch.samePurchase(it, e) }
        if (same != null) {
            val time = Fmt.time(Instant.ofEpochMilli(same.at))
            if (!same.knownMerchant && p.knownMerchant) {
                if (same.pending) {
                    replace(same, same.copy(merchant = p.merchant, category = p.category, source = p.source, knownMerchant = true))
                    return
                }
                val id = same.expenseId
                if (id != null && r.canEnrich(id, same.category)) {
                    try {
                        r.rename(id, p.merchant.take(60), p.category)
                        return log(e.copy(outcome = "補上店名", detail = "$time 那筆已補上店名", expenseId = id))
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        return log(e.copy(detail = "和 $time 記下的是同一筆消費，暫時無法補上店名"))
                    }
                }
            }
            return log(e.copy(detail = "和 $time 收到的是同一筆消費"))
        }
        // 有序號就依付款來源和序號去重。沒有序號的同額交易用內容和實際通知時間區分。
        val identity = if (e.reference != null) "ref|${e.origin}|${e.reference}|${e.amount}"
            else "notice|${e.hash}|${e.at}|${e.notificationKey}"
        val pending = e.copy(dedupeKey = PaymentMatch.digest(identity), pending = true,
            outcome = "待補記", detail = "等待寫入帳本")
        log(pending)
        submit(r, pending)
    }

    private suspend fun submit(r: Ledger, entry: Entry): Boolean {
        val p = entry.parsed() ?: return false
        val key = entry.dedupeKey ?: return false
        if (!enabled() || entry.owner != owner()) return false
        val id = try {
            r.addAt(p, key, Instant.ofEpochMilli(entry.at))
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            replace(entry, entry.copy(detail = "暫時無法寫入帳本，連線後可再試"))
            return false
        }
        val updated = if (id == null) entry.copy(pending = false, duplicate = true, outcome = "沒記", detail = "這筆已經記過")
        else entry.copy(pending = false, expenseId = id, outcome = "記下", detail = Catalog.category(p.category).label)
        replace(entry, updated)
        return true
    }

    /** 只替同一個帳號補記。自動補記限 24 小時內，較舊的由本人手動重試。 */
    suspend fun retryPending(automatic: Boolean = false): Int = lock.withLock {
        if (!enabled()) return@withLock 0
        val user = owner()
        val r = ledger() ?: return@withLock 0
        var count = 0
        for (entry in _entries.value.asReversed()) {
            if (!entry.pending || entry.owner != user) continue
            if (automatic && System.currentTimeMillis() - entry.at !in 0..DAY_MS) continue
            if (submit(r, entry)) count++ else break
        }
        count
    }

    companion object {
        const val MAX_ENTRIES = 30
        const val SAME_PURCHASE_MS = 10 * 60_000L
        private const val MIN_MESSAGE_TIME = 1_420_070_400_000L
        private const val DAY_MS = 86_400_000L

        fun textsOf(n: Notification): Pair<String?, List<String>> {
            val parts = PaymentNotification.read(n)
            return parts.firstOrNull()?.title to parts.map { it.text }
        }
    }
}
