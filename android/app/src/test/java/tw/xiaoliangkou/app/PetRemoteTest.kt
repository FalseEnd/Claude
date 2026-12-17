package tw.xiaoliangkou.app

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.put
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import tw.xiaoliangkou.app.core.Pet
import tw.xiaoliangkou.app.data.Api
import tw.xiaoliangkou.app.data.AppException
import tw.xiaoliangkou.app.data.Errors
import tw.xiaoliangkou.app.data.PetResult
import tw.xiaoliangkou.app.data.RealtimeClient
import tw.xiaoliangkou.app.data.RemoteRepository
import tw.xiaoliangkou.app.data.Session
import tw.xiaoliangkou.app.data.SessionManager
import tw.xiaoliangkou.app.data.SupabaseClient
import java.net.InetAddress
import java.net.ServerSocket
import java.net.SocketException
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap

/**
 * 一起養的小貓（Supabase 模式）：載入、照顧、被規則擋下來時重新載入、舊的資料庫（schema 6 以前）先提醒更新。
 * 用假的 Supabase
 */
class PetRemoteTest {
    private class Req(val method: String, val path: String, val body: ByteArray) {
        val json: JsonObject get() = Api.json.parseToJsonElement(body.decodeToString().ifEmpty { "{}" }).jsonObject
    }
    private class Res(val status: Int, val body: ByteArray, val type: String = "application/json")

    /** 極簡 HTTP 伺服器：照「方法 路徑」找 handler，找不到就回 PGRST202（舊的資料庫沒有這個函式） */
    private val routes = ConcurrentHashMap<String, (Req) -> Res>()
    private val seen: MutableList<Req> = Collections.synchronizedList(mutableListOf())
    private val server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    private val base = "http://127.0.0.1:${server.localPort}"
    private val serverThread = Thread {
        while (!server.isClosed) {
            val sock = try { server.accept() } catch (e: SocketException) { break }
            sock.use {
                val input = it.getInputStream().buffered()
                fun line() = generateSequence { input.read().takeIf { b -> b >= 0 } }.takeWhile { b -> b != '\n'.code }
                    .map { b -> b.toByte() }.toList().toByteArray().decodeToString().trimEnd('\r')
                val (method, target) = line().split(' ').let { p -> p.getOrElse(0) { "GET" } to p.getOrElse(1) { "/" } }
                val headers = generateSequence { line().takeIf { l -> l.isNotEmpty() } }
                    .associate { l -> l.substringBefore(':').trim().lowercase() to l.substringAfter(':').trim() }
                val body = ByteArray(headers["content-length"]?.toInt() ?: 0).also { b -> var n = 0; while (n < b.size) n += input.read(b, n, b.size - n) }
                val req = Req(method, target.substringBefore('?'), body)
                seen += req
                val res = routes["$method ${req.path}"]?.invoke(req)
                    ?: Res(404, """{"code":"PGRST202","message":"Could not find the function public.${req.path.substringAfterLast('/')} without parameters in the schema cache"}""".toByteArray())
                it.getOutputStream().apply {
                    write("HTTP/1.1 ${res.status} X\r\nContent-Type: ${res.type}\r\nContent-Length: ${res.body.size}\r\nConnection: close\r\n\r\n".toByteArray())
                    write(res.body)
                    flush()
                }
            }
        }
    }.also { it.isDaemon = true; it.start() }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val realtime = RealtimeClient(scope)

    @After fun tearDown() { scope.cancel(); server.close() }

    private fun rpc(name: String, status: Int = 200, body: (Req) -> String) { routes["POST /rest/v1/rpc/$name"] = { r -> Res(status, body(r).toByteArray()) } }
    private fun calls(name: String) = seen.toList().filter { it.path == "/rest/v1/rpc/$name" }

    private fun me(giphyKey: String? = null) =
        """{"user":{"id":"u-1","displayName":"阿哲"},"couple":{"id":"c-1","togetherSince":"2025-05-20"${giphyKey?.let { ",\"giphyKey\":\"$it\"" }.orEmpty()}},""" +
            """"partner":{"id":"u-2","displayName":"小雨"},"partnerOnline":false}"""

