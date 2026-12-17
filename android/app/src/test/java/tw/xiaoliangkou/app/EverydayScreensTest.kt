package tw.xiaoliangkou.app

import android.Manifest
import android.content.Intent
import android.location.LocationManager
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.json.put
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.osmdroid.views.MapView
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import tw.xiaoliangkou.app.data.*
import tw.xiaoliangkou.app.service.Locator
import tw.xiaoliangkou.app.ui.components.BannerCard
import tw.xiaoliangkou.app.ui.AppViewModel
import tw.xiaoliangkou.app.ui.SheetSpec
import tw.xiaoliangkou.app.ui.LocalSheetDraft
import tw.xiaoliangkou.app.ui.SheetDraft
import tw.xiaoliangkou.app.ui.screens.*
import tw.xiaoliangkou.app.ui.theme.XlkTheme
import java.time.LocalDate

/** 小螢幕的實際操作，沒有定位權限、也不用連到地圖或天氣服務。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "zh-rTW-w360dp-h740dp-xhdpi")
class EverydayScreensTest {
    @get:Rule val compose = createComposeRule()
    private val scope = CoroutineScope(SupervisorJob())
    private val demo = DemoRepository(scope).also { it.running = false }
    private val s: AppState get() = demo.state.value
    private val vm by lazy { AppViewModel(RuntimeEnvironment.getApplication()) }
    @After fun done() = scope.cancel()

    // 只注入測試資料，避免把啟動模式寫入共用的 Android 設定。
    private fun attach(source: CoupleRepository) {
        compose.waitUntil(5000) { vm.prefs.value != null }
        @Suppress("UNCHECKED_CAST")
        val repo = vm.container.javaClass.getDeclaredField("_repo").apply { isAccessible = true }
            .get(vm.container) as MutableStateFlow<CoupleRepository?>
        (repo.value as? DemoRepository)?.running = false
        repo.value = source
    }
    private fun attachDemo(): DemoRepository = demo.also(::attach)

    private fun show(dark: Boolean = false, content: @Composable () -> Unit) {
        compose.setContent {
            XlkTheme(dark = dark) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { content() }
            }
        }
        compose.mainClock.advanceTimeBy(1500)
    }
    private fun capture(name: String) = compose.onRoot().captureRoboImage("build/screens/everyday_$name.png")
    private fun mapView(): MapView {
        val activity = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).single()
        fun find(v: View): MapView? = v as? MapView ?: (v as? ViewGroup)?.let { group ->
            (0 until group.childCount).firstNotNullOfOrNull { find(group.getChildAt(it)) }
        }
        return requireNotNull(find(activity.window.decorView))
    }

    private fun assertZoomOutsideMap() {
        val top = compose.onNodeWithTag("map").fetchSemanticsNode().boundsInRoot.top
        for (label in listOf("放大一級", "縮小一級")) {
            val button = compose.onNodeWithContentDescription(label)
                .assertIsDisplayed().assertHasClickAction().assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
            assertTrue("$label 會遮住地圖標記", button.fetchSemanticsNode().boundsInRoot.bottom <= top)
        }
    }

    @Test fun mapSelectionUsesDraggedCentreAndNeverDefaultCoordinates() {
        var opened: SheetSpec? = null
        show { MapScreen(s, vm, { opened = it }) { _, _ -> emptyList() } }
        val map = mapView()
        val before = map.mapCenter.latitude
        compose.onNodeWithContentDescription("顯示兩人位置").assertIsDisplayed()
        capture("map")
        compose.onNodeWithContentDescription("新增標點").performClick()
        compose.onNodeWithText("用這個位置").assertIsDisplayed()
        assertZoomOutsideMap()
        assertNull(opened)
        compose.onNodeWithTag("map").performTouchInput {
            swipe(Offset(width * 0.35f, height * 0.66f), Offset(width * 0.35f, height * 0.33f), 650)
        }
        compose.mainClock.advanceTimeBy(1800)
        capture("picker")
        compose.onNodeWithText("用這個位置").performClick()
        compose.waitForIdle()
        val pin = opened as SheetSpec.PlaceEdit
        assertNotEquals(before, pin.lat, 1e-5)
        assertEquals(map.mapCenter.latitude, pin.lat, 0.00005)
        assertEquals(map.mapCenter.longitude, pin.lng, 0.00005)
    }

    @Test fun onlyExplicitSearchCanFocusTheEditorAndMapControlsReleaseIt() {
        var remote = 0
        show { MapScreen(s, vm, {}) { _, _ -> remote++; emptyList() } }
        val text = compose.onNode(hasSetTextAction())
        val prompt = compose.onNodeWithContentDescription("搜尋地址、標點或座標")
        text.assertDoesNotExist()
        prompt.assertIsDisplayed().assertHasClickAction().assertHeightIsAtLeast(48.dp)
        prompt.performTouchInput { click(Offset(22.dp.toPx(), center.y)) }
        text.assertIsFocused().performTextInput("台北")
        compose.onNodeWithContentDescription("展開地圖").performClick()
        text.assertDoesNotExist()
        compose.onNodeWithText("台北").assertIsDisplayed()
        prompt.performClick()
        text.assertIsFocused().performTextInput("車站")
        compose.onNodeWithContentDescription("放大一級").performClick()
        text.assertDoesNotExist()
        compose.onNodeWithText("台北車站").assertIsDisplayed()
        prompt.performClick()
        compose.onNodeWithContentDescription("顯示兩人位置").performClick()
        text.assertDoesNotExist()
        compose.onNodeWithContentDescription("我的位置").performClick()
        text.assertDoesNotExist()
        compose.onNodeWithContentDescription("新增標點").performClick()
        compose.onNodeWithText("取消").performClick()
        text.assertDoesNotExist()
        assertEquals(0, remote)
    }

    @Test fun expandedAndSavedPlaceActions() {
        var opened: SheetSpec? = null
        var remote = 0
        val place = s.places.first()
        show(dark = true) { MapScreen(s, vm, { opened = it }) { _, _ -> remote++; emptyList() } }
        compose.onNodeWithContentDescription("展開地圖").performClick()
        compose.mainClock.advanceTimeBy(500)
        assertZoomOutsideMap()
        capture("expanded")
        compose.onNodeWithContentDescription("縮小地圖").performClick()
        compose.onNodeWithText(place.name).performScrollTo().performClick()
        compose.mainClock.advanceTimeBy(1200)
        compose.onNodeWithContentDescription("複製座標").assertIsDisplayed()
        capture("saved")
        compose.onNodeWithText("編輯標點").performClick()
        assertEquals(SheetSpec.PlaceEdit(place.id, place.lat, place.lng), opened)
        assertEquals(0, remote)
        compose.onNodeWithContentDescription("移動標點").performClick()
        compose.onNodeWithText("用這個位置").assertIsDisplayed()
        compose.onNodeWithTag("map").performTouchInput {
            swipe(Offset(width * 0.54f, height * 0.65f), Offset(width * 0.24f, height * 0.55f), 600)
        }
        compose.mainClock.advanceTimeBy(1200)
        compose.onNodeWithText("用這個位置").performClick()
        val change = opened as SheetSpec.PlaceEdit
        assertTrue(change.relocating)
        assertEquals(place.id, change.id)
        assertNotEquals(place.lng, change.lng, 1e-5)
    }

    @Test fun phonePermissionAndSystemSwitchDoNotEnableSharing() {
        val app = RuntimeEnvironment.getApplication()
        val manager = app.getSystemService(LocationManager::class.java)
        shadowOf(app).denyPermissions(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        assertEquals(Locator.Status.NO_PERMISSION, Locator.status(app))
        val real = s.copy(demo = false, mySharing = Sharing(s.myId!!),
            myLocation = LatLng(25.033, 121.543, 1500.0, java.time.Instant.now()))
        // 同一個測試程序可能剛跑完示範模式。用獨立資料來源走真正的 Android 權限分支。
        var reports = 0
        val phone = object : CoupleRepository by demo {
            override val state = MutableStateFlow(real)
            override suspend fun reportLocation(lat: Double, lng: Double, accuracy: Float?, speed: Float?, recordedAt: java.time.Instant?) {
                reports++
            }
        }
        attach(phone)
        assertNull(vm.demo)
        show { MapScreen(real, vm, {}) { _, _ -> emptyList() } }
        capture("no_permission")
        compose.onNodeWithText("允許定位").assertExists()
        compose.onNodeWithText("未分享位置").assertExists()
        fun switch(enabled: Boolean) {
            compose.runOnIdle {
                shadowOf(app).grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)
                shadowOf(manager).setLocationEnabled(enabled)
                app.sendBroadcast(Intent(LocationManager.MODE_CHANGED_ACTION))
            }
            compose.mainClock.advanceTimeBy(500)
            assertEquals(if (enabled) Locator.Status.OK else Locator.Status.OFF, Locator.status(app))
        }
        switch(false)
        compose.onNodeWithText("開啟定位").assertExists()
        switch(true)
        compose.onNodeWithText("概略位置", substring = true).assertExists()
        compose.onNodeWithText("未分享位置").assertExists()
        switch(false)
        compose.onNodeWithText("概略位置", substring = true).assertDoesNotExist()
        compose.onNodeWithText("手機定位已關閉").assertExists()
        assertFalse(phone.state.value.mySharing!!.shareLocation)
        assertEquals(0, reports)
    }

    @Test @Config(qualifiers = "zh-rTW-w320dp-h640dp-xhdpi", fontScale = 1.75f)
    fun narrowMapKeepsAllActionsLegibleAndAccessible() {
        val state = s
        val place = s.places.first()
        var opened: SheetSpec? = null
        var privacy = false
        show(dark = true) {
            MapScreen(state, vm, { opened = it }, initialPlace = place.name, initialPlaceId = place.id,
                onSharing = { privacy = true }, backToDate = {})
        }
        for (label in listOf("複製", "導航", "移動", "約會", "編輯")) {
            compose.onNodeWithText(label).assertIsDisplayed().assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        }
        capture("narrow_pin")
        compose.onNodeWithContentDescription("展開地圖").performClick()
        compose.mainClock.advanceTimeBy(500)
        assertZoomOutsideMap()
        compose.onNodeWithContentDescription("管理位置分享", substring = true).assertIsDisplayed()
        compose.onNodeWithContentDescription("縮小地圖").performClick()
        compose.onNodeWithContentDescription("編輯標點").performClick()
        assertEquals(place.id, (opened as SheetSpec.PlaceEdit).id)
        compose.onNodeWithContentDescription("在這裡約會").performClick()
        assertEquals(place.id, (opened as SheetSpec.EventEdit).initialPlaceId)
        compose.onNodeWithContentDescription("管理位置分享", substring = true).performClick()
        assertTrue(privacy)
        compose.onNodeWithContentDescription("關閉標記").performClick()
        compose.onNodeWithText("找找看").performScrollTo().assertIsDisplayed()
        capture("narrow_partner")
    }

    @Test fun closingAnIncomingBannerDoesNotNavigate() {
        var opened = false
        var dismissed = false
        show { BannerCard(true, "📍", "已抵達約會地點", "小雨公司", onDismiss = { dismissed = true }) { opened = true } }
        compose.onNodeWithContentDescription("關閉通知").performTouchInput { click() }
        compose.waitForIdle()
        assertTrue(dismissed)
        assertFalse(opened)
    }

    @Test fun activeSharingExplainsMissingPhoneAccessWithoutChangingIt() {
        val app = RuntimeEnvironment.getApplication()
        shadowOf(app).denyPermissions(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        val real = s.copy(demo = false, mySharing = Sharing(s.myId!!, shareLocation = true))
        var opened = false
        show { PrivacyScreen(real, vm, permissions = { opened = true }) {} }
        compose.onNodeWithText("查看定位權限").performClick()
        assertTrue(opened)
        assertEquals(Locator.Status.NO_PERMISSION, Locator.status(app))
        capture("sharing")
        compose.runOnIdle {
            shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            shadowOf(app.getSystemService(LocationManager::class.java)).setLocationEnabled(true)
            app.sendBroadcast(Intent(LocationManager.MODE_CHANGED_ACTION))
        }
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText("查看定位權限").assertDoesNotExist()
    }

    @Test fun selectedCoordinatesSurviveRecreationWithoutASecondLookup() {
        val restoration = StateRestorationTester(compose)
        var requests = 0
        val finder = PlaceSearcher { text, _ ->
            requests++
            listOf(PlaceHit(text, "信義區", 25.033, 121.565))
        }
        restoration.setContent {
            XlkTheme(dark = false) { MapScreen(s, vm, {}, searcher = finder) }
        }
        compose.onNodeWithContentDescription("搜尋地址、標點或座標").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("空中花園")
        compose.onNode(hasSetTextAction()).performImeAction()
        compose.onNodeWithContentDescription("關閉標記").assertExists()
        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("空中花園").assertExists()
        compose.onNodeWithContentDescription("複製座標").assertExists()
        assertEquals(1, requests)
        compose.onNodeWithContentDescription("關閉標記").performClick()
        compose.onNodeWithContentDescription("搜尋地址、標點或座標").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("還沒送出的地址")
        restoration.emulateSavedInstanceStateRestore()
        compose.onNode(hasSetTextAction()).assertDoesNotExist()
        compose.onNodeWithText("還沒送出的地址").assertIsDisplayed()
        compose.onNodeWithContentDescription("搜尋地址、標點或座標").performClick()
        compose.onNode(hasSetTextAction()).assertIsFocused().assertTextContains("還沒送出的地址")
        assertEquals(1, requests)
    }

    @Test fun lostPrivatePinNeverSendsItsNameToAddressService() {
        var handled = false
        var calls = 0
        show {
            MapScreen(s, vm, {}, initialPlace = "家裡的秘密", initialPlaceId = "removed",
                onPlaceHandled = { handled = true }) { _, _ -> calls++; emptyList() }
        }
        assertTrue(handled)
        assertEquals(0, calls)
    }

    @Test fun calendarFreeTextStaysOnDeviceUntilExplicitSearch() {
        var sent = false
        show {
            MapScreen(s, vm, {}, initialPlace = "舊約會的私人名稱") { _, _ -> sent = true; emptyList() }
        }
        compose.onNodeWithText("找不到對應的標點", substring = true).assertExists()
        assertFalse(sent)
        compose.onNodeWithText("搜尋").performClick()
        compose.waitForIdle()
        assertTrue(sent)
    }

    @Test fun savedPointReturnsItsOwnIdEvenWhenThereAreDuplicateNames() {
        val repo = attachDemo()
        val original = repo.state.value.places.first()
        var saved: String? = null
        var closed = false
        show {
            Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                PlaceSheet(s, vm, null, 25.03, 121.54, original.name,
                    onSaved = { saved = it }, close = { closed = true })
            }
        }
        compose.onNodeWithText("儲存").performScrollTo().performClick()
        compose.waitUntil(5000) { closed }
        val pin = repo.state.value.places.single { it.id == saved }
        assertNotEquals(original.id, pin.id)
        assertEquals(original.name, pin.name)
        assertEquals(25.03, pin.lat, 1e-6)
    }

    @Test fun offlineStreetLayerPreservesRealCoordinatesAndDoesNotDownloadTiles() {
        val real = s.copy(demo = false)
        val camera = MapCamera()
        show {
            OsmMap(real, real.currentPosition, camera, null, null, online = false, fallback = true,
                showScale = true, onTouch = {}, onTap = {}, onPlace = {}, onLongPress = { _, _ -> })
        }
        compose.waitUntil(8_000) { compose.runOnIdle {
            mapView().overlayManager.tilesOverlay.loadingBackgroundColor == android.graphics.Color.TRANSPARENT
        } }
        compose.runOnIdle {
            val view = mapView()
            assertFalse(view.useDataConnection())
            assertTrue(DemoMap.covers(view.projection))
            assertTrue(camera.center!!.lat in 25.0..25.1)
            // 驗證底圖本身也有畫出來，只有文字、頭像或範圍圈不算載入成功。
            val bitmap = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
            try {
                view.draw(android.graphics.Canvas(bitmap))
                var pavement = 0
                var road = 0
                for (x in 0 until bitmap.width step 5) for (y in 0 until bitmap.height step 5) {
                    when (bitmap.getPixel(x, y)) {
                        0xFFF3EEE6.toInt() -> pavement++
                        0xFFFFFDFA.toInt(), 0xFFFFFFFF.toInt(), 0xFFFFE7C2.toInt(), 0xFFFFDAA2.toInt() -> road++
                    }
                }
                assertTrue("底圖像素 $pavement，街道像素 $road", pavement > 200 && road > 150)
            } finally {
                bitmap.recycle()
            }
        }
        capture("offline")
    }

    @Test fun coordinateOrSavedLocationOpensLocallyFromCalendar() {
        val place = s.places.last()
        var sent = false
        var handled = false
        show {
            MapScreen(s, vm, {}, initialPlace = place.name, onPlaceHandled = { handled = true }) { _, _ -> sent = true; emptyList() }
        }
        assertTrue(handled)
        compose.onNodeWithText("編輯標點").assertIsDisplayed()
        compose.onNodeWithContentDescription("關閉標記").performClick()
        compose.onNodeWithContentDescription("搜尋地址、標點或座標").performClick()
        val field = compose.onNode(hasSetTextAction())
        field.performTextInput("25.0340，121.5643")
        field.performImeAction()
        compose.mainClock.advanceTimeBy(1000)
        compose.onNodeWithText("座標位置").assertIsDisplayed()
        assertFalse(sent)
    }

    @Test @Config(qualifiers = "zh-rTW-w390dp-h844dp-xhdpi")
    fun returningFromADatePinOpensTheChosenDayInsteadOfAnotherMap() {
        val repo = attachDemo()
        vm.container.weather = FakeWeather()
        val pin = s.places.first()
        val time = LocalDate.now().atTime(17, 30).atZone(java.time.ZoneId.systemDefault()).toInstant()
        kotlinx.coroutines.runBlocking {
            repo.saveEvent("today", kotlinx.serialization.json.buildJsonObject {
                put("title", "一起散步")
                put("startsAt", time.toString())
                put("placeId", pin.id)
                put("locationText", pin.name)
            })
        }
        show { tw.xiaoliangkou.app.ui.XlkRoot(vm, null) {} }
        compose.waitUntil(10_000) { vm.prefs.value != null && vm.state.value.loaded }
        compose.mainClock.advanceTimeBy(1800)
        fun tap(text: String) {
            compose.onAllNodes(hasText(text) and hasClickAction()).onFirst().performClick()
            compose.mainClock.advanceTimeBy(1000)
        }
        fun openMap() {
            compose.onAllNodesWithContentDescription("在地圖查看${pin.name}").onFirst().performClick()
            compose.mainClock.advanceTimeBy(1000)
        }
        fun onCalendar() {
            compose.onAllNodes(hasText("日曆") and hasClickAction()).onFirst().assertIsSelected()
            compose.onAllNodesWithText("看夜景").onFirst().assertExists()
        }
        tap("日曆")
        openMap()
        compose.onNodeWithContentDescription("在這裡約會").performClick()
        compose.mainClock.advanceTimeBy(1000)
        compose.onNode(hasText(pin.name) and hasSetTextAction()).assertExists()
        tap("看夜景")
        compose.onNodeWithText("送出邀請").performScrollTo().performClick()
        compose.waitUntil(5000) { repo.state.value.events.any { it.title == "看夜景" && it.placeId == pin.id } }
        compose.mainClock.advanceTimeBy(1500)
        onCalendar()
        openMap()
        tap("帳本")
        tap("日曆")
        onCalendar()
    }

    @Test fun calendarTitleOpensAndDismissesDatePicker() {
        show { CalendarScreen(s, vm, {}) }
        compose.onNodeWithContentDescription("跳到指定日期").performClick()
        compose.onNodeWithText("確定").assertIsDisplayed()
        compose.onNodeWithText("取消").performClick()
        compose.onNodeWithText("確定").assertDoesNotExist()
        compose.onNodeWithText("回今天").assertDoesNotExist()
    }

    @Test fun changingMonthsClampsTheDayAndRestoresThePreferredDay() {
        val jan = LocalDate.of(2027, 1, 31)
        var date: LocalDate? = null
        show { CalendarScreen(s, vm, { date = (it as SheetSpec.EventEdit).date }, jan) }
        fun move(label: String, expected: LocalDate) {
            compose.onNodeWithContentDescription(label).performClick()
            compose.mainClock.advanceTimeBy(700)
            compose.onNode(hasText("約會") and hasClickAction()).performClick()
            assertEquals(expected, date)
        }
        move("下個月", jan.plusMonths(1))
        move("下個月", jan.plusMonths(2))
        compose.onNodeWithText("回今天").performClick()
        compose.onNode(hasText("約會") and hasClickAction()).performClick()
        assertEquals(LocalDate.now(), date)
    }

    @Test @Config(qualifiers = "zh-rTW-w380dp-h1250dp-xhdpi")
    fun calendarMapControlDoesNotOpenEditSheet() {
        val event = s.events.first { it.locationText != null && it.localDate < LocalDate.now() }
        var address: String? = null
        var edited = false
        show { CalendarScreen(s, vm, { edited = true }, event.localDate, onMap = { text, _ -> address = text }) }
        val link = compose.onNodeWithContentDescription("在地圖查看" + event.locationText)
        link.performScrollTo().performClick()
        assertEquals(event.locationText, address)
        assertFalse(edited)
        capture("date")
    }

    @Test fun eventPinUsesTheSavedIdAfterRenamingAndCanPlanAnotherDate() {
        val place = s.places.first().copy(name = "花園餐廳")
        val copy = place.copy(id = "dupe", lng = place.lng + 0.1)
        val state = s.copy(places = listOf(copy, place))
        var spec: SheetSpec? = null
        var remote = false
        show {
            MapScreen(state, vm, { spec = it }, initialPlace = "舊名稱", initialPlaceId = place.id) { _, _ ->
                remote = true
                emptyList()
            }
        }
        compose.onNodeWithContentDescription("在這裡約會").performClick()
        val edit = spec as SheetSpec.EventEdit
        assertNull(edit.id)
        assertEquals(place.name, edit.initialPlace)
        assertEquals(place.id, edit.initialPlaceId)
        assertFalse(remote)
    }

    @Test fun newDateStartsAtThePinAndGuardsUnsavedChanges() {
        val repo = attachDemo()
        val day = LocalDate.now().plusDays(4)
        val place = repo.state.value.places.first()
        val draft = SheetDraft()
        var saved: LocalDate? = null
        var closed = false
        show {
            CompositionLocalProvider(LocalSheetDraft provides draft) {
                Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    EventSheet(repo.state.collectAsState().value, vm, null, day, place.name, place.id,
                        onSaved = { saved = it }, close = { closed = true })
                }
            }
        }
        assertFalse(draft.dirty)
        compose.onNode(hasText(place.name) and hasSetTextAction()).assertExists()
        compose.onNodeWithText("看電影").performClick()
        compose.waitForIdle()
        assertTrue(draft.dirty)
        compose.onNodeWithText("送出邀請").performScrollTo().performClick()
        compose.waitUntil(5_000) { closed }
        val event = repo.state.value.events.single { it.localDate == day && it.placeId == place.id }
        assertEquals(day, saved)
        assertEquals(place.name, event.locationText)
        assertEquals("看電影", event.title)
        assertEquals("新地點", s.copy(places = listOf(place.copy(name = "新地點"))).eventLocation(event))
        assertEquals(place.name, s.copy(places = emptyList()).eventLocation(event))
    }

    @Test fun ledgerSearchAndSwitchPreserveIndependentFilters() {
        show { MoneyScreen(s, vm) {} }
        compose.onNodeWithText("篩選").performClick()
        compose.onNodeWithText("近 7 天").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("UNIQLO")
        capture("filters")
        compose.onNodeWithText("查看結果").performScrollTo().performClick()
        compose.mainClock.advanceTimeBy(1200)
        compose.onNodeWithText("UNIQLO 微風南山店").assertExists()
        compose.onNodeWithText("鼎泰豐 101 店").assertDoesNotExist()
        capture("ledger")
        compose.onNodeWithText("我的帳本").performClick()
        compose.onNodeWithText("清除篩選").assertDoesNotExist()
        compose.onNodeWithText("小雨 的帳本").performClick()
        compose.onNodeWithText("清除篩選").performClick()
        compose.onNodeWithText("篩選").assertExists()
    }

    @Test @Config(qualifiers = "zh-rTW-w360dp-h1200dp-xhdpi")
    fun placeRadiusShortcutsAndDeleteConfirmation() {
        val p = s.places.first()
        show { PlaceSheet(s, vm, p.id, p.lat, p.lng) {} }
        compose.onNodeWithContentDescription("健身房").performClick().assertIsSelected()
        compose.onNodeWithText("300m").performClick()
        compose.onNodeWithText("範圍半徑 300 公尺").assertExists()
        capture("place")
        compose.onNodeWithText("刪除標點").performClick()
        compose.onNodeWithText("確認刪除").assertExists()
        compose.onNodeWithText("取消").performClick()
        compose.onNodeWithText("確認刪除").assertDoesNotExist()
    }
}
