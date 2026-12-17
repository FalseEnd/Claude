package tw.xiaoliangkou.app.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import tw.xiaoliangkou.app.core.Pet
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId

// 與資料庫 app_* 函式回傳的 JSON 對應（欄位為 camelCase）

@Serializable data class Profile(
    val id: String,
    val displayName: String,
    val avatarUrl: String? = null,
    val birthday: String? = null,
    val email: String? = null,
    /** 身高、血型、喜歡的…（key 見 [ProfileInfo]），兩個人都看得到 */
    val info: JsonObject = JsonObject(emptyMap()),
) {
    val birthDate: LocalDate? get() = birthday?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
}

@Serializable data class Couple(
    val id: String,
    val togetherSince: String? = null,
    val createdAt: String? = null,
    /** 兩個人共用的 GIPHY API key（資料庫 schema 4 起才有）：只拿來搜尋貼圖 */
    val giphyKey: String? = null,
) {
    // key 不能跟著狀態被印出來（例外訊息、測試失敗的訊息）
    override fun toString() = "Couple(id=$id, togetherSince=$togetherSince, createdAt=$createdAt, giphyKey=${giphyKey?.let { "***" }})"
}

@Serializable data class Sharing(
    val userId: String,
    val shareLocation: Boolean = false,
    val shareDevice: Boolean = false,
    val shareExpenses: Boolean = false,
    val shareMood: Boolean = true,
    val shareCycle: Boolean = false,
    val hiddenCategories: List<String> = emptyList(),
    val pausedUntil: String? = null,
) {
    val pausedUntilInstant: Instant? get() = pausedUntil?.toInstantOrNull()?.takeIf { it.isAfter(Instant.now()) }
    val paused get() = pausedUntilInstant != null
    /** 實際有在分享位置（有開、沒暫停） */
    val locationLive get() = shareLocation && !paused
    val deviceLive get() = shareDevice && !paused
}

@Serializable data class MeResponse(
    val user: Profile,
    val couple: Couple? = null,
    val partner: Profile? = null,
    val mySharing: Sharing? = null,
    val partnerSharing: Sharing? = null,
    val partnerOnline: Boolean = false,
)

@Serializable data class Invite(val code: String, val expiresAt: String? = null)

@Serializable data class DeviceStatus(
    val userId: String,
    val batteryLevel: Int? = null,
    val isCharging: Boolean? = null,
    val network: String? = null,
    val networkLabel: String? = null,
    val notificationsSilenced: Boolean? = null,
    val stepsToday: Int? = null,
    val lastActiveAt: String? = null,
    val deviceModel: String? = null,
    val updatedAt: String? = null,
    /** 手機名稱（設定 › 關於手機 › 裝置名稱），資料庫 schema 3 起才有 */
    val deviceName: String? = null,
    /** 電信（中華電信、台灣大哥大…），沒有 SIM 卡是 null */
    val carrier: String? = null,
    /** 電池溫度（°C），資料庫 schema 8 起才有 */
    val batteryTemp: Double? = null,
    /** 系統的過熱等級（Android 10 以上，0～6，見 [tw.xiaoliangkou.app.core.PhoneHeat]） */
    val thermal: Int? = null,
) {
    // 舊版有時會把所在標點寫進 Wi-Fi 說明。網路資訊僅接受系統估算的下載速度。
    val networkSpeed: String? get() = networkLabel?.takeIf(SPEED::matches)

    companion object {
        private val SPEED = Regex("約 [1-9][0-9]{0,9} [MK]bps")
    }
}

@Serializable data class LocationDto(
    val userId: String,
    val lat: Double,
    val lng: Double,
    val accuracyM: Double? = null,
    val speedMps: Double? = null,
    val activity: String? = null,
    val recordedAt: String? = null,
    val updatedAt: String? = null,
) {
    val point get() = LatLng(lat, lng, accuracyM?.takeIf { it.isFinite() && it > 0 },
        recordedAt?.toInstantOrNull() ?: updatedAt?.toInstantOrNull())
}