    /** 開 App：資料庫是 [schema] 版（null＝還沒有 schema 的 v1） */
    private suspend fun repo(schema: Int?, comforts: String = "[]", prefs: String = "{}"): RemoteRepository {
        rpc("app_me") { me() }
        rpc("app_health") { if (schema == null) """{"ok":true}""" else """{"ok":true,"schema":$schema}""" }
        rpc("app_moods") { "[]" }
        rpc("app_comforts") { comforts }
        for (f in listOf("app_notes", "app_memos", "app_day_entries", "app_places", "app_expenses", "app_partner_expenses", "app_anniversaries", "app_events", "app_history")) rpc(f) { "[]" }
        rpc("app_notification_prefs") { prefs }
        rpc("app_cycle") { "{}" }
        rpc("app_partner_status") { "{}" }
        val session = SessionManager(base, "sb_publishable_test", Session("a-1", "r-1", System.currentTimeMillis() / 1000 + 3600, "u-1", "azhe@example.com"))
        val r = RemoteRepository(SupabaseClient(base, "sb_publishable_test", session).api, realtime, scope) {}
        r.refreshAll()
        settle()
        return r
    }

    /** 等到沒有請求進來（建立時 init 也會自己跑一次 refreshAll） */
    private suspend fun settle() {
        var n = -1
        while (n != seen.size) { n = seen.size; delay(250) }
    }

    private suspend fun fails(code: String, block: suspend () -> Unit): AppException {
        try {
            block()
        } catch (e: AppException) {
            assertEquals(e.message, code, e.code)
            return e
        }
        throw AssertionError("應該要失敗：$code")
    }

    private val pet = """{"name":"麻糬","coat":"orange","fullness":66.5,"happiness":72,"cleanliness":61,"xp":168,"streak":12,""" +
        """"lastFedOn":"2026-10-28","bonusOn":null,"adoptedBy":"u-2","adoptedAt":"2026-10-17T12:00:00+00:00","updatedAt":"2026-10-28T02:00:00+00:00"}"""
    private val events = """[{"id":3,"userId":"u-2","action":"feed","item":"can","xp":12,"createdAt":"2026-10-28T02:00:00+00:00"}]"""
    private fun payload(p: String? = pet, result: String? = null) =
        """{"pet":${p ?: "null"},"today":{"feeds":1,"plays":0,"pets":2,"treats":0},"events":$events${result?.let { ",\"result\":$it" }.orEmpty()}}"""

    @Test fun loadsAndCaresForTheCat() = runBlocking<Unit> {
        rpc("app_pet") { payload() }
        rpc("app_pet_action") { payload(pet.replace("\"xp\":168", "\"xp\":200"), """{"xp":32,"bonus":true,"streakBonus":false,"grewTo":null}""") }
        val r = repo(RemoteRepository.PET_SCHEMA)
        val s = r.state.value
        assertTrue(s.petReady)
        assertFalse(s.petOutdated)
        val p = s.pet!!.pet!!
        assertEquals("麻糬", p.name)
        assertEquals(66.5, p.fullness, 0.0)
        assertEquals(2, s.pet!!.today.pets)
        assertEquals("can", s.pet!!.events.single().item)
        assertEquals(12, p.state().streak)

        val res = r.petAction("play", "laser")
        assertEquals(PetResult(32, bonus = true), res)
        assertEquals("""{"action":"play","item":"laser"}""", calls("app_pet_action").last().json.toString())
        assertEquals(200, r.state.value.pet!!.pet!!.xp)
        assertNull("回傳的 result 不放進 state", r.state.value.pet!!.result)
        r.petAction("pet", null)
        assertEquals("""{"action":"pet"}""", calls("app_pet_action").last().json.toString())
    }

    @Test fun refusalsReloadTheCat() = runBlocking<Unit> {
        rpc("app_pet") { payload() }
        rpc("app_pet_action", 400) { """{"code":"P0001","message":"pet_full","details":"牠吃不下了，晚點再餵","hint":null}""" }
        val r = repo(RemoteRepository.PET_SCHEMA)
        val before = calls("app_pet").size
        val e = fails("pet_full") { r.petAction("feed", "can") }
        assertEquals("牠吃不下了，晚點再餵", e.message)
        // 可能是對方剛餵過：重新載入
        assertEquals(before + 1, calls("app_pet").size)
    }

