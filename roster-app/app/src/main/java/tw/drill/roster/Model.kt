package tw.drill.roster

import kotlinx.serialization.Serializable
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.UUID

/**
 * 人員、事故類別、工作項目、衛哨時段都用同一種結構：固定 id + 可改的名字。
 * color 只有人員會用：選人時名字的底色（PersonColors 的 key）。
 */
@Serializable
data class Item(val id: String, val name: String, val color: String? = null)

/** 一種編組（操課編組、射擊編組…）：自己的項目清單與分配結果。 */
@Serializable
data class Roster(
    val id: String,
    val name: String,
    val tasks: List<Item> = emptyList(),
    /** 人員 id → 項目 id（分上下午時是上午） */
    val assign: Map<String, String> = emptyMap(),
    /** 分上下午：上午、下午各排一次 */
    val split: Boolean = true,
    /** 人員 id → 下午的項目 id */
    val pmAssign: Map<String, String> = emptyMap(),
)

/** 設定頁可以編輯的清單。 */
sealed class ListRef(val key: String, val title: String, val unit: String) {
    data object People : ListRef("people", "人員", "人")
    data object Absence : ListRef("absence", "事故", "項")
    data object Rosters : ListRef("rosters", "編組", "種")
    data object Duties : ListRef("duties", "勤務", "種")
    data class Slots(val dutyId: String) : ListRef("slots:$dutyId", "時段", "個時段")
    data class Tasks(val rosterId: String) : ListRef("tasks:$rosterId", "項目", "項")

    companion object {
        // 每次取用時才建立：寫成一般的 val 會在 ListRef 初始化時就讀子類別，
        // 第一次碰到的是 People 的話它還沒好，清單裡會是 null（按設定閃退）
        val tabs: List<ListRef> get() = listOf(People, Absence, Rosters, Duties)
        fun parse(key: String): ListRef = tabs.firstOrNull { it.key == key } ?: when {
            key.startsWith("tasks:") -> Tasks(key.removePrefix("tasks:"))
            key.startsWith("slots:") -> Slots(key.removePrefix("slots:"))
            else -> People
        }
    }
}

fun defaultRosters(): List<Roster> = listOf(
    // 操課不分項目：在營人員都參加
    Roster("r-drill", "操課編組"),
    Roster("r-maint", "週保養編組", items("武器保養", "車輛保養", "通信裝備保養", "寢室內務", "環境整理", "庫房整理")),
    Roster("r-shoot", "射擊編組", listOf(RANGE_SETUP) + WAVES),
    Roster("r-exam", "測驗編組", items("第一梯次", "第二梯次", "第三梯次", "計分人員", "場地整理")),
    Roster("r-insp", "連主檢編組", items("寢室內務", "武器裝備", "環境整理", "庫房整理", "文書資料")),
)

private val RANGE_SETUP = Item("range-setup", "佈置靶場勤務")
private val WAVES = items("第一波", "第二波", "第三波", "第四波")
private val OLD_DRILL = items("體能訓練", "基本教練", "射擊預習", "戰鬥教練", "衛哨勤務", "公差勤務")

/** 衛哨時段「0600-0800」→「06-08」：整點不寫分鐘。 */
fun shortTime(name: String): String =
    Regex("""^(\d{2})00-(\d{2})00$""").matchEntire(name)?.let { "${it.groupValues[1]}-${it.groupValues[2]}" } ?: name

/** 編組名稱一律以「編組」結尾：輸入「夜間演習」會存成「夜間演習編組」。 */
fun rosterName(raw: String): String = raw.trim().let { if (it.isEmpty() || it.endsWith("編組")) it else it + "編組" }