@Serializable data class PartnerStatus(val device: DeviceStatus? = null, val location: LocationDto? = null)

@Serializable data class Place(
    val id: String,
    val coupleId: String? = null,
    val createdBy: String? = null,
    val name: String,
    val icon: String = "pin",
    val lat: Double,
    val lng: Double,
    val radiusM: Int = 150,
    val notifyArrive: Boolean = true,
    val notifyLeave: Boolean = true,
    val watchUser: String? = null,
)

@Serializable data class Expense(
    val id: String,
    val userId: String? = null,
    val amount: Double? = null,
    val merchant: String,
    val category: String = "other",
    val source: String = "manual",
    val occurredAt: String,
    val visibility: String = "shared",
    val revealOn: String? = null,
    val guessable: Boolean = false,
    val theirGuess: Double? = null,
    val theirPoints: Int? = null,
    val myGuess: Double? = null,
    val myPoints: Int? = null,
) {
    val time: Instant get() = occurredAt.toInstantOrNull() ?: Instant.EPOCH
    /** 對方開放猜、我還沒猜：金額先藏起來 */
    val waitingForGuess get() = guessable && amount == null
}

@Serializable data class GuessResult(val actualAmount: Double, val scorePoints: Int, val errorRatio: Double)

@Serializable data class Mood(
    val id: Long,
    val userId: String,
    val mood: String,
    val note: String? = null,
    val createdAt: String,
    /** 附上的 GIPHY 貼圖 id（資料庫 schema 4 起才有） */
    val sticker: String? = null,
)

@Serializable data class Comfort(
    val id: Long,
    val coupleId: String? = null,
    val senderId: String,
    val receiverId: String,
    val kind: String,
    val message: String? = null,
    val createdAt: String,
    val readAt: String? = null,
    /** 附上的 GIPHY 貼圖 id（資料庫 schema 4 起才有） */
    val sticker: String? = null,
)

@Serializable data class Anniversary(
    val id: String,
    val coupleId: String? = null,
    val createdBy: String? = null,
    val title: String,
    val date: String,
    val kind: String = "custom",
    val repeat: String = "yearly",
    val calendar: String = "solar",
    val remindDays: List<Int> = listOf(0, 1, 7),
)

@Serializable data class DateEvent(
    val id: String,
    val coupleId: String? = null,
    val createdBy: String? = null,
    val title: String,
    val startsAt: String,
    val endsAt: String? = null,
    val allDay: Boolean = false,
    val placeId: String? = null,
    val locationText: String? = null,
    val note: String? = null,
    val status: String = "proposed",
    val remindMinutes: List<Int> = listOf(60),
) {
    val start: Instant get() = startsAt.toInstantOrNull() ?: Instant.EPOCH
    val localDate: LocalDate get() = start.atZone(ZoneId.systemDefault()).toLocalDate()
}

@Serializable data class CycleSettingsDto(
    val userId: String,
    val cycleLength: Int? = null,
    val periodLength: Int? = null,
    val lutealLength: Int = 14,
    val partnerCanEdit: Boolean = false,
    val careReminders: Boolean = true,
)

@Serializable data class PeriodDto(val id: String, val userId: String, val startDate: String, val endDate: String? = null, val recordedBy: String? = null)

@Serializable data class CycleLog(val userId: String, val logDate: String, val flow: String? = null, val symptoms: List<String> = emptyList(), val note: String? = null)

@Serializable data class CycleBundle(
    val settings: CycleSettingsDto? = null,
    val periods: List<PeriodDto> = emptyList(),
    val logs: List<CycleLog> = emptyList(),
)

@Serializable data class CycleResponse(val mine: CycleBundle = CycleBundle(), val partner: CycleBundle = CycleBundle())

@Serializable data class Activity(
    val id: Long,
    val coupleId: String? = null,
    val actorId: String? = null,
    val kind: String,
    val payload: JsonObject = JsonObject(emptyMap()),
    val createdAt: String,
) {
    val time: Instant get() = createdAt.toInstantOrNull() ?: Instant.EPOCH
}

