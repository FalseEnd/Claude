package tw.xiaoliangkou.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import tw.xiaoliangkou.app.data.AppState
import tw.xiaoliangkou.app.data.DemoRepository
import tw.xiaoliangkou.app.data.RemoteRepository
import tw.xiaoliangkou.app.ui.AppViewModel
import tw.xiaoliangkou.app.ui.screens.CalendarScreen
import tw.xiaoliangkou.app.ui.screens.CalorieAddSheet
import tw.xiaoliangkou.app.ui.screens.CalorieCard
import tw.xiaoliangkou.app.ui.screens.CalorieGoalSheet
import tw.xiaoliangkou.app.ui.screens.calorieMark
import tw.xiaoliangkou.app.ui.theme.XlkTheme
import java.time.LocalDate

/**
 * 日曆的卡路里：這天吃了多少、每一餐、另一半、飲食建議、下一餐；記一筆、設定目標（依身高體重算）。
 * 截圖：./gradlew testDebugUnitTest -Proborazzi.test.record=true --tests 'tw.xiaoliangkou.app.CalorieScreensTest'
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h2400dp-xhdpi")
class CalorieScreensTest {
    @get:Rule val compose = createComposeRule()

    private val scope = CoroutineScope(SupervisorJob())
    private val demo = DemoRepository(scope).also { it.running = false }
    private val vm by lazy { AppViewModel(RuntimeEnvironment.getApplication()) }
    private val s: AppState get() = demo.state.value
    private val today = LocalDate.now()
    /** 今天中午 12 點半 */
    private val noon = today.atTime(12, 30)

    @After fun tearDown() = scope.cancel()

    private fun show(content: @Composable () -> Unit) {
        compose.setContent { XlkTheme { Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { content() } } }
        compose.mainClock.advanceTimeBy(1500)
        compose.waitForIdle()
    }

    private fun has(text: String) = compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()

    @Test fun todaysCard() {
        show { Column(Modifier.padding(16.dp)) { CalorieCard(s, vm, today, {}, noon) } }
        // 我：三明治 280 + 拿鐵 150；目標 2,200
        assertTrue(has("目標 2,200"))
        assertTrue(has("430"))
        assertTrue(has("還能吃 1,770 大卡"))
        assertTrue(has("火腿蛋三明治"))
        // 小雨：燕麥粥、水煮蛋、雞肉飯、燙青菜＝600，目標 1,600
        assertTrue(has("600／1,600 大卡"))
        assertTrue(has("飲食建議"))
        assertTrue("沒有要注意的：鼓勵一下", has("目前吃得不錯"))
        // 中午 12 點半、吃過早餐：推薦午餐
        assertTrue(has("午餐可以吃"))
        compose.onRoot().captureRoboImage("build/screens/130_calories_today.png")
    }

    @Test fun aHeavyDay() {
        val day = today.minusDays(2)
        show { Column(Modifier.padding(16.dp)) { CalorieCard(s, vm, day, {}, noon) } }
        // 蛋餅 260、雞腿便當 800、珍奶 650、鹽酥雞 700＝2,410
        assertTrue(has("多了 210 大卡"))
        assertTrue(has("比目標多了 210 大卡"))
        assertTrue(has("甜的吃了 650 大卡"))
        assertTrue(has("炸的吃得比較多"))
        assertFalse("過去的日子不推薦下一餐", has("可以吃"))
        assertEquals(true, calorieMark(s, day)?.second)
        assertEquals(false, calorieMark(s, today)?.second)
        assertNull("沒記的日子", calorieMark(s, today.minusDays(5)))
        compose.onRoot().captureRoboImage("build/screens/131_calories_heavy.png")
    }

    @Test fun calendarHasTheCard() {
        show { CalendarScreen(s, vm, {}) }
        compose.onAllNodesWithText("卡路里")[1].performScrollTo()
        assertTrue(has("目標 2,200"))
        compose.onRoot().captureRoboImage("build/screens/132_calories_calendar.png")
    }

    @Test fun addAMeal() {
        show { CalorieAddSheet(vm, today, "lunch") {} }
        assertTrue(has("雞腿便當 800"))
        assertTrue(has("更多…"))
        // 打清單上的名字：熱量幫你填
        compose.onNode(hasSetTextAction() and hasText("吃了什麼")).performTextReplacement("牛肉麵")
        compose.waitForIdle()
        assertTrue(compose.onAllNodes(hasSetTextAction() and hasText("650")).fetchSemanticsNodes().isNotEmpty())
        compose.onRoot().captureRoboImage("build/screens/133_calories_add.png")
    }

    @Test fun goalCalculator() {
        show { CalorieGoalSheet(s, vm, today) {} }
        compose.onNodeWithText("依身高體重幫我算").performClick()
        compose.waitForIdle()
        compose.onNode(hasSetTextAction() and hasText("年齡")).performTextReplacement("30")
        compose.onNode(hasSetTextAction() and hasText("身高 cm")).performTextReplacement("160")
        compose.onNode(hasSetTextAction() and hasText("體重 kg")).performTextReplacement("55")
        compose.waitForIdle()
        assertTrue(has("建議每天 1,700 大卡（BMI 21.5，健康體重）"))
        compose.onNodeWithText("用 1,700 大卡").performClick()
        compose.waitForIdle()
        assertTrue(compose.onAllNodes(hasSetTextAction() and hasText("1700")).fetchSemanticsNodes().isNotEmpty())
        compose.onRoot().captureRoboImage("build/screens/134_calories_goal.png")
    }

    @Test fun oldDatabase() {
        val old = s.copy(dbSchema = RemoteRepository.CATS_SCHEMA)
        show { Column(Modifier.padding(16.dp)) { CalorieCard(old, vm, today, {}, noon) } }
        assertTrue(has("再更新一次資料庫就能記每天吃了多少"))
        assertFalse(has("目標 2,200"))
        assertNull(calorieMark(old, today))
    }
}
