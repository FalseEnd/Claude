package tw.xiaoliangkou.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import tw.xiaoliangkou.app.data.CoupleRepository
import tw.xiaoliangkou.app.data.DemoRepository
import tw.xiaoliangkou.app.ui.AppViewModel
import tw.xiaoliangkou.app.ui.Fmt
import tw.xiaoliangkou.app.ui.SheetSpec
import tw.xiaoliangkou.app.ui.screens.ExpenseEditSheet
import tw.xiaoliangkou.app.ui.screens.MoneyScreen
import tw.xiaoliangkou.app.ui.screens.ParseTestSheet
import tw.xiaoliangkou.app.ui.theme.XlkTheme

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "zh-rTW-w360dp-h760dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PaymentScreensTest {
    @get:Rule val compose = createComposeRule()
    private val scope = CoroutineScope(SupervisorJob())
    private val demo = DemoRepository(scope).also { it.running = false }
    private val vm by lazy { AppViewModel(RuntimeEnvironment.getApplication()) }
    private var closed = false

    @Before fun setup() {
        compose.waitUntil(5000) { vm.prefs.value != null }
        @Suppress("UNCHECKED_CAST")
        val repo = vm.container.javaClass.getDeclaredField("_repo").apply { isAccessible = true }
            .get(vm.container) as MutableStateFlow<CoupleRepository?>
        (repo.value as? DemoRepository)?.running = false
        repo.value = demo
        runBlocking { vm.container.autoBookkeeping.clear() }
    }
    @After fun close() { scope.cancel() }

    private fun sheet(dark: Boolean = false, size: Float = 1f, outerScroll: Boolean = false, content: @Composable () -> Unit = {
        ParseTestSheet(vm) { closed = true }
    }) {
        compose.setContent {
            XlkTheme(dark = dark) {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = size)) {
                    val scroll = if (outerScroll) Modifier.verticalScroll(rememberScrollState()) else Modifier
                    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
                        .then(scroll).padding(18.dp)) { content() }
                }
            }
        }
        compose.mainClock.advanceTimeBy(850)
    }

    private fun capture(name: String) {
        compose.mainClock.advanceTimeBy(700)
        compose.onRoot().captureRoboImage("build/screens/payment_$name.png")
    }

    private fun tap(text: String) {
        compose.onNodeWithText(text).performClick()
        compose.mainClock.advanceTimeBy(400)
    }

    @Test fun selectStoreWalletAndRefundWithoutRecordingExamples() {
        val count = demo.state.value.myExpenses.size
        sheet()
        compose.onNodeWithText("OK超商").assertIsDisplayed()
        capture("line")
        tap("超商")
        compose.onNodeWithText("全聯 民生店").assertIsDisplayed()
        compose.onNodeWithText("NT$225").assertIsDisplayed()
        capture("px")
        tap("全盈+PAY")
        compose.onNodeWithText("全家便利商店 復興店").assertIsDisplayed()
        tap("略過")
        tap("退款")
        compose.onNodeWithText("不會記帳").assertIsDisplayed()
        compose.onNodeWithText("加入我的帳本").assertDoesNotExist()
        capture("refund")
        assertEquals(count, demo.state.value.myExpenses.size)
        assertTrue(vm.container.autoBookkeeping.entries.value.isEmpty())
    }

    @Test fun pastedTextStaysLocalAndRequiresExplicitSave() {
        val count = demo.state.value.myExpenses.size
        sheet()
        tap("貼上")
        val fields = compose.onAllNodes(hasSetTextAction())
        fields[0].performTextInput("玉山銀行")
        fields[1].performTextInput("您的交易驗證碼 123456，交易金額 NT$110")
        compose.onNodeWithText("不會記帳").assertExists()
        compose.onNodeWithText("加入我的帳本").assertDoesNotExist()
        tap("清空輸入")
        fields[0].performTextInput("玉山銀行")
        fields[1].performTextInput("信用卡付款完成 NT$98.50，商家：星巴克")
        compose.onNodeWithText("NT$98.50").assertIsDisplayed()
        capture("manual")
        assertEquals(count, demo.state.value.myExpenses.size)
        compose.onNodeWithText("加入我的帳本").performScrollTo().performClick()
        compose.waitUntil(5000) { closed }
        val expense = demo.state.value.myExpenses.first()
        assertEquals("星巴克", expense.merchant)
        assertEquals("drink", expense.category)
        assertEquals("notification", expense.source)
        assertEquals(98.5, expense.amount)
        assertEquals(count + 1, demo.state.value.myExpenses.size)
        assertTrue(vm.container.autoBookkeeping.entries.value.isEmpty())
    }

    @Test fun choosingAnAppMustNotSupplyTheExampleMerchant() {
        sheet()
        tap("貼上")
        tap("自動辨識")
        tap("Google 錢包")
        compose.onAllNodes(hasSetTextAction())[1].performTextInput("NT$150 · Visa •••• 4321")
        compose.onNodeWithText("Google 錢包消費").assertExists()
        compose.onNodeWithText("Starbucks").assertDoesNotExist()
        compose.onAllNodes(hasSetTextAction())[0].performTextInput("路易莎")
        compose.onNode(hasText("路易莎") and hasAnyAncestor(hasTestTag("payment-preview"))).assertExists()
    }

    @Test fun notificationStatusAndEmptyHistoryAreReachable() {
        sheet()
        tap("紀錄")
        compose.onNodeWithText("還沒有付款紀錄").assertIsDisplayed()
        tap("檢查設定")
        compose.onNodeWithText("通知存取權").assertIsDisplayed()
        compose.onNodeWithText("通知監聽").assertIsDisplayed()
        compose.onNodeWithText("開啟通知存取權").assertExists()
        capture("settings")
    }

    @Test @Config(qualifiers = "zh-rTW-w320dp-h680dp-xhdpi")
    fun darkNarrowAndLargeFont() {
        sheet(dark = true, size = 1.65f)
        val tab = compose.onNodeWithText("設定")
        tab.assertHeightIsAtLeast(48.dp)
        val y = tab.getUnclippedBoundsInRoot().top
        tap("街口支付")
        compose.onNodeWithText("全家便利商店 松仁店").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("NT$65").performScrollTo().assertIsDisplayed()
        capture("narrow")
        assertEquals(y, tab.assertIsDisplayed().getUnclippedBoundsInRoot().top)
        tap("設定")
        compose.onNodeWithText("開啟通知存取權").performScrollTo().assertIsDisplayed()
        assertEquals(y, tab.assertIsDisplayed().getUnclippedBoundsInRoot().top)
        tap("範例")
        compose.onNodeWithText("常用").assertIsDisplayed()
        compose.onNode(hasText("街口支付") and hasClickAction()).assertIsDisplayed().assertIsSelected()
    }

    @Test @Config(qualifiers = "zh-rTW-w640dp-h270dp-land-xhdpi")
    fun shortLandscapeCanScrollPastTheHeader() {
        sheet(size = 1.35f)
        tap("設定")
        compose.onNodeWithText("開啟通知存取權").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("範例").performScrollTo().assertIsDisplayed().performClick()
        compose.onNodeWithText("NT$24").performScrollTo().assertIsDisplayed()
    }

    @Test fun expenseEditRetainsCents() {
        runBlocking {
            demo.saveExpense(null, buildJsonObject {
                put("amount", 49.99); put("source", "notification"); put("merchant", "咖啡店")
            })
        }
        val st = demo.state.value
        val row = st.myExpenses.first()
        assertEquals("NT$49.99", Fmt.money(row.amount))
        sheet(outerScroll = true) { ExpenseEditSheet(st, vm, row.id) { closed = true } }
        compose.onNodeWithText("49.99").assertIsDisplayed()
        compose.onNodeWithText("儲存").performScrollTo().performClick()
        compose.waitUntil(5000) { closed }
        assertEquals(row.amount, demo.state.value.myExpenses.single { it.id == row.id }.amount)
    }

    @Test fun clearingHistoryKeepsLedgerPurchases() {
        val previous = demo.state.value.myExpenses
        val n = androidx.core.app.NotificationCompat.Builder(RuntimeEnvironment.getApplication(), "fixture")
            .setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("街口支付").setContentText("付款失敗 NT$145").build()
        val log = vm.container.autoBookkeeping
        runBlocking { log.handle("com.jkos.app", n, System.currentTimeMillis()) }
        assertEquals(1, log.entries.value.size)
        sheet()
        tap("紀錄")
        tap("清除紀錄")
        tap("取消")
        assertEquals(1, log.entries.value.size)
        tap("清除紀錄")
        tap("確認清除")
        compose.waitUntil(5000) { log.entries.value.isEmpty() }
        assertEquals(previous, demo.state.value.myExpenses)
    }

    @Test fun recordedNotificationLinksOnlyToAnExpenseInMyLedger() {
        val row = demo.state.value.myExpenses.first()
        val log = vm.container.autoBookkeeping.entries as MutableStateFlow<List<tw.xiaoliangkou.app.service.AutoBookkeeping.Entry>>
        val receipt = tw.xiaoliangkou.app.service.AutoBookkeeping.Entry(
            System.currentTimeMillis(), "街口支付", "", "記下", "餐飲", row.amount, row.merchant,
            knownMerchant = true, expenseId = row.id, hash = "test", source = "jkopay",
        )
        log.value = listOf(receipt, receipt.copy(expenseId = "unknown", hash = "absent"))
        var opened: String? = null
        sheet { ParseTestSheet(vm, edit = { opened = it }) { closed = true } }
        tap("紀錄")
        val edit = compose.onNodeWithContentDescription("編輯開銷 " + row.merchant)
        edit.assertExists().assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp).performClick()
        assertEquals(row.id, opened)
        assertFalse(closed)
    }

    @Test fun bookkeepingOpensFromMyOwnLedgerOnly() {
        var opened: SheetSpec? = null
        val initial = demo.state.value
        compose.setContent { XlkTheme(dark = false) { MoneyScreen(initial, vm) { opened = it } } }
        compose.onNodeWithText("自動記帳").assertDoesNotExist()
        tap("我的帳本")
        compose.onNodeWithText("自動記帳").performScrollTo().performClick()
        assertEquals(SheetSpec.ParseTest, opened)
    }
}