    @Test fun adoptingAndRenaming() = runBlocking<Unit> {
        rpc("app_pet") { payload(null) }
        rpc("app_adopt_pet") { payload(pet.replace("麻糬", "湯圓")) }
        rpc("app_rename_pet") { payload(pet.replace("麻糬", "大湯圓")) }
        rpc("app_update_pet") { payload(pet.replace("麻糬", "大湯圓").replace("\"coat\":\"orange\"", "\"coat\":\"siamese\"")) }
        val r = repo(RemoteRepository.CATS_SCHEMA)
        assertNull("還沒領養", r.state.value.pet!!.pet)
        fails("invalid_input") { r.adoptPet("一二三四五六七八九十一二三", "orange") }
        fails("invalid_input") { r.adoptPet("   ", "orange") }
        assertTrue("名字不對不用問資料庫", calls("app_adopt_pet").isEmpty())
        r.adoptPet(" 湯圓 ", "white")
        assertEquals("""{"name":"湯圓","coat":"white"}""", calls("app_adopt_pet").single().json.toString())
        assertEquals("湯圓", r.state.value.pet!!.pet!!.name)
        // 只改名字：schema 7 就有的 app_rename_pet
        r.editPet("大湯圓", r.state.value.pet!!.pet!!.coat)
        assertEquals("""{"name":"大湯圓"}""", calls("app_rename_pet").single().json.toString())
        assertEquals("大湯圓", r.state.value.pet!!.pet!!.name)
        // 換品種：app_update_pet
        r.editPet("大湯圓", "siamese")
        assertEquals("""{"name":"大湯圓","coat":"siamese"}""", calls("app_update_pet").single().json.toString())
        assertEquals("siamese", r.state.value.pet!!.pet!!.coat)
    }

    @Test fun partnerAdoptedFirst() = runBlocking<Unit> {
        rpc("app_pet") { payload(null) }
        rpc("app_adopt_pet", 400) { """{"code":"P0001","message":"pet_exists","details":"你們已經有一隻貓咪了","hint":null}""" }
        val r = repo(RemoteRepository.PET_SCHEMA)
        rpc("app_pet") { payload() }
        assertEquals("你們已經有一隻貓咪了", fails("pet_exists") { r.adoptPet("湯圓", "white") }.message)
        assertEquals("顯示對方領養的那隻", "麻糬", r.state.value.pet!!.pet!!.name)
    }

    /** 跑過舊的 upgrade-v2.sql（schema 6）：其他功能照常，小貓要再更新一次資料庫 */
    @Test fun oldDatabaseHasNoCat() = runBlocking<Unit> {
        val r = repo(RemoteRepository.MOODS_SCHEMA, prefs = """{"comfort":true,"memo":true}""")
        val asked = calls("app_pet").size
        r.refreshAll()
        assertEquals("知道版本之後就不問了", asked, calls("app_pet").size)
        val s = r.state.value
        assertFalse(s.schemaOutdated)
        assertTrue(s.petOutdated)
        assertFalse(s.petReady)
        assertNull(s.pet)
        fails(Errors.PET_OUTDATED_CODE) { r.petAction("feed", "can") }
        fails(Errors.PET_OUTDATED_CODE) { r.adoptPet("湯圓", "white") }
        assertTrue(calls("app_pet_action").isEmpty())
        // 通知設定裡的「小貓」：資料庫不認得，說要更新（不是整個資料庫要更新）
        rpc("app_set_notification_prefs") { """{"ok":true}""" }
        fails(Errors.PET_OUTDATED_CODE) { r.setNotifPref("pet", false) }
        assertFalse(r.state.value.schemaOutdated)
    }

    /** 跑過 0.3.0 的 upgrade-v2.sql（schema 8）：原本的 6 種照樣能選，新的品種先擋下來 */
    @Test fun newBreedsNeedTheUpgrade() = runBlocking<Unit> {
        rpc("app_pet") { payload(null) }
        rpc("app_adopt_pet") { payload(pet.replace("\"coat\":\"orange\"", "\"coat\":\"black\"")) }
        val r = repo(RemoteRepository.TEMP_SCHEMA)
        assertTrue(r.state.value.catsOutdated)
        assertTrue(r.state.value.canPickCoat(Pet.coat("calico")))
        assertFalse(r.state.value.canPickCoat(Pet.coat("ragdoll")))
        fails(Errors.CATS_OUTDATED_CODE) { r.adoptPet("湯圓", "ragdoll") }
        assertTrue(calls("app_adopt_pet").isEmpty())
        r.adoptPet("湯圓", "black")
        fails(Errors.CATS_OUTDATED_CODE) { r.editPet("湯圓", "siamese") }
        assertTrue(calls("app_update_pet").isEmpty())
    }

