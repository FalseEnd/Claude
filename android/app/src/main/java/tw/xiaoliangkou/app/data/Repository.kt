package tw.xiaoliangkou.app.data

import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.JsonObject
import tw.xiaoliangkou.app.core.Cycle
import tw.xiaoliangkou.app.core.Geo
import tw.xiaoliangkou.app.core.PaymentParser
import tw.xiaoliangkou.app.core.Pet
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

data class LatLng(
    val lat: Double,
    val lng: Double,
    val accuracyM: Double? = null,
    val recordedAt: Instant? = null,
) {
    val valid get() = lat in -90.0..90.0 && lng in -180.0..180.0
    fun recent(now: Instant = Instant.now(), seconds: Long = 600L) =
        recordedAt != null && recordedAt in now.minusSeconds(seconds)..now.plusSeconds(30)
}

/** 整個 App 畫面需要的資料。Supabase 模式與示範模式都產生同樣的結構。 */
data class AppState(
    val loaded: Boolean = false,
    val demo: Boolean = false,
    val connected: Boolean = false,
    val me: Profile? = null,
    val couple: Couple? = null,
    val partner: Profile? = null,
    val mySharing: Sharing? = null,
    val partnerSharing: Sharing? = null,
    val partnerOnline: Boolean = false,
    val partnerStatus: PartnerStatus = PartnerStatus(),
    val myLocation: LatLng? = null,
    val places: List<Place> = emptyList(),
    val myExpenses: List<Expense> = emptyList(),
    val partnerExpenses: List<Expense> = emptyList(),
    val moods: List<Mood> = emptyList(),
    val comforts: List<Comfort> = emptyList(),
    val anniversaries: List<Anniversary> = emptyList(),
    val events: List<DateEvent> = emptyList(),
    val cycle: CycleResponse = CycleResponse(),
    val history: List<Activity> = emptyList(),
    val historyEnd: Boolean = false,
    val notifPrefs: Map<String, Boolean> = emptyMap(),
    /** 只有自己看得到的備註 */
    val notes: List<Note> = emptyList(),
    /** 目前載入的區間（預設今天前 62 天～後 31 天，換月時用 [CoupleRepository.loadDayEntries] 補） */
    val dayEntries: List<DayEntry> = emptyList(),
    /** 自己的備忘錄＋對方共用的；釘選的在前 */
    val memos: List<Memo> = emptyList(),
    /** 備忘錄載入過了（[loaded] 只代表帳號資料到了）：備忘錄小工具等它再畫，不然會先畫成「沒有放在桌面的備忘錄」 */
    val memosLoaded: Boolean = false,
    /** 遠端資料庫還沒跑 upgrade-v2.sql */
    val schemaOutdated: Boolean = false,
    /** 資料庫的版本（app_health 的 schema），還不知道是 null */
    val dbSchema: Int? = null,
    /** 這支手機自己的狀態：直接從手機讀，不經過伺服器，沒分享也看得到 */
    val myDevice: DeviceStatus? = null,
    /** 一起養的小貓：還沒載入（或沒配對、資料庫還沒有）是 null；載入了但還沒領養是 pet == null */
    val pet: PetResponse? = null,
    /** 一起養的狗狗：和 [pet] 一樣（資料庫還沒有狗狗時是 null） */
    val dog: PetResponse? = null,
    /** 日曆的卡路里：載入過的月份裡，兩個人記的 */
    val calorieItems: List<CalorieItem> = emptyList(),
    /** 兩個人每天的目標（從哪天開始多少大卡） */
    val calorieGoals: List<CalorieGoal> = emptyList(),
    /** 藍牙偵測到對方就在身邊：這次從什麼時候開始（只在這支手機，不上傳；不在身邊是 null） */
    val partnerNearSince: java.time.Instant? = null,
) {
    /** 對方就在身邊（藍牙偵測到） */
    val partnerNearby get() = partnerNearSince != null

    /** 新功能都能用，只是資料庫還沒有手機名稱與電信（跑過舊的 upgrade-v2.sql）：再跑一次就好，不急 */
    val deviceInfoOutdated get() = !schemaOutdated && dbSchema != null && dbSchema < RemoteRepository.DEVICE_SCHEMA
    /** 資料庫還存不了 GIPHY 貼圖（schema 3 以前）：心情、安撫照樣能送，只是不能附貼圖。再跑一次 upgrade-v2.sql 就好 */
    val stickersOutdated get() = !schemaOutdated && dbSchema != null && dbSchema < RemoteRepository.STICKER_SCHEMA
    /**
     * 可以附 GIPHY 貼圖、設定 key（schema 4 以後）。還沒跑過 upgrade-v2.sql 的 0.1 資料庫（[schemaOutdated]）也不行；
     * 還不知道版本時先當作可以，送出去才發現沒存到會再說
     */
    val stickersReady get() = !schemaOutdated && (dbSchema ?: RemoteRepository.STICKER_SCHEMA) >= RemoteRepository.STICKER_SCHEMA
    /** 資料庫還沒有最新的心情和安撫（0.2.3 的 schema 5、0.2.6 的 schema 6）：原本的選項照樣能用，再跑一次 upgrade-v2.sql 就好 */
    val moodsOutdated get() = !schemaOutdated && dbSchema != null && dbSchema < RemoteRepository.MOODS_SCHEMA
    /** 全部的心情和安撫都能選；還不知道版本時先當作可以，送出去被擋下來會再說 */
    val moreMoodsReady get() = canPick(RemoteRepository.MOODS_SCHEMA)
    /** 資料庫存得進去 schema [since] 才多的心情、安撫（0＝一開始就有的，一定可以） */
    fun canPick(since: Int) = since == 0 || (!schemaOutdated && (dbSchema ?: RemoteRepository.MOODS_SCHEMA) >= since)
    /** 資料庫還存不了手機溫度（schema 8 以前）：對方的手機卡片看不到溫度，再跑一次 upgrade-v2.sql 就好 */
    val tempOutdated get() = !schemaOutdated && dbSchema != null && dbSchema < RemoteRepository.TEMP_SCHEMA
    /** 資料庫還沒有小貓（schema 7 以前）：其他功能照樣能用，再跑一次 upgrade-v2.sql 就好 */
    val petOutdated get() = !schemaOutdated && dbSchema != null && dbSchema < RemoteRepository.PET_SCHEMA
    /** 資料庫還沒有 0.3.1 多的品種（schema 9 以前）：原本的 6 種照樣能選 */
    val catsOutdated get() = !schemaOutdated && dbSchema != null && dbSchema < RemoteRepository.CATS_SCHEMA
    /** 這種貓選得了嗎（資料庫存得進去）；還不知道版本時先當作可以，存不進去會再說 */
    fun canPickCoat(c: tw.xiaoliangkou.app.core.Pet.Coat) = c.since == 0 || (!schemaOutdated && (dbSchema ?: c.since) >= c.since)
    /** 可以養小貓；還不知道版本時先當作可以，載入失敗會再說 */
    val petReady get() = !schemaOutdated && (dbSchema ?: RemoteRepository.PET_SCHEMA) >= RemoteRepository.PET_SCHEMA
    /** 資料庫還沒有狗狗和卡路里（schema 10 以前）：其他功能照樣能用，再跑一次 upgrade-v2.sql 就好 */
    val newFeaturesOutdated get() = !schemaOutdated && dbSchema != null && dbSchema < RemoteRepository.DOGS_SCHEMA
    /** 可以養狗狗；還不知道版本時先當作可以，載入失敗會再說 */
    val dogsReady get() = petReady && (dbSchema ?: RemoteRepository.DOGS_SCHEMA) >= RemoteRepository.DOGS_SCHEMA
    /** 可以記卡路里；還不知道版本時先當作可以 */
    val caloriesReady get() = !schemaOutdated && (dbSchema ?: RemoteRepository.CALORIES_SCHEMA) >= RemoteRepository.CALORIES_SCHEMA
    /** 這隻（貓或狗）：還沒載入是 null */
    fun petOf(species: tw.xiaoliangkou.app.core.Pet.Species) = if (species == tw.xiaoliangkou.app.core.Pet.Species.DOG) dog else pet

    /** 某個人某一天記的卡路里（先記的在前） */
    fun caloriesOn(userId: String?, date: LocalDate): List<CalorieItem> = date.toString().let { d ->
        calorieItems.filter { it.userId == userId && it.day == d }
    }
    /** 某個人那天的目標：那天以前最近設的；沒設過是 null */
    fun calorieGoal(userId: String?, date: LocalDate): Int? = date.toString().let { d ->
        calorieGoals.filter { it.userId == userId && it.fromDay <= d }.maxByOrNull { it.fromDay }?.kcal
    }

    /** 兩個人共用的 GIPHY API key，還沒設定是 null */
    val giphyKey get() = couple?.giphyKey?.takeIf { it.isNotBlank() }

    val paired get() = couple != null && partner != null
    val myId get() = me?.id
    val partnerName get() = partner?.displayName ?: "對方"
    val togetherSince: LocalDate? get() = couple?.togetherSince?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    /** 那天兩個人的生活紀錄（先寫的在前） */
    fun dayEntriesOn(date: LocalDate): List<DayEntry> = date.toString().let { d -> dayEntries.filter { it.day == d } }
    /** 放在桌面小工具的備忘錄 */
    val pinnedMemos: List<Memo> get() = memos.filter { it.pinned }
    fun memo(id: String?): Memo? = id?.let { i -> memos.firstOrNull { it.id == i } }

    /** 對方的資料可能比分享設定晚到，也可能屬於上一次配對。所有畫面都走同一個檢查。 */
    val canSeePartnerExpenses get() = paired && partnerSharing?.userId == partner?.id &&
        partnerSharing?.shareExpenses == true && !partnerSharing.paused
    val canSeePartnerLocation get() = paired && partnerSharing?.userId == partner?.id && partnerSharing?.locationLive == true
    val sharedLocation: LocationDto?
        get() = partnerStatus.location?.takeIf { canSeePartnerLocation && it.userId == partner?.id && it.point.valid }

    /** 只在兩個讀數都夠新時顯示距離，示範模式的「我」是固定地點。 */
    val currentPosition get() = myLocation?.takeIf { it.valid && (demo || it.recent()) }
    val partnerPosition get() = sharedLocation?.point?.takeIf { it.recent() }

    /** 對方目前在哪些標點裡（只看偵測對方或兩人的標點） */
    val partnerInside: List<Place>
        get() {
            val loc = partnerPosition ?: return emptyList()
            val accuracy = loc.accuracyM ?: return emptyList()
            val fences = places.filter { it.watchUser == null || it.watchUser == partner?.id }
            return fences.filter { Geo.distance(it.lat, it.lng, loc.lat, loc.lng) + accuracy <= it.radiusM }
        }

    /** 選過標點的約會沿用它現在的名稱和位置。舊約會、已刪標點仍能顯示原有文字。 */
    fun eventLocation(event: DateEvent) = event.placeId?.let { id -> places.firstOrNull { it.id == id }?.name }
        ?: event.locationText?.trim()?.takeIf(String::isNotEmpty)

    /** 要顯示誰的週期：自己有記錄就顯示自己的，否則顯示對方分享的 */
    val cycleOwnerIsMe get() = cycle.mine.settings != null || (cycle.mine.periods.isNotEmpty() && cycle.partner.periods.isEmpty())
    val cycleBundle get() = if (cycleOwnerIsMe) cycle.mine else cycle.partner
    val cycleVisible get() = cycleOwnerIsMe || cycle.partner.periods.isNotEmpty() || cycle.partner.settings != null
    val cyclePeriods: List<Cycle.Period>
        get() = cycleBundle.periods.mapNotNull { p ->
            runCatching { Cycle.Period(LocalDate.parse(p.startDate), p.endDate?.let(LocalDate::parse)) }.getOrNull()
        }
    val cycleSettings: Cycle.Settings
        get() = cycleBundle.settings.let { Cycle.Settings(it?.cycleLength, it?.periodLength, it?.lutealLength) }
}