/** 照片或語音：檔案在 Storage 的 media bucket，[path] 是 c/<配對>/… 或 u/<我>/… */
@Serializable data class MediaItem(
    val path: String,
    /** "photo" | "voice" */
    val kind: String,
    val mime: String? = null,
    val width: Int? = null,
    val height: Int? = null,
    val durationMs: Long? = null,
) {
    val isPhoto get() = kind == PHOTO
    val isVoice get() = kind == VOICE

    companion object {
        const val PHOTO = "photo"
        const val VOICE = "voice"
    }
}

/** 只有自己看得到的備註（寫給對方的小抄） */
@Serializable data class Note(
    val id: String,
    val aboutUser: String? = null,
    val body: String,
    val createdAt: String,
    val updatedAt: String? = null,
) {
    val time: Instant get() = (updatedAt ?: createdAt).toInstantOrNull() ?: Instant.EPOCH
}

/** 日曆上記錄那天的生活：文字、照片、語音 */
@Serializable data class DayEntry(
    val id: String,
    val userId: String,
    val day: String,
    val body: String = "",
    val media: List<MediaItem> = emptyList(),
    val createdAt: String,
    val updatedAt: String? = null,
) {
    val date: LocalDate? get() = runCatching { LocalDate.parse(day) }.getOrNull()
    val time: Instant get() = createdAt.toInstantOrNull() ?: Instant.EPOCH

    companion object {
        /** 跟 app_day_entries 一樣：依日期，同一天先寫的在前 */
        val ORDER: Comparator<DayEntry> = compareBy({ it.day }, { it.time })
    }
}

/** 備忘錄：[shared] 兩個人都看得到、都能編輯；[pinned] 放在桌面小工具 */
@Serializable data class Memo(
    val id: String,
    val userId: String,
    val title: String = "",
    val body: String = "",
    val media: List<MediaItem> = emptyList(),
    val shared: Boolean = true,
    val pinned: Boolean = false,
    val color: String = "pink",
    val createdAt: String,
    val updatedAt: String? = null,
) {
    val time: Instant get() = (updatedAt ?: createdAt).toInstantOrNull() ?: Instant.EPOCH

    companion object {
        val COLORS = listOf("pink", "yellow", "mint", "sky", "lavender", "peach")
        /** 跟 app_memos 一樣：釘選的在前，再來是最近改的 */
        val ORDER: Comparator<Memo> = compareByDescending<Memo> { it.pinned }.thenByDescending { it.time }
    }
}

/**
 * 一起養的小貓、狗狗（app_pet 的 pet）：狀態是資料庫在 [updatedAt] 算好的，畫面上用 [state] 和 [Pet.decay] 一直算到現在。
 * 狗狗的 [coat] 是品種，[coat2] 是混到的另一種（純種是 null）
 */
@Serializable data class PetDto(
    val name: String,
    val coat: String = "orange",
    val species: String = "cat",
    val coat2: String? = null,
    val fullness: Double = 80.0,
    val happiness: Double = 80.0,
    val cleanliness: Double = 100.0,
    val xp: Int = 0,
    val streak: Int = 0,
    val lastFedOn: String? = null,
    val bonusOn: String? = null,
    val adoptedBy: String? = null,
    val adoptedAt: String? = null,
    val updatedAt: String? = null,
) {
    val adopted: Instant? get() = adoptedAt?.toInstantOrNull()
    val kind: Pet.Species get() = Pet.Species.of(species)
    /** 品種的名字：橘貓、柴犬 × 臘腸犬 */
    val kindLabel: String get() = Pet.kindLabel(kind, coat, coat2)

    fun state() = Pet.State(
        species = kind,
        fullness = fullness, happiness = happiness, cleanliness = cleanliness, xp = xp, streak = streak,
        lastFedOn = lastFedOn?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
        bonusOn = bonusOn?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
        at = updatedAt?.toInstantOrNull() ?: Instant.now(),
    )

    /** 照顧之後的狀態寫回來（示範模式用） */
    fun with(s: Pet.State) = copy(
        fullness = s.fullness, happiness = s.happiness, cleanliness = s.cleanliness, xp = s.xp, streak = s.streak,
        lastFedOn = s.lastFedOn?.toString(), bonusOn = s.bonusOn?.toString(), updatedAt = s.at.toString(),
    )
}

