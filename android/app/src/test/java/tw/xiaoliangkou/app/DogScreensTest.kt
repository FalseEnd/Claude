package tw.xiaoliangkou.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import tw.xiaoliangkou.app.core.Pet
import tw.xiaoliangkou.app.core.Pet.Species
import tw.xiaoliangkou.app.data.AppState
import tw.xiaoliangkou.app.data.DemoRepository
import tw.xiaoliangkou.app.data.RemoteRepository
import tw.xiaoliangkou.app.ui.AppViewModel
import tw.xiaoliangkou.app.ui.components.CatFace
import tw.xiaoliangkou.app.ui.components.MOTION_MS
import tw.xiaoliangkou.app.ui.components.PetDog
import tw.xiaoliangkou.app.ui.screens.HomePetCard
import tw.xiaoliangkou.app.ui.screens.LocalPetClock
import tw.xiaoliangkou.app.ui.screens.PetScreen
import tw.xiaoliangkou.app.ui.screens.petMenuText
import tw.xiaoliangkou.app.ui.theme.XlkTheme
import java.time.Instant

/**
 * 狗狗：15 種品種、混種、長大、照顧的樣子，首頁兩隻都在、寵物頁切換貓狗、領養混種。
 * 截圖：./gradlew testDebugUnitTest -Proborazzi.test.record=true --tests 'tw.xiaoliangkou.app.DogScreensTest'
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h2000dp-xhdpi")
class DogScreensTest {
    @get:Rule val compose = createComposeRule()

    private val scope = CoroutineScope(SupervisorJob())
    private val demo = DemoRepository(scope).also { it.running = false }
    private val vm by lazy { AppViewModel(RuntimeEnvironment.getApplication()) }
    private val s: AppState get() = demo.state.value
    /** 下午 3 點（台北），房間是白天 */
    private val afternoon = Instant.parse("2026-11-30T07:00:00Z")

    @After fun tearDown() = scope.cancel()

    private fun show(advance: Long = 1500, content: @Composable () -> Unit) {
        compose.setContent {
            CompositionLocalProvider(LocalPetClock provides { afternoon }) {
                XlkTheme { Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { content() } }
            }
        }
        compose.mainClock.advanceTimeBy(advance)
        compose.waitForIdle()
    }

    private fun has(text: String) = compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()

    @Composable
    private fun Cell(label: String, content: @Composable () -> Unit) {
        Column(Modifier.size(124.dp, 128.dp), horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
            Box(Modifier.fillMaxWidth().height(104.dp).background(MaterialTheme.colorScheme.surfaceVariant)) { content() }
            Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
    }

    @Test fun everyBreedAndSomeMixes() {
        val mixes = listOf("shiba" to "dachshund", "dachshund" to "shiba", "corgi" to "husky", "golden" to "poodle", "beagle" to "chihuahua", "formosan" to "shiba")
        show {
            Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                (Pet.dogBreeds.map { it.key to null } + mixes).chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        row.forEach { (a, b) -> Cell(Pet.mixNickname(a, b)?.let { "${it}混種" } ?: Pet.breed(a).label) { PetDog(a, b, 3, CatFace.OK, Modifier.fillMaxSize(), animated = false) } }
                    }
                }
            }
        }
        assertTrue("看得出是混種", compose.onAllNodesWithContentDescription("柴犬 × 臘腸犬", substring = true).fetchSemanticsNodes().isNotEmpty())
        compose.onRoot().captureRoboImage("build/screens/120_dog_breeds.png")
    }

    @Test fun growingUpFacesAndCare() {
        compose.mainClock.autoAdvance = false
        val faces = listOf(CatFace.HAPPY, CatFace.HUNGRY, CatFace.SAD, CatFace.DIRTY, CatFace.SLEEPING)
        val props = listOf("kibble", "jerky", "ball", "frisbee", "walk", "pet", "bath", "brush", "tilt")
        show(MOTION_MS / 2L) {
            Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (0..2).forEach { st -> Cell(Pet.dogStages[st].label) { PetDog("shiba", "dachshund", st, CatFace.OK, Modifier.fillMaxSize(), animated = false) } }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (3..4).forEach { st -> Cell(Pet.dogStages[st].label) { PetDog("shiba", "dachshund", st, CatFace.OK, Modifier.fillMaxSize(), animated = false) } }
                }
                faces.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        row.forEach { f -> Cell(f.name) { PetDog("corgi", null, 2, f, Modifier.fillMaxSize(), animated = false) } }
                    }
                }
                props.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        row.forEach { p -> Cell(p) { PetDog("golden", null, 2, CatFace.PLAYING, Modifier.fillMaxSize(), prop = p) } }
                    }
                }
            }
        }
        compose.onRoot().captureRoboImage("build/screens/121_dog_care.png")
    }

    @Test fun homeShowsTheCatAndTheDog() {
        show { Column { HomePetCard(s, vm) {} } }
        assertTrue(has("麻糬"))
        assertTrue(has("柴臘"))
        assertTrue("狗狗長大的名字", has("小奶狗"))
        assertEquals("麻糬（幼貓）、柴臘（小奶狗） 等你來餵", petMenuText(s))
        compose.onRoot().captureRoboImage("build/screens/122_dog_home.png")
    }

    @Test fun petScreenSwitchesToTheDog() {
        show { PetScreen(s, vm, {}, {}, Species.DOG) }
        assertTrue(has("柴臘（狗狗）"))
        assertTrue(has("柴犬 × 臘腸犬（柴臘）"))
        assertTrue("狗狗的玩具", run { compose.onNodeWithText("陪玩").performClick(); compose.waitForIdle(); has("飛盤") && has("散步") && !has("雷射筆") })
        compose.onRoot().captureRoboImage("build/screens/123_dog_room.png")
        compose.onNodeWithText("麻糬（貓咪）").performClick()
        compose.waitForIdle()
        assertTrue("切回小貓", has("逗貓棒") || has("橘貓"))
    }

    @Test fun adoptAMixedDog() {
        demo.demoAction("dogReset")
        val end = System.currentTimeMillis() + 5_000
        while (s.dog?.pet != null && System.currentTimeMillis() < end) Thread.sleep(20)
        assertNull(s.dog?.pet)
        show { PetScreen(s, vm, {}, {}, Species.DOG) }
        assertTrue(has("領養一隻小狗"))
        compose.onNodeWithText("混種").performScrollTo().performClick()
        compose.waitForIdle()
        assertTrue(has("混到的品種"))
        compose.onRoot().captureRoboImage("build/screens/124_dog_adopt.png")
        runBlocking { demo.adoptPet("阿柴", "shiba", Species.DOG, "corgi") }
        val dog = s.dog?.pet
        assertNotNull(dog)
        assertEquals("corgi", dog!!.coat2)
        assertEquals("柴犬 × 柯基", dog.kindLabel)
        assertEquals("麻糬", s.pet?.pet?.name)
    }

    @Test fun dogsWaitForTheDatabase() {
        val old = s.copy(dbSchema = RemoteRepository.CATS_SCHEMA, dog = null)
        assertTrue(old.newFeaturesOutdated)
        show { PetScreen(old, vm, {}, {}, Species.DOG) }
        assertTrue("舊的資料庫只有小貓", has("我們的貓咪") && !has("柴臘"))
    }
}
