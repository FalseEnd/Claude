package tw.drill.roster

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import tw.drill.roster.ui.MainScreen
import tw.drill.roster.ui.RosterTheme
import tw.drill.roster.ui.SettingsScreen
import java.time.LocalDate

/**
 * 不用模擬器，用 Robolectric 把畫面畫成圖片檢查排版。
 * ./gradlew recordRoborazziDebug，圖片在 app/build/screens/
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xxhdpi")
class ScreensTest {
    @get:Rule val compose = createComposeRule()

    private fun demo(): AppData {
        var d = AppData.sample().copy(dateEpochDay = LocalDate.of(2026, 12, 8).toEpochDay())
        fun id(n: String) = (d.people + d.absenceTypes + d.drillTasks + d.guardSlots).first { it.name == n }.id
        d = d.setAbsenceMembers(id("休假"), setOf(id("陳志明"), id("林建宏")))
        d = d.setAbsenceMembers(id("公差"), setOf(id("黃俊傑")))
        d = d.setTaskMembers(id("體能訓練"), setOf(id("張家豪"), id("李承翰"), id("王冠宇"), id("吳宗翰"), id("劉彥廷")))
        d = d.setTaskMembers(id("射擊預習"), setOf(id("蔡宇軒"), id("楊柏翰"), id("許哲瑋"), id("鄭凱文")))
        d = d.setTaskMembers(id("衛哨勤務"), setOf(id("謝昀廷"), id("郭子豪")))
        d = d.setGuardMembers(id("0600-0800"), setOf(id("洪偉倫")))
        d = d.setGuardMembers(id("0800-1000"), setOf(id("邱品睿"), id("曾冠廷")))
        return d
    }

    private fun main(name: String, start: AppData, dark: Boolean = false, preview: Boolean = false) {
        var data by mutableStateOf(start)
        compose.setContent {
            RosterTheme(dark = dark) {
                MainScreen(data = data, onUpdate = { data = it(data) }, onOpenSettings = {}, initialPreview = preview)
            }
        }
        compose.mainClock.advanceTimeBy(1500)
        if (preview) captureScreenRoboImage("build/screens/$name.png")
        else compose.onRoot().captureRoboImage("build/screens/$name.png")
    }

    @Test fun empty() = main("01_empty", AppData(dateEpochDay = LocalDate.of(2026, 12, 8).toEpochDay()))
    @Test fun inProgress() = main("02_main", demo())
    @Test fun dark() = main("03_main_dark", demo(), dark = true)
    @Test fun done() = main("04_done", demo().let { it.autoDistribute(it.tasks.map { t -> t.id }) })
    @Test fun maint() = main("05_maint", demo().copy(mode = Mode.MAINT))
    @Test fun shoot() = main("05b_shoot", demo().copy(mode = Mode.SHOOT))
    @Test fun preview() = main("06_preview", demo(), preview = true)

    @Test fun picker() {
        var data by mutableStateOf(demo())
        compose.setContent { RosterTheme { MainScreen(data = data, onUpdate = { data = it(data) }, onOpenSettings = {}) } }
        compose.onNodeWithContentDescription("選擇射擊預習 人員").performClick()
        compose.mainClock.advanceTimeBy(1500)
        captureScreenRoboImage("build/screens/07_picker.png")
    }

    @Test fun person() {
        var data by mutableStateOf(demo())
        compose.setContent { RosterTheme { MainScreen(data = data, onUpdate = { data = it(data) }, onOpenSettings = {}) } }
        compose.onNodeWithText("邱品睿").performClick()
        compose.mainClock.advanceTimeBy(1500)
        captureScreenRoboImage("build/screens/08_person.png")
    }

    @Test fun settings() {
        var data by mutableStateOf(demo())
        compose.setContent { RosterTheme { SettingsScreen(data = data, onUpdate = { data = it(data) }, onBack = {}) } }
        compose.mainClock.advanceTimeBy(1000)
        compose.onRoot().captureRoboImage("build/screens/09_settings.png")
        compose.onNodeWithText("新增人員").performClick()
        compose.mainClock.advanceTimeBy(1000)
        captureScreenRoboImage("build/screens/10_add.png")
    }
}
