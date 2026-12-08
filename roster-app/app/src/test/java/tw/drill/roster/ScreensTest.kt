package tw.drill.roster

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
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
        var d = AppData.sample().copy(dateEpochDay = LocalDate.of(2026, 12, 8).toEpochDay()).select("r-shoot").markSeen()
        fun id(n: String) = (d.people + d.absenceTypes + d.tasks).first { it.name == n }.id
        d = d.setAbsenceMembers(id("休假"), setOf(id("陳志明"), id("林建宏")))
        d = d.setAbsenceMembers(id("公差"), setOf(id("黃俊傑")))
        d = d.setTaskMembers(id("佈置靶場勤務"), setOf(id("張家豪"), id("李承翰"), id("王冠宇"), id("吳宗翰"), id("劉彥廷")))
        d = d.setTaskMembers(id("第一波"), setOf(id("蔡宇軒"), id("楊柏翰"), id("許哲瑋"), id("鄭凱文")))
        d = d.setTaskMembers(id("第二波"), setOf(id("謝昀廷"), id("郭子豪")))
        d = d.importDuty(
            GUARD_ID,
            parseDuty("12/8\n06-08 洪偉倫\n08-10 邱品睿、曾冠廷\n10-12 張三豐", d.people, emptyList(), d.date).days,
        )
        d = d.setDutyRow(MEAL_ID, 0, "", setOf(id("廖育誠")), emptyList())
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

    @Test fun empty() = main("01_empty", AppData(dateEpochDay = LocalDate.of(2026, 12, 8).toEpochDay()).markSeen())
    @Test fun inProgress() = main("02_main", demo())
    @Test fun dark() = main("03_main_dark", demo(), dark = true)
    @Test fun done() = main("04_done", demo().let { it.autoDistribute(it.tasks.map { t -> t.id }) })
    @Test fun maint() = main("05_maint", demo().select("r-maint"))
    @Test fun drill() = main("05b_drill", demo().select("r-drill"))
    @Test fun preview() = main("06_preview", demo(), preview = true)

    @Test fun picker() {
        var data by mutableStateOf(demo())
        compose.setContent { RosterTheme { MainScreen(data = data, onUpdate = { data = it(data) }, onOpenSettings = {}) } }
        compose.onNodeWithContentDescription("選擇第一波 人員").performClick()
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

    @Test fun dutyRow() {
        var data by mutableStateOf(demo())
        compose.setContent { RosterTheme { MainScreen(data = data, onUpdate = { data = it(data) }, onOpenSettings = {}) } }
        compose.onNodeWithContentDescription("編輯衛哨08-10").performClick()
        compose.mainClock.advanceTimeBy(1500)
        captureScreenRoboImage("build/screens/11_duty_row.png")
    }

    @Test fun pasteWeek() {
        var data by mutableStateOf(demo())
        compose.setContent { RosterTheme { MainScreen(data = data, onUpdate = { data = it(data) }, onOpenSettings = {}) } }
        compose.onAllNodesWithText("貼上整週")[0].performClick()
        compose.mainClock.advanceTimeBy(1500)
        captureScreenRoboImage("build/screens/12_paste.png")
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