/** 備註、日曆紀錄、備忘錄的限制（跟資料庫的 check 一樣）：先在手機上擋下，錯誤訊息比較好懂 */
object Limits {
    const val NOTE = 2000
    const val DAY_BODY = 5000
    const val MEMO_TITLE = 60
    const val MEMO_BODY = 5000
    /** 每則紀錄、備忘錄最多幾個照片或語音 */
    const val MEDIA = 12
    /** Storage 的 media bucket 單檔上限 */
    const val FILE_BYTES = 10 * 1024 * 1024

    const val NAME = 30
    /** profiles.info 整包 JSON 最多幾個 byte */
    const val INFO_BYTES = 4000

    private fun fail(text: String): Nothing = throw AppException(text, "invalid_input")

    fun profile(displayName: String, birthday: String?, info: JsonObject) {
        if (displayName.isBlank()) fail("暱稱不能是空白的")
        if (displayName.length > NAME) fail("暱稱最多 $NAME 字")
        if (birthday != null) {
            val d = runCatching { LocalDate.parse(birthday) }.getOrNull() ?: fail("生日的日期格式不正確")
            if (d.year !in 1900..2200) fail("生日的日期格式不正確")
        }
        if (info.toString().toByteArray().size > INFO_BYTES) fail("個人資料寫太多了，精簡一點吧")
    }

