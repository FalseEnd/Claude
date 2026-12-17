package tw.xiaoliangkou.app

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import tw.xiaoliangkou.app.core.Catalog
import tw.xiaoliangkou.app.data.AppState
import tw.xiaoliangkou.app.data.Couple
import tw.xiaoliangkou.app.data.Mood
import tw.xiaoliangkou.app.data.Profile
import tw.xiaoliangkou.app.data.Sharing
import tw.xiaoliangkou.app.ui.AppViewModel
import tw.xiaoliangkou.app.ui.SheetSpec
import tw.xiaoliangkou.app.ui.components.HomeMoodCats
import tw.xiaoliangkou.app.ui.components.homeCatPortrait
import tw.xiaoliangkou.app.ui.screens.HomeScreen
import tw.xiaoliangkou.app.ui.theme.XlkTheme

/**
 * 首頁雙貓依照兩人各自的今日心情切換，同時涵蓋深色模式及窄螢幕。
 * 截圖：./gradlew testDebugUnitTest -Proborazzi.test.record=true --tests 'tw.xiaoliangkou.app.CatsScreensTest'
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h420dp-xhdpi")
class CatsScreensTest {
    @get:Rule val compose = createComposeRule()

    private fun cats(name: String) {
        compose.setContent {
            XlkTheme {
                Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    HomeMoodCats("小晴", Catalog.mood("excited"), "小雨", Catalog.mood("sad"))
                    HomeMoodCats("小晴", Catalog.mood("shy"), "小雨", Catalog.mood("hungry"))
                    HomeMoodCats("小晴", null, "小雨", null)
                }
            }
        }
        compose.mainClock.advanceTimeBy(500)
        compose.onRoot().captureRoboImage("build/screens/$name.png")
    }

    @Test fun cats() = cats("90_cats")

    @Config(qualifiers = "w400dp-h420dp-night-xhdpi")
    @Test fun catsAtNight() = cats("90b_cats_night")

    @Config(qualifiers = "w320dp-h420dp-xhdpi")
    @Test fun catsOnASmallPhone() = cats("90c_cats_small")

    @Test fun everyCatalogMoodHasItsOwnPortraitForBothCats() {
        val resources = RuntimeEnvironment.getApplication().resources
        for (partner in listOf(false, true)) {
            val coat = if (partner) "tabby" else "cream"
            for (mood in Catalog.moods) {
                val id = homeCatPortrait(mood.key, partner)
                assertEquals("home_${coat}_${mood.key}", resources.getResourceEntryName(id))
            }
            val neutral = homeCatPortrait(null, partner)
            assertEquals("home_${coat}_neutral", resources.getResourceEntryName(neutral))
            assertEquals(neutral, homeCatPortrait("unknown_mood", partner))
        }
    }

    @Test fun homePortraitsOpenMoodOrComfortWithoutPosting() {
        val routes = mutableListOf<String>()
        val sheets = mutableListOf<SheetSpec>()
        val s = AppState(me = Profile("me", "小晴"), partner = Profile("partner", "小雨"), couple = Couple("couple"))
        val vm = AppViewModel(RuntimeEnvironment.getApplication())
        compose.setContent {
            XlkTheme { HomeScreen(s, vm, open = { routes += it }, sheet = { sheets += it }) }
        }
        compose.onNodeWithContentDescription("小晴的小貓").performClick()
        compose.onNodeWithContentDescription("小雨的小貓").performClick()
        assertEquals(listOf("mood"), routes)
        assertTrue(sheets.single() is SheetSpec.Comfort)
    }

    @Test fun homeUpdatesEachCatsLatestSharedMoodIndependently() {
        val me = Profile("me", "小晴")
        val partner = Profile("partner", "小雨")
        val noon = LocalDate.now().atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant()
        val myFirst = Mood(1, me.id, "shy", createdAt = noon.toString())
        val theirFirst = Mood(2, partner.id, "sad", createdAt = noon.toString())
        val sharing = Sharing(partner.id, shareMood = true)
        val state = mutableStateOf(AppState(me = me, partner = partner, couple = Couple("couple"),
            partnerSharing = sharing, moods = listOf(myFirst, theirFirst)))
        val vm = AppViewModel(RuntimeEnvironment.getApplication())
        compose.setContent { XlkTheme { HomeScreen(state.value, vm, {}, {}) } }
        fun check(myDescription: String, theirDescription: String) {
            compose.onNodeWithContentDescription(myDescription).assertExists()
            compose.onNodeWithContentDescription(theirDescription).assertExists()
        }
        check("小晴的小貓，害羞", "小雨的小貓，難過")
        val myNew = myFirst.copy(id = 3, mood = "busy", createdAt = noon.plusSeconds(60).toString())
        compose.runOnIdle { state.value = state.value.copy(moods = listOf(myNew, theirFirst, myFirst)) }
        check("小晴的小貓，忙翻了", "小雨的小貓，難過")

        val theirNew = theirFirst.copy(id = 4, mood = "happy", createdAt = noon.plusSeconds(60).toString())
        compose.runOnIdle { state.value = state.value.copy(moods = listOf(myNew, theirFirst, myFirst, theirNew)) }
        check("小晴的小貓，忙翻了", "小雨的小貓，開心")
        compose.runOnIdle { state.value = state.value.copy(partnerSharing = sharing.copy(shareMood = false)) }
        check("小晴的小貓，忙翻了", "小雨的小貓")
        compose.onNodeWithContentDescription("小雨的小貓，開心").assertDoesNotExist()

        val yesterday = theirFirst.copy(createdAt = noon.minusSeconds(86400).toString())
        compose.runOnIdle { state.value = state.value.copy(partnerSharing = sharing, moods = listOf(yesterday)) }
        check("小晴的小貓", "小雨的小貓")
    }

    /** App 圖示：圓形、圓角方形的遮罩，和單色的主題圖示（手機桌面約 48～64 dp，這裡放大看細節） */
    @Test fun appIcon() {
        compose.setContent {
            Row(Modifier.fillMaxSize().background(Color(0xFF6B6B6B)).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(CircleShape, RoundedCornerShape(28.dp)).forEach { shape ->
                    Box(Modifier.size(96.dp).clip(shape).background(colorResource(R.color.launcher_bg))) {
                        Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.fillMaxSize().scale(1.5f))
                    }
                }
                Box(Modifier.size(96.dp).clip(CircleShape).background(Color(0xFF2B3A4A))) {
                    Image(painterResource(R.drawable.ic_launcher_monochrome), null, Modifier.fillMaxSize().scale(1.5f), colorFilter = ColorFilter.tint(Color(0xFFCFE3FF)))
                }
                Box(Modifier.size(48.dp).clip(CircleShape).background(colorResource(R.color.launcher_bg))) {
                    Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.fillMaxSize().scale(1.5f))
                }
            }
        }
        compose.onRoot().captureRoboImage("build/screens/91_app_icon.png")
    }
}