    /** 還不知道資料庫的版本就選了新的品種，被舊的資料庫擋下來：記下來是舊的，說要更新 */
    @Test fun oldDatabaseRejectsANewBreed() = runBlocking<Unit> {
        rpc("app_pet") { payload(null) }
        rpc("app_adopt_pet", 400) { """{"code":"P0001","message":"invalid_input","details":null,"hint":null}""" }
        val r = repo(RemoteRepository.CATS_SCHEMA)
        val e = fails(Errors.CATS_OUTDATED_CODE) { r.adoptPet("湯圓", "tabby") }
        assertEquals(Errors.CATS_OUTDATED, e.message)
        assertEquals(RemoteRepository.CATS_SCHEMA - 1, r.state.value.dbSchema)
        assertEquals(Errors.CATS_OUTDATED_CODE, Errors.from(404, """{"code":"PGRST202","message":"Could not find the function public.app_update_pet(jsonb) in the schema cache"}""").code)
    }

    private val dog = """{"name":"柴臘","coat":"shiba","coat2":"dachshund","species":"dog","fullness":52,"happiness":64,"cleanliness":80,"xp":64,""" +
        """"streak":5,"lastFedOn":"2026-11-29","bonusOn":null,"adoptedBy":"u-1","adoptedAt":"2026-11-25T10:00:00+00:00","updatedAt":"2026-11-30T02:00:00+00:00"}"""
    private fun dogPayload(p: String? = dog, result: String? = null) =
        """{"pet":${p ?: "null"},"species":"dog","today":{"feeds":0,"plays":0,"pets":0,"treats":0},"events":[]${result?.let { ",\"result\":$it" }.orEmpty()}}"""

    /** schema 10：貓和狗一次載入；照顧、領養、換品種都帶 species */
    @Test fun loadsAndCaresForTheDog() = runBlocking<Unit> {
        rpc("app_pets") { """{"cat":${payload()},"dog":${dogPayload(null)}}""" }
        rpc("app_adopt_pet") { dogPayload() }
        rpc("app_pet_action") { dogPayload(dog.replace("\"xp\":64", "\"xp\":72"), """{"xp":8,"bonus":false,"streakBonus":false,"grewTo":null}""") }
        rpc("app_update_pet") { dogPayload(dog.replace("\"coat2\":\"dachshund\"", "\"coat2\":null")) }
        rpc("app_calories") { """{"items":[],"goals":[]}""" }
        val r = repo(RemoteRepository.DOGS_SCHEMA)
        assertTrue(r.state.value.dogsReady)
        assertTrue(calls("app_pet").isEmpty())
        assertEquals("麻糬", r.state.value.pet!!.pet!!.name)
        assertNull("還沒養狗", r.state.value.dog!!.pet)
        fails("invalid_input") { r.adoptPet("柴臘", "shiba", Pet.Species.DOG, "shiba") }
        r.adoptPet("柴臘", "shiba", Pet.Species.DOG, "dachshund")
        assertEquals("""{"species":"dog","name":"柴臘","coat":"shiba","coat2":"dachshund"}""", calls("app_adopt_pet").single().json.toString())
        assertEquals("柴犬 × 臘腸犬", r.state.value.dog!!.pet!!.kindLabel)
        assertEquals("小貓還在", "麻糬", r.state.value.pet!!.pet!!.name)
        assertEquals(8, r.petAction("play", "walk", Pet.Species.DOG).xp)
        assertEquals("""{"species":"dog","action":"play","item":"walk"}""", calls("app_pet_action").last().json.toString())
        assertEquals(72, r.state.value.dog!!.pet!!.xp)
        // 換回純種：coat2 送 null
        r.editPet("柴臘", "shiba", Pet.Species.DOG, null)
        assertEquals("""{"species":"dog","name":"柴臘","coat":"shiba","coat2":null}""", calls("app_update_pet").single().json.toString())
        assertNull(r.state.value.dog!!.pet!!.coat2)
        assertEquals("pet/dog", RemoteRepository.routeFor("pet", kotlinx.serialization.json.buildJsonObject { put("species", "dog") }))
        assertEquals("pet", RemoteRepository.routeFor("pet", kotlinx.serialization.json.buildJsonObject { put("species", "cat") }))
    }