    fun note(body: String) {
        if (body.isBlank()) fail("寫點什麼吧 ✍️")
        if (body.length > NOTE) fail("備註最多 $NOTE 字")
    }

    fun dayEntry(body: String, media: List<MediaItem>) {
        if (body.isBlank() && media.isEmpty()) fail("寫點什麼或加一張照片吧 ✍️")
        if (body.length > DAY_BODY) fail("最多 $DAY_BODY 字")
        if (media.size > MEDIA) fail("照片和語音最多 $MEDIA 個")
    }

    fun memo(title: String, body: String, media: List<MediaItem>, color: String) {
        if (title.isBlank() && body.isBlank() && media.isEmpty()) fail("寫點什麼吧 ✍️")
        if (title.length > MEMO_TITLE) fail("標題最多 $MEMO_TITLE 字")
        if (body.length > MEMO_BODY) fail("內容最多 $MEMO_BODY 字")
        if (media.size > MEDIA) fail("照片和語音最多 $MEDIA 個")
        if (color !in Memo.COLORS) fail("顏色不正確")
    }

    /** 記一筆卡路里（和資料庫一樣：名字 1～30 字、1～5000 大卡） */
    fun calorie(meal: String, name: String, kcal: Int) {
        if (tw.xiaoliangkou.app.core.Calories.meals.none { it.key == meal }) fail("要選是哪一餐")
        if (name.isBlank()) fail("寫一下吃了什麼吧")
        if (tw.xiaoliangkou.app.core.Calories.nameLength(name) > tw.xiaoliangkou.app.core.Calories.NAME_MAX) fail("名稱最多 ${tw.xiaoliangkou.app.core.Calories.NAME_MAX} 字")
        if (kcal !in 1..tw.xiaoliangkou.app.core.Calories.ITEM_MAX) fail("熱量要在 1～${tw.xiaoliangkou.app.core.Calories.ITEM_MAX} 大卡之間")
    }