/** 照顧紀錄：action 是 adopt、feed、play、pet、bath、brush、bonus、streak、grow、rename */
@Serializable data class PetEvent(
    val id: Long,
    val userId: String? = null,
    val action: String,
    val item: String? = null,
    val xp: Int = 0,
    val createdAt: String,
) {
    val time: Instant get() = createdAt.toInstantOrNull() ?: Instant.EPOCH
}

@Serializable data class PetToday(val feeds: Int = 0, val plays: Int = 0, val pets: Int = 0, val treats: Int = 0) {
    fun core() = Pet.Today(feeds, plays, pets, treats)

    companion object {
        fun of(t: Pet.Today) = PetToday(t.feeds, t.plays, t.pets, t.treats)
    }
}

/** 這次照顧得到的：成長值、今天的任務獎勵、連續照顧獎勵、長大成什麼（沒有長大是 null） */
@Serializable data class PetResult(val xp: Int = 0, val bonus: Boolean = false, val streakBonus: Boolean = false, val grewTo: String? = null)

/** app_pet、app_pet_action 回傳的：還沒領養的話 [pet] 是 null（[species] 是哪一隻的；舊的資料庫沒有，是小貓） */
@Serializable data class PetResponse(
    val pet: PetDto? = null,
    val today: PetToday = PetToday(),
    val events: List<PetEvent> = emptyList(),
    val result: PetResult? = null,
    val species: String = "cat",
)

/** 日曆的卡路里：一個人某一天吃的一樣東西（meal 是 breakfast、lunch、dinner、snack） */
@Serializable data class CalorieItem(
    val id: Long,
    val userId: String,
    val day: String,
    val meal: String,
    val name: String,
    val kcal: Int,
    val createdAt: String? = null,
) {
    val date: LocalDate? get() = runCatching { LocalDate.parse(day) }.getOrNull()
}

/** 每天的目標：從 [fromDay] 開始，到下一次改之前都是 [kcal] */
@Serializable data class CalorieGoal(val userId: String, val fromDay: String, val kcal: Int)

/** app_calories、app_set_calorie_goal 回傳的 */
@Serializable data class CalorieResponse(val items: List<CalorieItem> = emptyList(), val goals: List<CalorieGoal> = emptyList())

/** app_pets 回傳的：小貓和狗狗 */
@Serializable data class PetsResponse(val cat: PetResponse = PetResponse(), val dog: PetResponse = PetResponse(species = "dog"))

/** app_pending_notifications 回傳的通知 */
@Serializable data class PendingNotification(
    val id: Long,
    val kind: String = "",
    val title: String = "小倆口",
    val body: String? = null,
    val data: JsonObject? = null,
    val createdAt: String? = null,
)

private val SHORT_OFFSET = Regex("([+-]\\d{2})$")

/**
 * 時間字串 → Instant。資料庫回傳 "2026-10-15T02:16:21.531234+00:00"，App 自己產生的是 "...Z"，小數秒可有可無。
 * Android 8 的 Instant.parse 不接受 +00:00，所以先用 OffsetDateTime（兩種都接受）。
 */
fun String.toInstantOrNull(): Instant? {
    val s = trim().replace(' ', 'T')
    if (s.isEmpty()) return null
    return runCatching { OffsetDateTime.parse(s).toInstant() }.getOrNull()
        // "+00" 這種沒有分鐘的時區（PostgreSQL 的文字格式）
        ?: runCatching { OffsetDateTime.parse(SHORT_OFFSET.replace(s, "$1:00")).toInstant() }.getOrNull()
        ?: runCatching { Instant.parse(s) }.getOrNull()
}