@Serializable
data class AppData(
    val people: List<Item> = emptyList(),
    val absenceTypes: List<Item> = items("休假", "輪休", "公差", "病假", "事假", "外訓", "住院"),
    val rosters: List<Roster> = defaultRosters(),
    val currentId: String = "r-drill",
    /** 衛哨、餐勤等勤務表，依日期存 */
    val duties: List<DutyList> = defaultDuties(),
    /** 複製文字時，編組和勤務之間的分隔線 */
    val separator: String = DEFAULT_SEPARATOR,
    /** 沒有事故的人自動歸在目前的編組；關掉時要自己指派，沒指派的列為未分配並在送出前提醒。 */
    val autoJoin: Boolean = true,
    val dateEpochDay: Long = LocalDate.now().toEpochDay(),
    /** 人員 id → 事故類別 id */
    val absences: Map<String, String> = emptyMap(),
    /** 目前在排下午（只在分上下午的編組有作用） */
    val pm: Boolean = false,
    /** 上次看過更新內容的版本；跟目前版本不同時，打開會顯示這次更新了什麼 */
    val seenVersion: String? = null,

    // ---- 舊版（固定三種編組）留下的欄位，只在讀取舊資料時用，見 migrated() ----
    val mode: String? = null,
    val drillTasks: List<Item>? = null,
    val shootTasks: List<Item>? = null,
    val maintTasks: List<Item>? = null,
    val drillAssign: Map<String, String>? = null,
    val shootAssign: Map<String, String>? = null,
    val maintAssign: Map<String, String>? = null,
    // ---- 舊版不分日期的衛哨 ----
    val guardSlots: List<Item>? = null,
    val guard: Map<String, List<String>>? = null,
) {
    val date: LocalDate get() = LocalDate.ofEpochDay(dateEpochDay)
    val current: Roster? get() = rosters.firstOrNull { it.id == currentId } ?: rosters.firstOrNull()
    val title: String get() = current?.name ?: "編組"
    val tasks: List<Item> get() = current?.tasks.orEmpty()
    /** 這個編組要不要分上下午（沒有項目就不用分）。 */
    val split: Boolean get() = current?.split == true && tasks.isNotEmpty()
    val isPm: Boolean get() = split && pm
    private fun assignOf(pm: Boolean): Map<String, String> =
        if (split && pm) current?.pmAssign.orEmpty() else current?.assign.orEmpty()
    /** 目前畫面（全天／上午／下午）的分配。 */
    val assign: Map<String, String> get() = assignOf(pm)

    /** 這種勤務可以選的人：衛哨跟事故分開算，全部人都能選；算事故的勤務只能選沒有其他事故的人。 */
    fun dutyPool(duty: DutyList): List<Item> = if (duty.countsAsAbsence) inCamp else people

    /** 沒有請假、公差等事故的人（還沒扣掉算事故的勤務）。 */
    val inCamp: List<Item> get() = people.filter { it.id !in absences }
    /** 今天排在「算事故」勤務（餐勤）的人 id；已經有其他事故的不重複算。 */
    val dutyAbsentIds: Set<String> get() =
        duties.filter { it.countsAsAbsence }
            .flatMap { d -> d.rows(dateEpochDay).flatMap { it.people } }
            .filter { id -> id !in absences && people.any { it.id == id } }
            .toSet()
    /** 算事故的勤務今天有誰（照名單順序），例如 [(餐勤, [甲, 乙])]。 */
    val dutyAbsences: List<Pair<DutyList, List<Item>>> get() =
        duties.filter { it.countsAsAbsence }.map { d ->
            val ids = d.rows(dateEpochDay).flatMap { it.people }.toSet()
            d to inCamp.filter { it.id in ids }
        }.filter { it.second.isNotEmpty() }

    /** 實際可以分配編組的人：扣掉事故和算事故的勤務。 */
    val present: List<Item> get() = dutyAbsentIds.let { busy -> inCamp.filter { it.id !in busy } }
    val absentCount: Int get() = people.count { it.id in absences } + dutyAbsentIds.size
    val expected: Int get() = people.size
    val actual: Int get() = expected - absentCount

    fun absentOf(typeId: String): List<Item> = people.filter { absences[it.id] == typeId }
    fun membersOf(taskId: String): List<Item> = present.filter { assign[it.id] == taskId }
    /** 沒有事故、也沒另外指派項目的人自動歸在這裡：操課編組就是「操課」，週保養編組就是「週保養」。 */
    val autoName: String get() = title.removeSuffix("編組").ifEmpty { title }

    /** 還沒指派項目的人，畫面上叫什麼。 */
    val poolName: String get() = if (autoJoin) autoName else "待分配"

    /**
     * 沒有事故、也沒有另外指派項目的人：自動歸入時算在編組本身（autoName），否則是未分配。
     * 不自動歸入、編組又沒有項目時，沒有東西可以分配，所以沒有人算未分配。
     */
    private fun unassignedOf(pm: Boolean): List<Item> {
        if (!autoJoin && tasks.isEmpty()) return emptyList()
        val a = assignOf(pm)
        return present.filter { p -> a[p.id]?.let { t -> tasks.any { it.id == t } } != true }
    }
    val unassigned: List<Item> get() = unassignedOf(pm)

    /** 送出前要提醒的人：關掉自動歸入時，每個時段還沒分配的人，例如 [("上午", […]), ("下午", […])]。 */
    val missing: List<Pair<String, List<Item>>> get() =
        if (autoJoin) emptyList()
        else (if (split) listOf("上午" to unassignedOf(false), "下午" to unassignedOf(true)) else listOf("" to unassignedOf(false)))
            .filter { it.second.isNotEmpty() }

    // ---------- 勤務（衛哨、餐勤…），以目前日期為準 ----------

    fun duty(id: String): DutyList? = duties.firstOrNull { it.id == id }
    fun dutyRows(dutyId: String): List<DutyEntry> = duty(dutyId)?.rows(dateEpochDay).orEmpty()
    fun peopleOf(entry: DutyEntry): List<Item> = entry.people.mapNotNull { id -> people.firstOrNull { it.id == id } }
    fun namesOf(entry: DutyEntry): List<String> = peopleOf(entry).map { it.name } + entry.others

    /** 這個人今天排在哪些勤務：(勤務, 第幾列, 列)。 */
    fun dutiesOf(personId: String): List<Triple<DutyList, Int, DutyEntry>> =
        duties.flatMap { d -> d.rows(dateEpochDay).mapIndexedNotNull { i, e -> if (personId in e.people) Triple(d, i, e) else null } }

    fun roster(id: String): Roster? = rosters.firstOrNull { it.id == id }

    fun list(ref: ListRef): List<Item> = when (ref) {
        ListRef.People -> people
        ListRef.Absence -> absenceTypes
        ListRef.Rosters -> rosters.map { Item(it.id, it.name) }
        ListRef.Duties -> duties.map { Item(it.id, it.name) }
        is ListRef.Tasks -> roster(ref.rosterId)?.tasks.orEmpty()
        is ListRef.Slots -> duty(ref.dutyId)?.slots.orEmpty()
    }

    fun nameOf(id: String): String =
        (people + absenceTypes + rosters.flatMap { it.tasks }).firstOrNull { it.id == id }?.name ?: ""

    /**
     * 打開 App 時：日期停在過去就跳到今天（先跳再升級，舊版的衛哨才會出現在今天），
     * 並清掉 60 天前的勤務表。
     */
    fun opened(today: Long): AppData {
        val d = if (dateEpochDay < today) copy(dateEpochDay = today) else this
        return d.migrated().let { m ->
            m.copy(duties = m.duties.map { it.copy(days = it.days.filterKeys { day -> day >= today - 60 }) })
        }
    }

    /** 讀取舊資料時升級：先轉換舊版固定三種編組，再套用新的預設。 */
    fun migrated(): AppData = fromLegacy().fromUndatedGuard().upgradeDefaults()

    /** 舊版的衛哨不分日期：時段變成衛哨的預設時段，已排的人算在目前日期。 */
    private fun fromUndatedGuard(): AppData {
        if (guardSlots == null && guard == null) return this
        val slots = guardSlots
        val assigned = guard.orEmpty()
        val next = duties.map { d ->
            if (d.id != GUARD_ID) d
            else {
                val withSlots = if (slots != null) d.copy(slots = slots.map { it.copy(name = shortTime(it.name), color = null) }) else d
                val rows = slots.orEmpty().map { DutyEntry(shortTime(it.name), assigned[it.id].orEmpty()) }
                if (rows.any { !it.isEmpty }) withSlots.copy(days = withSlots.days + (dateEpochDay to rows)) else withSlots
            }
        }
        return copy(duties = next, guardSlots = null, guard = null)
    }

    /**
     * 只改還是舊預設、使用者沒動過的部分：
     * 操課的舊預設項目拿掉、射擊加上佈置靶場勤務、衛哨整點時段去掉分鐘。
     */
    private fun upgradeDefaults(): AppData = copy(
        rosters = rosters.map { r ->
            when {
                r.id == "r-drill" && r.tasks == OLD_DRILL -> r.copy(tasks = emptyList(), assign = emptyMap())
                r.id == "r-shoot" && r.tasks == WAVES -> r.copy(tasks = listOf(RANGE_SETUP) + WAVES)
                else -> r
            }
        },
        duties = duties.map { d -> d.copy(slots = d.slots.map { it.copy(name = shortTime(it.name)) }) },
    )

    /** 舊版資料（操課／射擊／週保養三種固定編組）轉成新的編組清單。 */
    private fun fromLegacy(): AppData {
        if (listOf(mode, drillTasks, shootTasks, maintTasks, drillAssign, shootAssign, maintAssign).all { it == null }) return this
        fun Roster.from(t: List<Item>?, a: Map<String, String>?) = copy(tasks = t ?: tasks, assign = a ?: assign)
        // 舊版沒有 shootTasks 時，以舊的預設波次為準（之後 upgradeDefaults 會補上佈置靶場勤務）
        val legacyShoot = shootTasks ?: WAVES
        val next = rosters.map {
            when (it.id) {
                "r-drill" -> it.from(drillTasks ?: OLD_DRILL, drillAssign)
                "r-shoot" -> it.from(legacyShoot, shootAssign)
                "r-maint" -> it.from(maintTasks, maintAssign)
                else -> it
            }
        }
        val cur = when (mode) {
            "SHOOT" -> "r-shoot"
            "MAINT" -> "r-maint"
            else -> "r-drill"
        }
        return copy(
            rosters = next, currentId = cur, mode = null,
            drillTasks = null, shootTasks = null, maintTasks = null,
            drillAssign = null, shootAssign = null, maintAssign = null,
        )
    }

    // ---------- 編組操作 ----------

    private fun updateRoster(id: String, f: (Roster) -> Roster) =
        copy(rosters = rosters.map { if (it.id == id) f(it) else it })

    private fun withAssign(map: Map<String, String>) =
        current?.let { c -> updateRoster(c.id) { if (isPm) it.copy(pmAssign = map) else it.copy(assign = map) } } ?: this

    /** 這些人不在營：從所有編組、以及算事故的勤務（餐勤）拿掉。 */
    private fun release(ids: Set<String>) = copy(
        rosters = rosters.map { it.copy(assign = it.assign - ids, pmAssign = it.pmAssign - ids) },
        duties = duties.map { d ->
            // 衛哨等跟事故分開算：請假的人衛哨照留；只有本身算事故的勤務（餐勤）才拿掉，避免重複算
            if (!d.countsAsAbsence) return@map d
            val today = d.days[dateEpochDay] ?: return@map d
            d.copy(days = d.days + (dateEpochDay to today.map { e -> e.copy(people = e.people.filter { it !in ids }) }))
        },
    )

    /** 從名單刪除的人：所有日期的勤務都拿掉。 */
    private fun purgeDuties(id: String) = copy(
        duties = duties.map { d -> d.copy(days = d.days.mapValues { (_, rows) -> rows.map { it.copy(people = it.people - id) } }) },
    )

    fun select(rosterId: String): AppData = copy(currentId = rosterId)

    /** 還沒看過的更新內容（新安裝不顯示）。 */
    val unseenReleases: List<Release> get() =
        if (seenVersion == CURRENT_RELEASE.version) emptyList() else releasesSince(seenVersion)

    fun markSeen(): AppData = copy(seenVersion = CURRENT_RELEASE.version)

    fun setPm(pm: Boolean): AppData = copy(pm = pm)

    /** 切換某種編組分不分上下午；改成不分時以上午的分配為準。 */
    fun setSplit(rosterId: String, on: Boolean): AppData =
        updateRoster(rosterId) { it.copy(split = on) }.copy(pm = if (on) pm else false)

    /** 下午照上午排。 */
    fun copyAmToPm(): AppData = current?.let { c -> updateRoster(c.id) { it.copy(pmAssign = it.assign) } } ?: this

    fun setColor(personId: String, color: String?): AppData =
        copy(people = people.map { if (it.id == personId) it.copy(color = color) else it })

    /** 事故名單改成 selected：被選的人移入此事故（從編組和餐勤移除，衛哨不動），沒被選的人回到在營。 */
    fun setAbsenceMembers(typeId: String, selected: Set<String>): AppData =
        release(selected).copy(absences = absences.filterValues { it != typeId } + selected.associateWith { typeId })

    fun markAbsent(personId: String, typeId: String?): AppData =
        if (typeId == null) copy(absences = absences - personId)
        else release(setOf(personId)).copy(absences = absences + (personId to typeId))

    /** 項目名單改成 selected（只會套用在在營人員上）。 */
    fun setTaskMembers(taskId: String, selected: Set<String>): AppData {
        val presentIds = present.map { it.id }.toSet()
        val keep = assign.filterValues { it != taskId }
        return withAssign(keep + (selected intersect presentIds).associateWith { taskId })
    }

    fun assignOne(personId: String, taskId: String?): AppData =
        withAssign(if (taskId == null) assign - personId else assign + (personId to taskId))

    /**
     * 把還沒分配的人平均分到 targetTaskIds：每次都補到目前人數最少的項目，
     * 人數一樣時照清單順序。已經分好的人不動。
     */
    fun autoDistribute(targetTaskIds: List<String>): AppData {
        val targets = tasks.filter { it.id in targetTaskIds }
        if (targets.isEmpty()) return this
        val counts = targets.associate { t -> t.id to membersOf(t.id).size }.toMutableMap()
        val next = assign.toMutableMap()
        for (p in unassigned) {
            val pick = targets.minBy { counts.getValue(it.id) }
            next[p.id] = pick.id
            counts[pick.id] = counts.getValue(pick.id) + 1
        }
        return withAssign(next)
    }

    fun setAutoJoin(on: Boolean): AppData = copy(autoJoin = on)

    fun setSeparator(s: String): AppData = copy(separator = s.trim())

    fun clearAssign(): AppData = withAssign(emptyMap())
    fun clearAbsences(): AppData = copy(absences = emptyMap())

    private fun updateDuty(id: String, f: (DutyList) -> DutyList) = copy(duties = duties.map { if (it.id == id) f(it) else it })

    /** 改今天某種勤務的所有列（第一次改時，從預設時段建立今天的表）。 */
    private fun updateRows(dutyId: String, f: (List<DutyEntry>) -> List<DutyEntry>) =
        updateDuty(dutyId) { d -> d.copy(days = d.days + (dateEpochDay to f(d.rows(dateEpochDay)))) }

    /** 某一列改成這些人（名單內照名單順序；名單外的名字另外保留）。 */
    fun setDutyRow(dutyId: String, index: Int, label: String, selected: Set<String>, others: List<String>): AppData =
        updateRows(dutyId) { rows ->
            if (index !in rows.indices) rows
            else rows.toMutableList().also {
                it[index] = DutyEntry(label.trim().ifEmpty { rows[index].label }, people.map { p -> p.id }.filter { id -> id in selected }, others)
            }
        }

    /** 點某人的勤務：衛哨不影響事故；餐勤本身算事故，所以會取代原本的事故。 */
    fun togglePersonDuty(dutyId: String, index: Int, personId: String): AppData =
        (if (duty(dutyId)?.countsAsAbsence == true) markAbsent(personId, null) else this).toggleDuty(dutyId, index, personId)

    fun toggleDuty(dutyId: String, index: Int, personId: String): AppData = updateRows(dutyId) { rows ->
        rows.mapIndexed { i, e ->
            if (i != index) e
            else if (personId in e.people) e.copy(people = e.people - personId)
            else e.copy(people = people.map { it.id }.filter { it in e.people || it == personId })
        }
    }

    fun addDutyRow(dutyId: String, label: String, selected: Set<String> = emptySet(), others: List<String> = emptyList()): AppData =
        if (label.isBlank() || duty(dutyId)?.isSingle == true) this
        else updateRows(dutyId) { it + DutyEntry(label.trim(), people.map { p -> p.id }.filter { id -> id in selected }, others) }

    fun removeDutyRow(dutyId: String, index: Int): AppData = updateRows(dutyId) { rows -> rows.filterIndexed { i, _ -> i != index } }

    /** 今天的勤務表回到預設的空白時段。 */
    fun clearDutyDay(dutyId: String? = null): AppData =
        copy(duties = duties.map { d -> if (dutyId == null || d.id == dutyId) d.copy(days = d.days - dateEpochDay) else d })

    /** 貼上的整週名單：有出現的日期整天換成新的內容。 */
    fun setDutyAsAbsence(dutyId: String, on: Boolean): AppData = updateDuty(dutyId) { it.copy(asAbsence = on) }

    /** 分不分時段。改成不分時，已經排的日期會把各時段的人合成一列。 */
    fun setDutyTimed(dutyId: String, on: Boolean): AppData = updateDuty(dutyId) { it.copy(timed = on) }

    fun importDuty(dutyId: String, parsed: Map<Long, List<DutyEntry>>): AppData = updateDuty(dutyId) { it.copy(days = it.days + parsed) }

    // ---------- 清單管理 ----------

    private fun withList(ref: ListRef, list: List<Item>): AppData = when (ref) {
        ListRef.People -> copy(people = list)
        ListRef.Absence -> copy(absenceTypes = list)
        // 勤務清單：保留原本的時段與每天的內容
        ListRef.Duties -> copy(duties = list.map { item -> duty(item.id)?.copy(name = item.name) ?: DutyList(item.id, item.name) })
        is ListRef.Slots -> updateDuty(ref.dutyId) { it.copy(slots = list) }
        // 編組清單：保留原本的項目與分配，只更新名字、順序；新的編組從空白開始
        ListRef.Rosters -> copy(rosters = list.map { item -> roster(item.id)?.copy(name = item.name) ?: Roster(item.id, item.name) })
        is ListRef.Tasks -> updateRoster(ref.rosterId) { it.copy(tasks = list) }
    }

    private fun normalize(ref: ListRef, name: String) = if (ref == ListRef.Rosters) rosterName(name) else name.trim()

    /** 一次加入多個名字，重複的略過。回傳 (新資料, 實際加入數)。 */
    fun addNames(ref: ListRef, raw: String): Pair<AppData, Int> {
        val existing = list(ref).map { it.name }.toMutableSet()
        val added = parseNames(raw).map { normalize(ref, it) }.filter { existing.add(it) }.map { Item(newId(), it) }
        return withList(ref, list(ref) + added) to added.size
    }

    fun rename(ref: ListRef, id: String, name: String): AppData {
        val n = normalize(ref, name)
        if (n.isEmpty()) return this
        return withList(ref, list(ref).map { if (it.id == id) it.copy(name = n) else it })
    }

    fun move(ref: ListRef, id: String, delta: Int): AppData {
        val l = list(ref).toMutableList()
        val i = l.indexOfFirst { it.id == id }
        val j = i + delta
        if (i < 0 || j !in l.indices) return this
        l.add(j, l.removeAt(i))
        return withList(ref, l)
    }

    /** 刪除時一併清掉相關的事故與分配。編組至少要留一種。 */
    fun remove(ref: ListRef, id: String): AppData {
        if (ref == ListRef.Rosters && rosters.size <= 1) return this
        val d = withList(ref, list(ref).filter { it.id != id })
        return when (ref) {
            ListRef.People -> d.release(setOf(id)).purgeDuties(id).copy(absences = absences - id)
            ListRef.Absence -> d.copy(absences = absences.filterValues { it != id })
            ListRef.Duties, is ListRef.Slots -> d
            ListRef.Rosters -> if (currentId == id) d.copy(currentId = d.rosters.first().id) else d
            is ListRef.Tasks -> d.updateRoster(ref.rosterId) { r ->
                r.copy(assign = r.assign.filterValues { it != id }, pmAssign = r.pmAssign.filterValues { it != id })
            }
        }
    }

    // ---------- 輸出文字 ----------

    fun toText(): String = buildString {
        append("${mmdd(date)}（${weekday(date)}） $title")
        appendLine()
        append("實到：$actual　應到：$expected　事故：$absentCount")

        // 事故：請假、公差等，加上算事故的勤務（餐勤）
        val absentGroups = absenceTypes.map { it.name to absentOf(it.id) }.filter { it.second.isNotEmpty() } +
            dutyAbsences.map { (d, ps) -> d.name to ps }
        if (absentGroups.isNotEmpty()) {
            appendLine()
            for ((t, ps) in absentGroups) {
                appendLine()
                append("$t（${ps.size}）：${ps.joinToString("、") { it.name }}")
            }
        }

        // 上下午都沒有另外指派項目時，兩邊一模一樣，列一次就好
        val anyTask = listOf(false, true).any { unassignedOf(it).size < present.size }
        val halves = if (split && (anyTask || !autoJoin)) listOf("【上午】" to false, "【下午】" to true) else listOf("" to false)
        for ((header, half) in halves) {
            val a = assignOf(half)
            val taskGroups = tasks.map { t -> t to present.filter { a[it.id] == t.id } }.filter { it.second.isNotEmpty() }
            // 剩下的人自動列在編組名稱下（關掉時列為未分配）；剛好有同名的項目就合成一行
            val rest = if (autoJoin) autoName else "未分配"
            val auto = unassignedOf(half)
            val groups = taskGroups.map { (t, ps) -> t.name to ps }.toMutableList()
            if (auto.isNotEmpty()) {
                val i = groups.indexOfFirst { it.first == rest }
                if (i >= 0) groups[i] = rest to present.filter { it in groups[i].second || it in auto }
                else groups += rest to auto
            }
            if (groups.isEmpty()) continue
            appendLine()
            if (header.isNotEmpty()) {
                appendLine()
                append(header)
            }
            for ((name, ps) in groups) {
                appendLine()
                append("$name（${ps.size}）：${ps.joinToString("、") { it.name }}")
            }
        }

        // 衛哨等：每一種前面加分隔線（算事故的勤務已經列在事故裡）
        for (d in duties.filterNot { it.countsAsAbsence }) {
            val rows = dutyRows(d.id).filterNot { it.isEmpty }
            if (rows.isEmpty()) continue
            appendLine()
            if (separator.isBlank()) appendLine() else appendLine(separator)
            append("【${d.name}】")
            if (d.isSingle) {
                appendLine()
                append(namesOf(rows.first()).joinToString("、"))
                continue
            }
            for (e in rows) {
                appendLine()
                append("${e.label}：${namesOf(e).joinToString("、")}")
            }
        }
    }

    companion object {
        const val SAMPLE_NAMES = "陳志明、林建宏、黃俊傑、張家豪、李承翰、王冠宇、吳宗翰、劉彥廷、蔡宇軒、楊柏翰、" +
            "許哲瑋、鄭凱文、謝昀廷、郭子豪、洪偉倫、邱品睿、曾冠廷、廖育誠、賴俊宏、周柏宇"

        fun sample(): AppData = AppData().addNames(ListRef.People, SAMPLE_NAMES).first
    }
}

fun newId(): String = UUID.randomUUID().toString().take(8)

fun items(vararg names: String): List<Item> = names.mapIndexed { i, n -> Item("d$i-${n.hashCode()}", n) }

/** 用換行、逗號、頓號、分號分隔；名字中間的空白保留（例如「上兵 王小明」）。 */
fun parseNames(raw: String): List<String> =
    raw.split(Regex("[\\n\\r,，、;；]+")).map { it.trim() }.filter { it.isNotEmpty() }.distinct()

fun mmdd(d: LocalDate): String = "%02d/%02d".format(d.monthValue, d.dayOfMonth)

fun weekday(d: LocalDate): String = when (d.dayOfWeek!!) {
    DayOfWeek.MONDAY -> "一"
    DayOfWeek.TUESDAY -> "二"
    DayOfWeek.WEDNESDAY -> "三"
    DayOfWeek.THURSDAY -> "四"
    DayOfWeek.FRIDAY -> "五"
    DayOfWeek.SATURDAY -> "六"
    DayOfWeek.SUNDAY -> "日"
}