    fun calorieGoal(kcal: Int?) {
        if (kcal != null && kcal !in tw.xiaoliangkou.app.core.Calories.GOAL_MIN..tw.xiaoliangkou.app.core.Calories.GOAL_MAX) {
            fail("目標要在 ${tw.xiaoliangkou.app.core.Calories.GOAL_MIN}～${tw.xiaoliangkou.app.core.Calories.GOAL_MAX} 大卡之間")
        }
    }

    fun file(bytes: ByteArray) {
        if (bytes.isEmpty()) throw AppException("檔案是空的，再試一次", "invalid_media")
        if (bytes.size > FILE_BYTES) throw AppException("檔案太大了（最多 10 MB）", "too_large")
    }
}

/** App 在前景時以卡片顯示、在背景時以系統通知顯示 */
data class Banner(val title: String, val body: String?, val kind: String, val route: String? = null)

interface CoupleRepository {
    val state: StateFlow<AppState>
    val banners: SharedFlow<Banner>

    suspend fun refreshAll()
    fun close()

    // 帳號與配對
    suspend fun createInvite(): Invite
    suspend fun acceptInvite(code: String, togetherSince: String?)
    suspend fun unpair()
    suspend fun updateProfile(displayName: String)
    /** 頭像：照片或表情（見 [Avatars]），null 是改回用暱稱 */
    suspend fun updateAvatar(avatar: String?)
    suspend fun setTogetherSince(date: String)

