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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import java.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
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
import org.robolectric.shadows.ShadowLooper
import tw.xiaoliangkou.app.core.Pet
import tw.xiaoliangkou.app.data.AppState
import tw.xiaoliangkou.app.data.CoupleRepository
import tw.xiaoliangkou.app.data.DemoRepository
import tw.xiaoliangkou.app.data.PetDto
import tw.xiaoliangkou.app.data.PetEvent
import tw.xiaoliangkou.app.data.PetResponse
import tw.xiaoliangkou.app.data.PetResult
import tw.xiaoliangkou.app.data.PetToday
import tw.xiaoliangkou.app.data.RemoteRepository
import tw.xiaoliangkou.app.ui.AppViewModel
import tw.xiaoliangkou.app.ui.components.CatFace
import tw.xiaoliangkou.app.ui.components.PetCat
import tw.xiaoliangkou.app.ui.screens.HomePetCard
import tw.xiaoliangkou.app.ui.screens.HomeScreen
import tw.xiaoliangkou.app.ui.screens.LocalPetClock
import tw.xiaoliangkou.app.ui.screens.PetScreen
import tw.xiaoliangkou.app.ui.theme.XlkTheme

/**
 * 一起養的小貓：毛色、長大、表情、照顧的樣子，首頁的卡片、牠的房間（白天、晚上）、領養。
 * 截圖：./gradlew testDebugUnitTest -Proborazzi.test.record=true --tests 'tw.xiaoliangkou.app.PetScreensTest'
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h2000dp-xhdpi")
class PetScreensTest {
    @get:Rule val compose = createComposeRule()

    private val scope = CoroutineScope(SupervisorJob())
    private val demo = DemoRepository(scope).also { it.running = false }
    private val vm by lazy { AppViewModel(RuntimeEnvironment.getApplication()) }

    /** 台北下午 3 點、晚上 11 點半 */
    private val afternoon = Instant.parse("2026-10-28T07:00:00Z")
    private val night = Instant.parse("2026-10-28T15:30:00Z")

    @After fun tearDown() = scope.cancel()

    private fun pet(at: Instant, fullness: Double = 66.0, happiness: Double = 72.0, cleanliness: Double = 61.0, xp: Int = 168) = PetDto(
        name = "麻糬", coat = "orange", fullness = fullness, happiness = happiness, cleanliness = cleanliness, xp = xp, streak = 12,
        lastFedOn = Pet.localDay(at).toString(), adoptedBy = DemoRepository.PARTNER, adoptedAt = at.minusSeconds(11 * 86400L).toString(),
        updatedAt = at.toString(),
    )

    private fun events(at: Instant) = listOf(
        PetEvent(5, DemoRepository.ME, "pet", null, 2, at.minusSeconds(600).toString()),
        PetEvent(4, DemoRepository.ME, "pet", null, 2, at.minusSeconds(660).toString()),
        PetEvent(3, DemoRepository.PARTNER, "feed", "can", 12, at.minusSeconds(7200).toString()),
        PetEvent(2, DemoRepository.ME, "grow", "幼貓", 0, at.minusSeconds(3 * 86400L).toString()),
        PetEvent(1, DemoRepository.PARTNER, "adopt", "orange", 0, at.minusSeconds(11 * 86400L).toString()),
    )

    private fun state(at: Instant = afternoon, p: PetDto? = pet(at), today: PetToday = PetToday(feeds = 1, pets = 2)): AppState =
        demo.state.value.copy(pet = PetResponse(p, today, if (p == null) emptyList() else events(at)), dog = null)

    private fun show(at: Instant, content: @Composable () -> Unit) {
        compose.setContent {
            CompositionLocalProvider(LocalPetClock provides { at }) {
                XlkTheme { Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { content() } }
            }
        }
        compose.mainClock.advanceTimeBy(1200)
        compose.waitForIdle()
    }

    private fun capture(name: String, large: Boolean = false) =
        compose.onRoot().captureRoboImage(if (large) "build/screens-large/$name.png" else "build/screens/$name.png")

    private fun has(text: String) = compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()

    private fun idleUntil(cond: () -> Boolean) {
        val end = System.currentTimeMillis() + 30_000
        while (!cond() && System.currentTimeMillis() < end) { ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(50); Thread.sleep(10) }
        assertTrue(cond())
    }

    private fun setRepo(repo: CoupleRepository) {
        @Suppress("UNCHECKED_CAST")
        val field = vm.container.javaClass.getDeclaredField("_repo").apply { isAccessible = true }.get(vm.container) as MutableStateFlow<CoupleRepository?>
        field.value = repo
    }

    /** 六種毛色、五個階段、每種表情和照顧的樣子 */
    @Config(qualifiers = "w400dp-h1600dp-xhdpi")
    @Test fun catGallery() {
        show(afternoon) {
            Column(Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("毛色（小奶貓／大胖貓）")
                Pet.coats.chunked(5).forEach { row ->
                    Row { row.forEach { c -> PetCat(c.key, 0, CatFace.OK, Modifier.weight(1f).height(72.dp)) } }
                    Row { row.forEach { c -> PetCat(c.key, 4, CatFace.HAPPY, Modifier.weight(1f).height(72.dp)) } }
                }
                Text("長大")
                Row { (0..4).forEach { st -> PetCat("gray", st, CatFace.OK, Modifier.weight(1f).height(110.dp)) } }
                Text("表情")
                Row { listOf(CatFace.OK, CatFace.HAPPY, CatFace.HUNGRY, CatFace.SAD, CatFace.DIRTY).forEach { f -> PetCat("orange", 2, f, Modifier.weight(1f).height(110.dp)) } }
                Row { listOf(CatFace.SLEEPING, CatFace.EATING, CatFace.PURRING, CatFace.PLAYING).forEach { f -> PetCat("black", 2, f, Modifier.weight(1f).height(110.dp)) } }
                Text("照顧")
                Row { listOf("kibble", "can", "fish", "wand").forEach { p -> PetCat("calico", 1, CatFace.EATING, Modifier.weight(1f).height(120.dp), prop = p) } }
                Row { listOf("laser", "yarn", "bath", "brush").forEach { p -> PetCat("tuxedo", 3, CatFace.PLAYING, Modifier.weight(1f).height(120.dp), prop = p) } }
                Row { PetCat("white", 3, CatFace.OK, Modifier.size(200.dp)); PetCat("calico", 4, CatFace.PURRING, Modifier.size(200.dp)) }
            }
        }
        capture("100_pet_gallery")
    }

    @Test fun petRoomInTheAfternoon() {
        show(afternoon) { PetScreen(state(), vm, back = {}, open = {}) }
        assertTrue(has("麻糬"))
        assertTrue(has("幼貓"))
        assertTrue(has("連續照顧 12 天"))
        assertTrue("小雨領養的第 12 天", has("橘貓 · 小雨 領養的 · 第 12 天"))
        assertTrue(has("再 232 長成少年貓"))
        assertTrue(has("今天的任務"))
        assertTrue(has("2/3"))
        assertTrue("連續的摸摸合成一行", has("阿哲 摸摸牠 ×2"))
        assertTrue(has("小雨 餵了罐罐"))
        assertTrue(has("長大成幼貓了！"))
        assertTrue(has("今天也很乖"))
        capture("101_pet_room")
    }

    @Test fun petRoomAtNightAndHungry() {
        // 晚上肚子餓了：餓了半夜也會叫
        show(night) { PetScreen(state(night, pet(night, fullness = 12.0, happiness = 20.0, cleanliness = 18.0), PetToday()), vm, back = {}, open = {}) }
        assertTrue(has("肚子好餓…"))
        capture("102_pet_room_night")
    }

    @Test fun sleepingAtNight() {
        show(night) { PetScreen(state(night), vm, back = {}, open = {}) }
        assertTrue(has("呼嚕呼嚕…睡著了"))
    }

    @Test fun careInterruptsGroomingAndSleepingCatsStayAsleep() {
        val prop = mutableStateOf<String?>(null)
        val face = mutableStateOf(CatFace.OK)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            PetCat("orange", 2, face.value, Modifier.size(160.dp), prop = prop.value, autonomous = true)
        }
        compose.mainClock.advanceTimeByFrame()
        fun sees(description: String) = compose.onNodeWithContentDescription(description, substring = true)
        // The first grooming bout begins after a variable pause.
        val grooming = compose.onAllNodesWithContentDescription("低頭舔前腳", substring = true)
        for (step in 1..18) {
            compose.mainClock.advanceTimeBy(500)
            if (grooming.fetchSemanticsNodes().isNotEmpty()) break
        }
        sees("低頭舔前腳").assertExists()
        compose.runOnIdle { prop.value = "brush" }
        compose.mainClock.advanceTimeBy(64)
        sees("順著梳子抬頭").assertExists()
        compose.runOnIdle { prop.value = null; face.value = CatFace.SLEEPING }
        compose.mainClock.advanceTimeBy(10_000)
        sees("睡著了").assertExists()
    }

    @Config(qualifiers = "zh-rTW-w360dp-h720dp-xhdpi")
    @Test fun smallPhoneKeepsActionsAndPickerReachableAndBackClosesTheTrayFirst() {
        var exited = false
        show(afternoon) { PetScreen(demo.state.collectAsStateValue(), vm, back = { exited = true }, open = {}) }
        compose.onNodeWithText("梳毛").assertIsDisplayed()
        compose.onNodeWithText("餵食").performClick()
        compose.mainClock.advanceTimeBy(600)
        compose.onNodeWithText("罐罐").assertIsDisplayed()
        compose.onNodeWithText("陪玩").performClick()
        compose.mainClock.advanceTimeBy(600)
        compose.onNodeWithText("毛線球").assertIsDisplayed()
        compose.onNodeWithText("罐罐").assertDoesNotExist()
        compose.onNodeWithContentDescription("返回").performClick()
        compose.onNodeWithText("毛線球").assertDoesNotExist()
        assertFalse(exited)
        compose.onNodeWithContentDescription("返回").performClick()
        assertTrue(exited)
    }

    @Config(qualifiers = "zh-rTW-w360dp-h720dp-xhdpi")
    @Test fun oneHorizontalStrokeIsOnePetAndScrollingDoesNotPet() {
        setRepo(demo)
        val before = demo.state.value.pet!!.today.pets
        show(afternoon) { PetScreen(demo.state.collectAsStateValue(), vm, {}, {}) }
        val room = compose.onNodeWithContentDescription("摸摸麻糬")
        room.performTouchInput { swipeLeft() }
        idleUntil { demo.state.value.pet!!.today.pets > before && !vm.busy }
        compose.mainClock.advanceTimeBy(500)
        assertEquals(before + 1, demo.state.value.pet!!.today.pets)
        room.performTouchInput { swipeUp() }
        compose.mainClock.advanceTimeBy(700)
        assertEquals(before + 1, demo.state.value.pet!!.today.pets)
    }

    @Test fun lateDogResponseCannotPutAPropOrMessageInTheCatRoom() {
        val response = CompletableDeferred<Unit>()
        var calls = 0
        setRepo(object : CoupleRepository by demo {
            override suspend fun petAction(action: String, item: String?, species: Pet.Species): PetResult {
                calls++
                response.await()
                return demo.petAction(action, item, species)
            }
        })
        show(afternoon) { PetScreen(demo.state.collectAsStateValue(), vm, {}, {}, Pet.Species.DOG) }
        compose.onNodeWithText("陪玩").performClick()
        compose.onNodeWithText("散步").performClick()
        idleUntil { calls > 0 }
        compose.onNodeWithText("摸摸").assertIsNotEnabled()
        compose.onNodeWithText("麻糬（貓咪）").performClick()
        response.complete(Unit)
        idleUntil { !vm.busy }
        compose.mainClock.advanceTimeBy(400)
        compose.onNodeWithText("麻糬（貓咪）").assertIsSelected()
        assertFalse(has("出去散步囉"))
        assertEquals(1, calls)
        assertEquals("walk", demo.state.value.dog!!.events.first { it.action == "play" }.item)
    }

    // 360 × 640 dp portrait with a 24 dp status bar and a 48 dp navigation bar.
    @Config(qualifiers = "zh-rTW-w360dp-h568dp-xhdpi")
    @Test fun shortScreenKeepsTheRoomInPlaceAcrossBothTrays() {
        show(afternoon) { PetScreen(demo.state.collectAsStateValue(), vm, {}, {}) }
        fun roomBounds() = compose.onNodeWithContentDescription("摸摸麻糬").fetchSemanticsNode().boundsInRoot
        val original = roomBounds()
        listOf("餵食" to "小魚乾", "陪玩" to "雷射筆").forEach { (action, option) ->
            compose.onNodeWithText(action).performClick()
            compose.mainClock.advanceTimeBy(800)
            compose.onNodeWithText(option).assertIsDisplayed().assertHasClickAction().assertIsEnabled()
            assertEquals(original, roomBounds())
        }
        compose.onNodeWithContentDescription("收起選單").performClick()
        compose.mainClock.advanceTimeBy(500)
        assertEquals(original, roomBounds())
    }

    @Config(qualifiers = "zh-rTW-w320dp-h600dp-xhdpi", fontScale = 1.35f)
    @Test fun compactPickerShowsChoicesWithoutLosingTheAnimal() {
        show(afternoon) { PetScreen(demo.state.collectAsStateValue(), vm, {}, {}) }
        compose.onNodeWithText("陪玩").performClick()
        compose.mainClock.advanceTimeBy(600)
        compose.onNodeWithText("雷射筆").assertIsDisplayed()
        compose.onNodeWithText("餵食").performClick()
        compose.mainClock.advanceTimeBy(600)
        compose.onNodeWithText("小魚乾").assertIsDisplayed()
        val room = compose.onNodeWithContentDescription("摸摸麻糬").fetchSemanticsNode()
        assertTrue(room.boundsInRoot.height >= room.size.height * .70f)
        compose.onNodeWithContentDescription("收起選單").performClick()
        compose.onNodeWithText("洗澡").assertIsDisplayed()
    }

    @Test fun homeShortcutOpensTheDogWhenTheyOnlyHaveADog() {
        val s = demo.state.value
        val routes = mutableListOf<String>()
        show(afternoon) {
            HomeScreen(s.copy(pet = s.pet!!.copy(pet = null)), vm, open = { routes += it }, sheet = {})
        }
        compose.onNodeWithText("寵物").performClick()
        assertEquals(listOf("pet/dog"), routes)
    }

    @Test fun feedingTheCat() {
        setRepo(demo)
        val before = demo.state.value.pet!!
        show(afternoon) { PetScreen(demo.state.collectAsStateValue(), vm, back = {}, open = {}) }
        compose.onNodeWithText("餵食").performClick()
        compose.mainClock.advanceTimeBy(500)
        assertTrue(has("飽足 +45 · 開心 +8"))
        assertTrue(has("今天還能給 3 次"))
        compose.onNodeWithText("罐罐").performClick()
        idleUntil { demo.state.value.pet!!.today.feeds == before.today.feeds + 1 }
        assertEquals("can", demo.state.value.pet!!.events.first().item)
        assertEquals(DemoRepository.ME, demo.state.value.pet!!.events.first().userId)
    }

    @Test fun pettingFromTheHomeCard() {
        setRepo(demo)
        val pets = demo.state.value.pet!!.today.pets
        show(afternoon) { HomePetCard(demo.state.collectAsStateValue(), vm, open = {}) }
        compose.onNodeWithContentDescription("摸摸麻糬").performClick()
        idleUntil { demo.state.value.pet!!.today.pets == pets + 1 }
    }

    @Test fun homeCard() {
        show(afternoon) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                HomePetCard(state(), vm, open = {})
                HomePetCard(state(p = pet(afternoon, fullness = 20.0), today = PetToday()), vm, open = {})
                HomePetCard(state(p = null), vm, open = {})
                HomePetCard(state().copy(dbSchema = RemoteRepository.PET_SCHEMA - 1), vm, open = {})
            }
        }
        assertTrue(has("今天 ✓ 餵飯 · 陪玩 · 摸摸 2/3"))
        assertTrue(has("今天還沒有人餵麻糬"))
        assertTrue(has("去餵牠"))
        assertTrue(has("領養一隻貓咪或狗狗吧"))
        assertTrue(has("再更新一次資料庫就能養了"))
        capture("103_pet_home")
    }

    @Test fun nothingBeforePairing() {
        show(afternoon) { HomePetCard(state().copy(couple = null, partner = null), vm, open = {}) }
        assertFalse(has("麻糬"))
    }

    @Config(qualifiers = "zh-rTW-w360dp-h720dp-xhdpi")
    @Test fun previewAndSwitchingSpeciesKeepBothDraftsWithoutChangingThePets() {
        setRepo(demo)
        val empty = demo.state.value.let { it.copy(pet = it.pet!!.copy(pet = null), dog = it.dog!!.copy(pet = null)) }
        val pets = demo.state.value.pet
        val dog = demo.state.value.dog
        show(afternoon) { PetScreen(empty, vm, {}, {}) }
        compose.onNodeWithText("全部 15 種").performClick()
        compose.onNodeWithText("布偶貓").performScrollTo().performClick()
        compose.onNodeWithText("收起").performScrollTo().performClick()
        compose.mainClock.advanceTimeBy(800)
        compose.onNodeWithText("布偶貓").assertIsDisplayed().assertIsSelected()
        compose.onNodeWithText("幫牠取名字").performScrollTo().performTextInput("湯圓")
        compose.onNodeWithText("狗狗・還沒領養").performClick()
        compose.onNodeWithText("柯基").performScrollTo().performClick()
        compose.mainClock.advanceTimeBy(600)
        compose.onNodeWithText("柯基").assertIsSelected()
        compose.onNodeWithText("試玩").performScrollTo().assertIsDisplayed()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("試玩").performClick()
        // Dispatch the Android tap before ticking the paused Compose frame clock.
        ShadowLooper.idleMainLooper()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(400)
        compose.onNodeWithText("試玩").assertDoesNotExist()
        compose.onNodeWithContentDescription("柯基，追著球跑").assertIsDisplayed()
        compose.onNodeWithText("貓咪・還沒領養").performClick()
        ShadowLooper.idleMainLooper()
        compose.mainClock.autoAdvance = true
        compose.mainClock.advanceTimeBy(600)
        compose.onNodeWithText("湯圓").assertExists()
        compose.onNodeWithText("布偶貓").assertIsSelected()
        compose.onNodeWithText("狗狗・還沒領養").performClick()
        compose.onNodeWithText("柯基").assertIsSelected()
        compose.onNodeWithText("試玩").assertExists()
        assertEquals(pets, demo.state.value.pet)
        assertEquals(dog, demo.state.value.dog)
    }

    @Test fun adopting() {
        setRepo(demo)
        demo.demoAction("petReset")
        idleUntil { demo.state.value.pet?.pet == null }
        show(afternoon) { PetScreen(demo.state.collectAsStateValue(), vm, back = {}, open = {}) }
        assertTrue(has("領養一隻小貓"))
        capture("104_pet_adopt")
        compose.onNodeWithText("黑貓").performClick()
        compose.onNodeWithText("幫牠取名字").performTextInput("煤球")
        compose.onNodeWithText("領養黑貓").performClick()
        idleUntil { demo.state.value.pet?.pet != null }
        val p = demo.state.value.pet!!.pet!!
        assertEquals("煤球", p.name)
        assertEquals("black", p.coat)
        assertEquals(0, p.xp)
        assertEquals("adopt", demo.state.value.pet!!.events.single().action)
    }

    /** 15 種貓、成貓的樣子（品種的特徵：重點色、摺耳、圓臉、花色） */
    @Config(qualifiers = "w400dp-h1000dp-xhdpi")
    @Test fun breeds() {
        show(afternoon) {
            Column(Modifier.fillMaxSize().padding(8.dp)) {
                Pet.coats.chunked(3).forEach { row ->
                    Row {
                        row.forEach { c ->
                            Column(Modifier.weight(1f), horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                                PetCat(c.key, 3, CatFace.OK, Modifier.fillMaxWidth().height(150.dp))
                                Text(c.label)
                            }
                        }
                    }
                }
            }
        }
        capture("105_pet_breeds")
    }

    /** 換品種：選暹羅貓，示範模式的麻糬就變成暹羅貓，紀錄寫誰換的 */
    @Test fun changingTheBreed() {
        setRepo(demo)
        show(afternoon) { PetScreen(demo.state.collectAsStateValue(), vm, back = {}, open = {}) }
        compose.onNodeWithContentDescription("改名字、換品種").performClick()
        compose.mainClock.advanceTimeBy(500)
        assertTrue(has("牠是哪一種貓"))
        compose.onNodeWithText("牠是哪一種貓").performScrollTo()
        capture("106_pet_edit")
        compose.onNodeWithText("暹羅貓").performScrollTo().performClick()
        compose.onNodeWithText("好了").performClick()
        idleUntil { demo.state.value.pet!!.pet!!.coat == "siamese" }
        assertEquals("coat", demo.state.value.pet!!.events.first().action)
        idleUntil { has("阿哲 把牠換成暹羅貓") }
    }

    /** 資料庫還沒有新的品種：鎖起來，點了說要更新，原本的 6 種照樣能選 */
    @Test fun newBreedsAreLockedOnAnOldDatabase() {
        show(afternoon) { PetScreen(state(p = null).copy(dbSchema = RemoteRepository.TEMP_SCHEMA), vm, back = {}, open = {}) }
        assertTrue(has("暹羅貓（未開放）"))
        assertTrue(has("尚未開放的品種要再執行一次 upgrade-v2.sql 才能選"))
        assertTrue(compose.onAllNodesWithText("三花貓").fetchSemanticsNodes().isNotEmpty())
        capture("107_pet_adopt_locked")
    }

    @Test fun outdatedDatabase() {
        show(afternoon) { PetScreen(state().copy(dbSchema = 6), vm, back = {}, open = {}) }
        assertTrue(has("資料庫還沒有小貓"))
        assertNull(compose.onAllNodesWithText("麻糬").fetchSemanticsNodes().firstOrNull())
    }

    @Config(qualifiers = "zh-rTW-w360dp-h2000dp-xhdpi", fontScale = 1.3f)
    @Test fun largeText() {
        show(afternoon) {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.padding(16.dp)) { HomePetCard(state(), vm, open = {}) }
                PetScreen(state(), vm, back = {}, open = {})
            }
        }
        compose.onNodeWithText("餵食").performClick()
        compose.mainClock.advanceTimeBy(500)
        capture("pet", large = true)
    }
}

@Composable
private fun <T> StateFlow<T>.collectAsStateValue(): T = collectAsState().value
