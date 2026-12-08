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
    data object Guard : ListRef("guard", "衛哨時間", "個時段")
    data class Tasks(val rosterId: String) : ListRef("tasks:$rosterId", "項目", "項")

    companion object {
        val tabs = listOf(People, Absence, Rosters, Guard)
        fun parse(key: String): ListRef =
            tabs.firstOrNull { it.key == key } ?: if (key.startsWith("tasks:")) Tasks(key.removePrefix("tasks:")) else People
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
    val guardSlots: List<Item> = items(
        "06-08", "08-10", "10-12", "12-14", "14-16", "16-18",
        "18-20", "20-22", "22-24", "00-02", "02-04", "04-06",
    ),
    val dateEpochDay: Long = LocalDate.now().toEpochDay(),
    /** 人員 id → 事故類別 id */
    val absences: Map<String, String> = emptyMap(),
    /** 衛哨時段 id → 站哨人員 id（一個時段可以多人，一個人也可以站多班） */
    val guard: Map<String, List<String>> = emptyMap(),
    /** 目前在排下午（只在分上下午的編組有作用） */
    val pm: Boolean = false,

    // ---- 舊版（固定三種編組）留下的欄位，只在讀取舊資料時用，見 migrated() ----
    val mode: String? = null,
    val drillTasks: List<Item>? = null,
    val shootTasks: List<Item>? = null,
    val maintTasks: List<Item>? = null,
    val drillAssign: Map<String, String>? = null,
    val shootAssign: Map<String, String>? = null,
    val maintAssign: Map<String, String>? = null,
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

    val present: List<Item> get() = people.filter { it.id !in absences }
    val absentCount: Int get() = people.count { it.id in absences }
    val expected: Int get() = people.size
    val actual: Int get() = expected - absentCount

    fun absentOf(typeId: String): List<Item> = people.filter { absences[it.id] == typeId }
    fun membersOf(taskId: String): List<Item> = present.filter { assign[it.id] == taskId }
    /** 還沒分配的人。編組沒有項目（例如操課）時大家都參加，不算未分配。 */
    private fun unassignedOf(pm: Boolean): List<Item> {
        if (tasks.isEmpty()) return emptyList()
        val a = assignOf(pm)
        return present.filter { p -> a[p.id]?.let { t -> tasks.any { it.id == t } } != true }
    }
    val unassigned: List<Item> get() = unassignedOf(pm)

    /** 送出前檢查：每個時段還沒分配的人，例如 [("上午", […]), ("下午", […])]。 */
    val missing: List<Pair<String, List<Item>>> get() =
        (if (split) listOf("上午" to unassignedOf(false), "下午" to unassignedOf(true)) else listOf("" to unassignedOf(false)))
            .filter { it.second.isNotEmpty() }

    /** 該時段站哨的人（照名單順序，事故的人不算）。 */
    fun guardOf(slotId: String): List<Item> {
        val ids = guard[slotId].orEmpty().toSet()
        return present.filter { it.id in ids }
    }
    fun guardSlotsOf(personId: String): List<Item> = guardSlots.filter { personId in guard[it.id].orEmpty() }

    fun roster(id: String): Roster? = rosters.firstOrNull { it.id == id }

    fun list(ref: ListRef): List<Item> = when (ref) {
        ListRef.People -> people
        ListRef.Absence -> absenceTypes
        ListRef.Rosters -> rosters.map { Item(it.id, it.name) }
        ListRef.Guard -> guardSlots
        is ListRef.Tasks -> roster(ref.rosterId)?.tasks.orEmpty()
    }

    fun nameOf(id: String): String =
        (people + absenceTypes + rosters.flatMap { it.tasks } + guardSlots).firstOrNull { it.id == id }?.name ?: ""

    /** 讀取舊資料時升級：先轉換舊版固定三種編組，再套用新的預設。 */
    fun migrated(): AppData = fromLegacy().upgradeDefaults()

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
        guardSlots = guardSlots.map { it.copy(name = shortTime(it.name)) },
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

    /** 這些人不在營：從所有編組和衛哨中拿掉。 */
    private fun release(ids: Set<String>) = copy(
        rosters = rosters.map { it.copy(assign = it.assign - ids, pmAssign = it.pmAssign - ids) },
        guard = guard.mapValues { (_, l) -> l.filter { it !in ids } },
    )

    fun select(rosterId: String): AppData = copy(currentId = rosterId)

    fun setPm(pm: Boolean): AppData = copy(pm = pm)

    /** 切換某種編組分不分上下午；改成不分時以上午的分配為準。 */
    fun setSplit(rosterId: String, on: Boolean): AppData =
        updateRoster(rosterId) { it.copy(split = on) }.copy(pm = if (on) pm else false)

    /** 下午照上午排。 */
    fun copyAmToPm(): AppData = current?.let { c -> updateRoster(c.id) { it.copy(pmAssign = it.assign) } } ?: this

    fun setColor(personId: String, color: String?): AppData =
        copy(people = people.map { if (it.id == personId) it.copy(color = color) else it })

    /** 事故名單改成 selected：被選的人移入此事故（從工作與衛哨中移除），沒被選的人回到在營。 */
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

    fun clearAssign(): AppData = withAssign(emptyMap())
    fun clearAbsences(): AppData = copy(absences = emptyMap())

    /** 衛哨時段的人改成 selected（只收在營人員，照名單順序）。 */
    fun setGuardMembers(slotId: String, selected: Set<String>): AppData {
        val ids = present.map { it.id }.filter { it in selected }
        return copy(guard = if (ids.isEmpty()) guard - slotId else guard + (slotId to ids))
    }

    fun toggleGuard(slotId: String, personId: String): AppData {
        val cur = guard[slotId].orEmpty().toSet()
        return setGuardMembers(slotId, if (personId in cur) cur - personId else cur + personId)
    }

    fun clearGuard(): AppData = copy(guard = emptyMap())

    // ---------- 清單管理 ----------

    private fun withList(ref: ListRef, list: List<Item>): AppData = when (ref) {
        ListRef.People -> copy(people = list)
        ListRef.Absence -> copy(absenceTypes = list)
        ListRef.Guard -> copy(guardSlots = list)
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
            ListRef.People -> d.release(setOf(id)).copy(absences = absences - id)
            ListRef.Absence -> d.copy(absences = absences.filterValues { it != id })
            ListRef.Guard -> d.copy(guard = guard - id)
            ListRef.Rosters -> if (currentId == id) d.copy(currentId = d.rosters.first().id) else d
            is ListRef.Tasks -> d.updateRoster(ref.rosterId) { r ->
                r.copy(assign = r.assign.filterValues { it != id }, pmAssign = r.pmAssign.filterValues { it != id })
            }
        }
    }

    // ---------- 輸出文字 ----------

    fun toText(): String = buildString {
        appendLine("${mmdd(date)} $title")
        append("實到：$actual　應到：$expected　事故：$absentCount")

        val absentGroups = absenceTypes.map { it to absentOf(it.id) }.filter { it.second.isNotEmpty() }
        if (absentGroups.isNotEmpty()) {
            appendLine()
            appendLine()
            append("【事故】")
            for ((t, ps) in absentGroups) {
                appendLine()
                append("${t.name}（${ps.size}）：${ps.joinToString("、") { it.name }}")
            }
        }

        val halves = if (split) listOf("【上午】" to false, "【下午】" to true) else listOf("【編組】" to false)
        for ((header, half) in halves) {
            val a = assignOf(half)
            val taskGroups = tasks.map { t -> t to present.filter { a[it.id] == t.id } }.filter { it.second.isNotEmpty() }
            val left = unassignedOf(half)
            if (taskGroups.isEmpty() && left.isEmpty()) continue
            appendLine()
            appendLine()
            append(header)
            for ((t, ps) in taskGroups) {
                appendLine()
                append("${t.name}（${ps.size}）：${ps.joinToString("、") { it.name }}")
            }
            if (left.isNotEmpty()) {
                appendLine()
                append("未分配（${left.size}）：${left.joinToString("、") { it.name }}")
            }
        }

        val guardGroups = guardSlots.map { it to guardOf(it.id) }.filter { it.second.isNotEmpty() }
        if (guardGroups.isNotEmpty()) {
            appendLine()
            appendLine()
            append("【衛哨】")
            for ((t, ps) in guardGroups) {
                appendLine()
                append("${t.name}：${ps.joinToString("、") { it.name }}")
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