    // 分享
    suspend fun updateSharing(patch: JsonObject)
    suspend fun pauseSharing(minutes: Int)
    suspend fun locatePartner(): Boolean

    // 地點
    /** 回傳實際存入的標點 ID，讓地圖回到同一個標點，即使有同名地點。 */
    suspend fun savePlace(id: String?, body: JsonObject): String
    suspend fun deletePlace(id: String)

    // 帳本
    suspend fun saveExpense(id: String?, body: JsonObject)
    suspend fun deleteExpense(id: String)
    suspend fun guess(id: String, amount: Double): GuessResult

    // 心情與安撫（[sticker] 是選填的 GIPHY 貼圖 id）
    suspend fun postMood(mood: String, note: String?, sticker: String? = null)
    suspend fun sendComfort(kind: String, message: String?, sticker: String? = null)
    /** 收到的安撫看過了 */
    suspend fun readComfort(id: Long)
    /** 收到的安撫全部標成看過了 */
    suspend fun markComfortsRead()
    /** 兩個人共用的 GIPHY API key；null 或空白是清掉 */
    suspend fun setGiphyKey(key: String?)

    // 紀念日與約會
    suspend fun saveAnniversary(id: String?, body: JsonObject)
    suspend fun deleteAnniversary(id: String)
    /** 翻到預設範圍外時，補上畫面可見日期的約會。 */
    suspend fun loadEventMonth(month: YearMonth) {}
    suspend fun saveEvent(id: String?, body: JsonObject)
    suspend fun answerEvent(id: String, status: String)
    suspend fun deleteEvent(id: String)

    // 經期
    suspend fun saveCycleSettings(body: JsonObject)
    suspend fun stopCycle()
    suspend fun addPeriod(forPartner: Boolean, start: String, end: String?)
    suspend fun updatePeriod(id: String, body: JsonObject)
    suspend fun deletePeriod(id: String)
    suspend fun saveCycleLog(date: String, flow: String?, symptoms: List<String>)

    // 歷史與通知設定
    suspend fun loadMoreHistory()
    suspend fun setNotifPref(kind: String, enabled: Boolean)

    // 個人資料與只有自己看得到的備註
    /** 暱稱、生日（null 是清掉）、個人資料（見 [ProfileInfo.build]） */
    suspend fun updateProfileInfo(displayName: String, birthday: String?, info: JsonObject)
    suspend fun saveNote(id: String?, body: String)
    suspend fun deleteNote(id: String)

    // 日曆：記錄那天的生活
    /** 換月時呼叫，合併進 state.dayEntries */
    suspend fun loadDayEntries(from: LocalDate, to: LocalDate)
    suspend fun saveDayEntry(id: String?, day: LocalDate, body: String, media: List<MediaItem>)
    suspend fun deleteDayEntry(id: String)

    // 備忘錄
    suspend fun saveMemo(id: String?, title: String, body: String, media: List<MediaItem>, shared: Boolean, pinned: Boolean, color: String)
    suspend fun deleteMemo(id: String)

    // 一起養的小貓和狗狗（一對情侶各一隻，兩個人都能照顧）
    /**
     * 領養：貓的 [coat] 是 [tw.xiaoliangkou.app.core.Pet.coats] 的 key；狗的是 [tw.xiaoliangkou.app.core.Pet.dogBreeds]，
     * [coat2] 是混到的另一種（純種是 null）
     */
    suspend fun adoptPet(name: String, coat: String, species: Pet.Species = Pet.Species.CAT, coat2: String? = null)
    /** 改名字、換品種（品種和原本一樣就只改名字） */
    suspend fun editPet(name: String, coat: String, species: Pet.Species = Pet.Species.CAT, coat2: String? = null)
    /** 照顧一次：[action] 是 feed、play、pet、bath、brush，餵食、陪玩要選 [item]；回傳得到的成長值、獎勵、有沒有長大 */
    suspend fun petAction(action: String, item: String?, species: Pet.Species = Pet.Species.CAT): PetResult

