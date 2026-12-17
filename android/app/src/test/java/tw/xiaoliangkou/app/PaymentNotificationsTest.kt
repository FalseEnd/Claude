package tw.xiaoliangkou.app

import android.app.Notification
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import tw.xiaoliangkou.app.core.PaymentParser
import tw.xiaoliangkou.app.core.paymentExamples
import tw.xiaoliangkou.app.service.AutoBookkeeping
import tw.xiaoliangkou.app.service.PaymentListener
import java.io.File
import java.io.IOException
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PaymentNotificationsTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private val file get() = File(context.filesDir, "payment_log.json")
    private val start = System.currentTimeMillis() - 120_000L
    private val bank = "com.esunbank"
    private val jko = "com.jkos.app"
    private var online = true
    private var enabled = true
    private var guard = true
    private var user = "demo-user-one"
    private val added = mutableListOf<PaymentParser.Parsed>()
    private val ids = mutableListOf<String>()
    private val times = mutableListOf<Instant>()
    private val renamed = mutableListOf<String>()
    private val saved = mutableSetOf<String>()
    private val ledger = object : AutoBookkeeping.Ledger {
        override suspend fun addAt(p: PaymentParser.Parsed, dedupeKey: String, at: Instant): String? {
            times += at
            return add(p, dedupeKey)
        }
        override suspend fun add(p: PaymentParser.Parsed, dedupeKey: String): String? {
            ids += dedupeKey
            if (!online) throw IOException("Sensitive HTTP exception: do not store")
            if (!saved.add(dedupeKey)) return null
            added += p
            return "expense-" + added.size
        }
        override fun canEnrich(id: String, originalCategory: String?) = guard
        override suspend fun rename(id: String, merchant: String, category: String) { renamed += merchant }
    }

    private fun fresh() = AutoBookkeeping(context, { ledger }, { enabled }, account = { user })
    private val book by lazy { fresh() }

    @Before fun reset() = runBlocking { book.clear() }
    private fun builder(title: String?) = NotificationCompat.Builder(context, "test")
        .setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle(title)
    private fun plain(text: String, title: String = "付款成功") = builder(title).setContentText(text).build()
    private fun payment(store: String, amount: Int = 100) = plain("付款 NT$" + amount + "，商店：$store")
    private fun inbox(vararg lines: String): Notification = builder("交易通知")
        .setStyle(NotificationCompat.InboxStyle().also { style -> lines.forEach { style.addLine(it) } }).build()

    @Test fun handlesAllWalletSamplesAsAndroidBigTextAndIgnoresNonSpending() = runBlocking {
        val expected = paymentExamples.takeWhile { it.group != "略過範例" }
        paymentExamples.forEachIndexed { i, sample ->
            val note = builder(sample.title).setContentText("…").setStyle(NotificationCompat.BigTextStyle().bigText(sample.body)).build()
            assertTrue(PaymentListener.eligible(sample.pkg, note))
            book.handle(sample.pkg, note, start + i * 700_000, "event-$i")
        }
        assertEquals(expected.map { it.method }, added.map { it.source })
        assertEquals(added.size, ids.distinct().size)
        assertEquals(0, book.entries.value.count { it.pending })
    }

    @Test fun joinedReceiptAndTwoIndependentInboxTransactions() = runBlocking {
        book.handle("com.pxpayplus.app", inbox("付款完成", "實付 128 元", "商店名稱", "全聯 民生店", "餘額 NT$1,288"), start)
        assertEquals("全聯 民生店", added.single().merchant)
        book.handle(bank, inbox("已於星巴克刷卡 NT$95", "已於台北捷運刷卡 NT$30"), start + 1_000)
        assertEquals(listOf(128.0, 95.0, 30.0), added.map { it.amount })
        assertEquals(listOf("daily", "drink", "transport"), added.map { it.category })
    }

    @Test fun groupedMessagesKeepTheirOwnTimesAndIgnoreHistoryAndChats() = runBlocking {
        fun person(name: String) = Person.Builder().setName(name).build()
        val style = NotificationCompat.MessagingStyle(person("我"))
        val sender = person("LINE錢包")
        style.addMessage("付款完成 NT$990 商店：前天的店", start - 100_000_000, sender)
        style.addMessage("付款完成 NT$180 商店：朋友的店", start - 1000, person("朋友"))
        val text = "付款完成 NT$55 商店：路易莎"
        style.addMessage(text, start, sender)
        style.addMessage(text, start + 30_000, sender)
        val n = builder("LINE").setStyle(style).build()
        book.handle(PaymentParser.LINE_APP, n, start + 32_000, "room")
        fresh().handle(PaymentParser.LINE_APP, n, start + 38_000, "room")
        assertEquals(listOf("路易莎", "路易莎"), added.map { it.merchant })
        assertEquals(listOf(Instant.ofEpochMilli(start), Instant.ofEpochMilli(start + 30_000)), times)
        assertEquals(2, book.entries.value.size)
    }

    @Test fun twoShopsWithSamePriceAndDifferentOrderIdsDoNotCollapse() = runBlocking {
        book.handle(jko, payment("星巴克"), start)
        book.handle(bank, payment("路易莎"), start + 10_000)
        book.handle(bank, payment("STARBUCKS"), start + 11_000)
        book.handle(jko, plain("交易金額：NT$100，商店名稱：全家，交易序號：JK012345"), start + 14_000, "one")
        book.handle(jko, plain("交易金額：NT$100，商店名稱：全家，交易序號：JK012346"), start + 18_000, "one")
        book.handle(jko, plain("交易金額：NT$100，商店名稱：全家，交易序號：JK012346，感謝使用"), start + 24_000)
        assertEquals(listOf("星巴克", "路易莎", "全家", "全家"), added.map { it.merchant })
        assertEquals(4, ids.toSet().size)
        assertTrue(ids.all { it.length == 32 })
    }

    @Test fun independentWalletsAndBankCardsCanPayTheSameShopTheSameAmount() = runBlocking {
        book.handle("com.jkos.app", payment("全家", 40), start)
        book.handle("tw.com.pluspay.oneapp", payment("全家", 40), start + 2_000)
        book.handle(bank, plain("信用卡末四碼 1111 消費 NT$68，商家：路易莎"), start + 3_000)
        book.handle("com.chinatrust.mobilebank", plain("信用卡末四碼 2222 消費 NT$68，商家：路易莎"), start + 5_000)
        assertEquals(listOf("jkopay", "pluspay", "card", "card"), added.map { it.source })
        book.handle("com.google.android.apps.walletnfcrel", plain("NT$68 · Visa •••• 3333", "路易莎"), start + 6_000)
        assertEquals(4, added.size)
        book.handle(PaymentParser.LINE_APP, plain("付款完成 NT$75 商家：好丘", "LINE錢包"), start + 7_000)
        book.handle("com.linepaytw.upay", plain("付款完成 NT$75 商家：好丘", "LINE Pay Money"), start + 8_000)
        assertEquals(5, added.size)
    }

    @Test fun identicalNotificationTomorrowAndDistinctIdsAreNewExpenses() = runBlocking {
        val n = payment("台北捷運", 30)
        book.handle(jko, n, start, "a")
        book.handle(jko, n, start + 800, "a")
        book.handle(jko, n, start + 45_000, "b")
        fresh().handle(jko, n, start + 86_400_000L, "a")
        assertEquals(3, added.size)
        assertEquals(3, ids.distinct().size)
    }

    @Test fun twoNotificationsRacingAtTheTenMinuteBoundaryUseOneEntry() = runBlocking {
        val edge = (start / 600_000) * 600_000
        (1..6).map { i -> async {
            val pkg = if (i % 2 == 0) bank else jko
            book.handle(pkg, payment(if (pkg == bank) "統一超商" else "7-ELEVEN", 80), edge - 3 + i)
        } }.awaitAll()
        assertEquals(1, added.size)
        assertEquals(1, book.entries.value.count { it.recorded })
    }

    @Test fun neverOverwriteAManuallyEditedMerchant() = runBlocking {
        book.handle(bank, plain("您的信用卡消費 NT$100"), start)
        guard = false
        book.handle(jko, payment("統一超商"), start + 1500)
        assertEquals(0, renamed.size)
        assertEquals(1, added.size)
    }

    @Test fun retrySurvivesRecreationAndUsesOriginalKeyAndTimeForOnlyTheRightAccount() = runBlocking {
        online = false
        val n = payment("星巴克")
        book.handle(jko, n, start)
        assertTrue(book.entries.value.single().pending)
        assertFalse(file.readText().contains("Sensitive HTTP"))
        val retry = fresh()
        online = true
        user = "another-user"
        assertEquals(0, retry.retryPending())
        user = "demo-user-one"
        enabled = false
        assertEquals(0, retry.retryPending())
        enabled = true
        assertEquals(1, retry.retryPending(automatic = true))
        assertEquals(0, retry.retryPending())
        assertEquals(1, ids.distinct().size)
        assertEquals(2, ids.size)
        assertEquals(1, added.size)
        assertEquals(listOf(Instant.ofEpochMilli(start), Instant.ofEpochMilli(start)), times)
        assertTrue(fresh().entries.value.single().recorded)
    }

    @Test fun unsubmittedReceiptsSurviveLogRotation() = runBlocking {
        online = false
        val size = AutoBookkeeping.MAX_ENTRIES + 2
        repeat(size) { i -> book.handle(jko, payment("星巴克", i + 10), start + i * 1000L) }
        val again = fresh()
        assertEquals(size, again.entries.value.count { it.pending })
        online = true
        assertEquals(size, again.retryPending())
        assertEquals(size, added.size)
        assertEquals(AutoBookkeeping.MAX_ENTRIES, fresh().entries.value.size)
        assertFalse(again.entries.value.any { it.pending })
    }

    @Test fun serverAlreadyCommittedOnTimeoutAndPendingEnrichment() = runBlocking {
        online = false
        book.handle(bank, plain("信用卡消費 NT$100"), start)
        saved += ids.single()
        book.handle(jko, payment("好丘"), start + 12_000)
        assertEquals("好丘", book.entries.value.single().merchant)
        online = true
        assertEquals(1, book.retryPending())
        assertTrue(added.isEmpty())
        assertTrue(book.entries.value.single().duplicate)
        assertEquals(1, ids.distinct().size)
    }

    @Test fun neverWriteOriginalOrSecretsToTheLog() = runBlocking {
        book.handle(bank, plain("交易驗證碼 345678，交易金額 NT$500"), start)
        book.handle("com.whatsapp", plain("付款成功 200 元，商店：私人訊息"), start + 1)
        assertTrue(book.entries.value.isEmpty())
        book.handle(bank, plain("您的信用卡末四碼9876於美廉社消費NT$100，交易序號 ABC987654321，這裡是私人原文"), start + 1000)
        assertEquals("美廉社", added.single().merchant)
        val stored = file.readText()
        listOf("我", "私人訊息", "9876於", "ABC987654321", "這裡是私人原文", "驗證碼", "信用卡末四碼", "demo-user-one").forEach {
            assertFalse(it, stored.contains(it))
        }
        book.clear()
        assertTrue(fresh().entries.value.isEmpty())
    }

    @Test fun clearsPrivateTextFromLegacyFileWithoutReplayingIt() {
        file.writeText("""[{"at":5000,"app":"LINE","title":"小明","text":"交易驗證碼 987654","outcome":"沒記","detail":"敏感內容","hash":"a"}]""")
        assertEquals("舊版紀錄", fresh().entries.value.single().detail)
        assertFalse(file.readText().contains("987654"))
        assertFalse(file.readText().contains("小明"))
        assertFalse(file.readText().contains("敏感內容"))
        assertTrue(added.isEmpty())
    }

    @Test fun listenerSkipsOtherBuildsAndGroupsAndUnrelatedApps() {
        val n = payment("星巴克")
        assertFalse(PaymentListener.eligible("tw.xiaoliangkou.app.studio", n))
        assertFalse(PaymentListener.eligible("tw.xiaoliangkou.app", n))
        assertFalse(PaymentListener.eligible("org.telegram.messenger", n))
        assertTrue(PaymentListener.eligible("com.pxpayplus.app", n))
        n.category = Notification.CATEGORY_MESSAGE
        assertFalse(PaymentListener.eligible("unknown.private.chat", n))
        assertTrue(PaymentListener.eligible(PaymentParser.LINE_APP, n))
        n.flags = n.flags or Notification.FLAG_GROUP_SUMMARY
        assertFalse(PaymentListener.eligible(PaymentParser.LINE_APP, n))
    }
}