    /** 資料庫說是 schema 9（還沒有狗狗）：只載入小貓，狗狗和卡路里都先擋下來，不會被舊的資料庫當成小貓 */
    @Test fun dogsNeedTheUpgrade() = runBlocking<Unit> {
        rpc("app_pet") { payload() }
        rpc("app_pet_action") { payload() }
        val r = repo(RemoteRepository.CATS_SCHEMA)
        assertTrue(r.state.value.newFeaturesOutdated)
        assertFalse(r.state.value.dogsReady)
        // 讀到舊版就直接走小貓的 API，不必先等一次找不到 app_pets 的錯誤。
        assertTrue(calls("app_pets").isEmpty())
        r.refreshAll()
        settle()
        assertTrue(calls("app_pets").isEmpty())
        assertNull(r.state.value.dog)
        fails(Errors.NEW_OUTDATED_CODE) { r.petAction("pet", null, Pet.Species.DOG) }
        fails(Errors.NEW_OUTDATED_CODE) { r.adoptPet("柴臘", "shiba", Pet.Species.DOG) }
        assertTrue(calls("app_pet_action").isEmpty())
        fails(Errors.NEW_OUTDATED_CODE) { r.addCalorie(java.time.LocalDate.of(2026, 11, 30), "lunch", "便當", 700) }
        r.loadCalories(java.time.LocalDate.of(2026, 11, 1), java.time.LocalDate.of(2026, 11, 30))
        assertTrue(calls("app_calories").isEmpty())
    }

    /** 版本說是 10，可是 app_pets 找不到（只跑了一半之類的）：退回只載入小貓，記下資料庫還是舊的 */
    @Test fun missingDogFunctionFallsBack() = runBlocking<Unit> {
        rpc("app_pet") { payload() }
        val r = repo(RemoteRepository.DOGS_SCHEMA)
        assertEquals("麻糬", r.state.value.pet!!.pet!!.name)
        assertNull(r.state.value.dog)
        assertEquals(RemoteRepository.DOGS_SCHEMA - 1, r.state.value.dbSchema)
        assertEquals(Errors.NEW_OUTDATED_CODE, Errors.from(404, """{"code":"PGRST202","message":"Could not find the function public.app_add_calorie(jsonb) in the schema cache"}""").code)
        assertEquals("你們已經有一隻狗狗了", Errors.from(400, """{"code":"P0001","message":"pet_exists","details":"你們已經有一隻狗狗了","hint":null}""").message)
    }

    @Test fun sameRefreshChecksTheActualDogFunctionAfterAnUpgrade() = runBlocking<Unit> {
        rpc("app_pet") { payload() }
        val r = repo(RemoteRepository.CATS_SCHEMA)
        assertTrue(calls("app_pets").isEmpty())

        // 版本先更新、函式還沒裝好。每次都應先確認版本，再判斷是否只能使用小貓。
        rpc("app_health") { """{"ok":true,"schema":${RemoteRepository.DOGS_SCHEMA}}""" }
        repeat(3) { i ->
            r.refreshAll()
            assertEquals(i + 1, calls("app_pets").size)
            assertFalse(r.state.value.dogsReady)
            assertEquals("麻糬", r.state.value.pet!!.pet!!.name)
            assertNull(r.state.value.dog)
        }

        // 安裝完整後，在同一次重新檢查就拿到狗狗資料。
        rpc("app_pets") { """{"cat":${payload()},"dog":${dogPayload()}}""" }
        r.refreshAll()
        assertTrue(r.state.value.dogsReady)
        assertEquals("柴臘", r.state.value.dog!!.pet!!.name)
        assertEquals("麻糬", r.state.value.pet!!.pet!!.name)
    }