    // 日曆的卡路里
    /** 載入 [from]～[to]（最多 62 天）兩個人記的和目標 */
    suspend fun loadCalories(from: LocalDate, to: LocalDate)
    /** 記一筆：[meal] 是 breakfast、lunch、dinner、snack */
    suspend fun addCalorie(day: LocalDate, meal: String, name: String, kcal: Int)
    suspend fun deleteCalorie(id: Long)
    /** 從 [day] 開始的目標；null 是拿掉這天設的 */
    suspend fun setCalorieGoal(day: LocalDate, kcal: Int?)

    // 照片與語音
    /** 上傳照片或語音，回傳要存進 media 的 MediaItem（path 依 shared 放在 c/<couple>/ 或 u/<我>/） */
    suspend fun uploadMedia(bytes: ByteArray, mime: String, kind: String, shared: Boolean, width: Int? = null, height: Int? = null, durationMs: Long? = null): MediaItem
    /** 下載（給 MediaCache 用） */
    suspend fun downloadMedia(path: String): ByteArray
    /** 上傳了最後沒存的（面板關掉、存之前就移除）：沒有被用到的就刪掉，盡量刪、失敗就算了 */
    suspend fun discardMedia(items: List<MediaItem>) {}

    // 背景服務回報（示範模式不做事）
    suspend fun reportDevice(body: JsonObject) {}
    suspend fun reportLocation(lat: Double, lng: Double, accuracy: Float?, speed: Float?, recordedAt: java.time.Instant? = null) {}
    /** 地圖上「我」的位置：只存在這支手機，不會上傳（要分享位置才會用 [reportLocation] 回報） */
    fun setMyLocation(location: LatLng) {}
    /** 手機停用定位時，首頁與通知也要停止使用暫存的距離。 */
    fun clearMyLocation() {}
    /** 首頁「我的手機」：只存在這支手機，不會上傳（要分享手機狀態才會用 [reportDevice] 回報） */
    fun setMyDevice(d: DeviceStatus) {}
    /** 藍牙偵測到對方就在身邊（[since] 是從什麼時候開始，不在身邊是 null）：只存在這支手機 */
    fun setPartnerNearby(since: java.time.Instant?) {}
    suspend fun reportPlaceEvent(placeId: String, arrive: Boolean) {}
    /** 回傳新記帳的 id；同一筆已經記過就是 null */
    suspend fun addAutoExpense(parsed: PaymentParser.Parsed, dedupeKey: String, occurredAt: Instant? = null): String? = null
}

/** 分享停止或配對改變時清除舊值，之後即使離線、暫停到期也不會重新出現。 */
internal fun AppState.withPartnerStatus(incoming: PartnerStatus): AppState {
    val sharing = partnerSharing?.takeIf { paired && it.userId == partner?.id }
    val next = incoming.location?.takeIf { canSeePartnerLocation && it.userId == partner?.id && it.point.valid }
    val last = sharedLocation
    // 裝置的背景回報有時會晚於前景定位到達。只在仍有權限且收到有效讀數時比較採樣時間。
    val delayed = next?.point?.recordedAt?.let { time ->
        last != null && last.point.recent() && last.point.recordedAt!! > time
    } == true
    val device = incoming.device?.takeIf { sharing?.deviceLive == true && it.userId == partner?.id }
    return copy(partnerStatus = PartnerStatus(
        device = device?.let { if (it.networkLabel == it.networkSpeed) it else it.copy(networkLabel = null) },
        location = if (delayed) last else next,
    ))
}

/** 地圖、天氣與分享服務可能同時定位，較晚回來的舊資料不能讓圖釘跳回去。 */
internal fun AppState.withMyLocation(fix: LatLng): AppState {
    if (!fix.valid || !fix.recent()) return this
    val previous = myLocation
    if (previous != null && previous.recent()) {
        if (previous.recordedAt!! > fix.recordedAt!!) return this
        if (previous.recordedAt == fix.recordedAt &&
            (previous.accuracyM ?: Double.MAX_VALUE) <= (fix.accuracyM ?: Double.MAX_VALUE)) return this
    }
    return copy(myLocation = fix)
}