    /** 卡路里：載入一段期間、記一筆、刪掉、設定和拿掉目標 */
    @Test fun calories() = runBlocking<Unit> {
        rpc("app_pets") { """{"cat":${payload()},"dog":${dogPayload(null)}}""" }
        val items = """[{"id":1,"userId":"u-1","day":"2026-11-30","meal":"breakfast","name":"蛋餅","kcal":260,"createdAt":"2026-11-30T00:10:00+00:00"},""" +
            """{"id":2,"userId":"u-2","day":"2026-11-30","meal":"lunch","name":"雞肉飯","kcal":300,"createdAt":"2026-11-30T04:10:00+00:00"}]"""
        rpc("app_calories") { """{"items":$items,"goals":[{"userId":"u-1","fromDay":"2026-11-01","kcal":1800},{"userId":"u-2","fromDay":"2026-11-20","kcal":1600}]}""" }
        rpc("app_add_calorie") { """{"id":3,"userId":"u-1","day":"2026-11-30","meal":"lunch","name":"牛肉麵","kcal":650}""" }
        rpc("app_delete_calorie") { """{"ok":true}""" }
        rpc("app_set_calorie_goal") { """{"goals":[{"userId":"u-1","fromDay":"2026-11-01","kcal":1800},{"userId":"u-1","fromDay":"2026-11-30","kcal":1500}]}""" }
        val r = repo(RemoteRepository.CALORIES_SCHEMA)
        val day = java.time.LocalDate.of(2026, 11, 30)
        r.loadCalories(java.time.LocalDate.of(2026, 10, 26), java.time.LocalDate.of(2026, 12, 6))
        assertEquals("""{"from":"2026-10-26","to":"2026-12-06"}""", calls("app_calories").last().json.toString())
        val s = r.state.value
        assertEquals(listOf("蛋餅"), s.caloriesOn("u-1", day).map { it.name })
        assertEquals(listOf("雞肉飯"), s.caloriesOn("u-2", day).map { it.name })
        assertEquals(1800, s.calorieGoal("u-1", day))
        assertEquals(1600, s.calorieGoal("u-2", day))
        assertNull("目標以前沒有", s.calorieGoal("u-2", java.time.LocalDate.of(2026, 11, 19)))

        fails("invalid_input") { r.addCalorie(day, "lunch", "  ", 650) }
        r.addCalorie(day, "lunch", " 牛肉麵 ", 650)
        assertEquals("""{"day":"2026-11-30","meal":"lunch","name":"牛肉麵","kcal":650}""", calls("app_add_calorie").single().json.toString())
        assertEquals(listOf("蛋餅", "牛肉麵"), r.state.value.caloriesOn("u-1", day).map { it.name })
        r.deleteCalorie(1)
        assertEquals("""{"id":1}""", calls("app_delete_calorie").single().json.toString())
        assertEquals(listOf("牛肉麵"), r.state.value.caloriesOn("u-1", day).map { it.name })

        fails("invalid_input") { r.setCalorieGoal(day, 500) }
        r.setCalorieGoal(day, 1500)
        assertEquals("""{"day":"2026-11-30","kcal":1500}""", calls("app_set_calorie_goal").last().json.toString())
        assertEquals(1500, r.state.value.calorieGoal("u-1", day))
        assertEquals(1800, r.state.value.calorieGoal("u-1", day.minusDays(1)))
        assertEquals("對方的目標留著", 1600, r.state.value.calorieGoal("u-2", day))
        rpc("app_set_calorie_goal") { """{"goals":[{"userId":"u-1","fromDay":"2026-11-01","kcal":1800}]}""" }
        r.setCalorieGoal(day, null)
        assertEquals("""{"day":"2026-11-30","kcal":null}""", calls("app_set_calorie_goal").last().json.toString())
        assertEquals(1800, r.state.value.calorieGoal("u-1", day))
    }

    @Test fun notificationsOpenTheCat() {
        assertEquals("pet", RemoteRepository.routeFor("pet"))
        assertEquals("牠肚子太餓了，先餵牠吃點東西", Errors.DB_MESSAGES["pet_hungry"])
        assertEquals(Errors.PET_OUTDATED_CODE, Errors.from(404, """{"code":"PGRST202","message":"Could not find the function public.app_pet_action(jsonb) in the schema cache"}""").code)
    }
}
