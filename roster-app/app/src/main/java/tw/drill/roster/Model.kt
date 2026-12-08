package tw.drill.roster

import kotlinx.serialization.Serializable
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.UUID

@Serializable
enum class Mode(val label: String, val itemTitle: String) {
    DRILL("操課編組", "操課項目"),
    SHOOT("射擊編組", "射擊波次"),
    MAINT("週保養編組", "保養項目"),
}

/** 人員、事故類別、工作項目都用同一種結構：固定 id + 可改的名字。 */
@Serializable
data class Item(val id: String, val name: String)

/** 設定頁的清單。 */
enum class ListKind(val title: String, val unit: String) {
    PEOPLE("人員", "人"),
    ABSENCE("事故", "項"),
    DRILL("操課項目", "項"),
    SHOOT("射擊波次", "波"),
    MAINT("保養項目", "項"),
    GUARD("衛哨時間", "個時段"),
}

@Serializable
data class AppData(
    val people: List<Item> = emptyList(),
    val absenceTypes: List<Item> = items("休假", "輪休", "公差", "病假", "事假", "外訓", "住院"),
    val drillTasks: List<Item> = items("體能訓練", "基本教練", "射擊預習", "戰鬥教練", "衛哨勤務", "公差勤務"),
    val shootTasks: List<Item> = items("第一波", "第二波", "第三波", "第四波"),
    val maintTasks: List<Item> = items("武器保養", "車輛保養", "通信裝備保養", "寢室內務", "環境整理", "庫房整理"),
    val guardSlots: List<Item> = items(
        "0600-0800", "0800-1000", "1000-1200", "1200-1400", "1400-1600", "1600-1800",
        "1800-2000", "2000-2200", "2200-2400", "0000-0200", "0200-0400", "0400-0600",
    ),
    val dateEpochDay: Long = LocalDate.now().toEpochDay(),
    val mode: Mode = Mode.DRILL,
    /** 人員 id → 事故類別 id */
    val absences: Map<String, String> = emptyMap(),
    /** 人員 id → 工作項目 id（操課、射擊、保養各一份，切換不會互相覆蓋） */
    val drillAssign: Map<String, String> = emptyMap(),
    val shootAssign: Map<String, String> = emptyMap(),
    val maintAssign: Map<String, String> = emptyMap(),
    /** 衛哨時段 id → 站哨人員 id（一個時段可以多人，一個人也可以站多班） */
    val guard: Map<String, List<String>> = emptyMap(),
) {
    val date: LocalDate get() = LocalDate.ofEpochDay(dateEpochDay)
    val tasks: List<Item> get() = when (mode) {
        Mode.DRILL -> drillTasks
        Mode.SHOOT -> shootTasks
        Mode.MAINT -> maintTasks
    }
    val assign: Map<String, String> get() = when (mode) {
        Mode.DRILL -> drillAssign
        Mode.SHOOT -> shootAssign
        Mode.MAINT -> maintAssign
    }
    val taskKind: ListKind get() = when (mode) {
        Mode.DRILL -> ListKind.DRILL
        Mode.SHOOT -> ListKind.SHOOT
        Mode.MAINT -> ListKind.MAINT
    }

    val present: List<Item> get() = people.filter { it.id !in absences }
    val absentCount: Int get() = people.count { it.id in absences }
    val expected: Int get() = people.size
    val actual: Int get() = expected - absentCount

    fun absentOf(typeId: String): List<Item> = people.filter { absences[it.id] == typeId }
    fun membersOf(taskId: String): List<Item> = present.filter { assign[it.id] == taskId }
    val unassigned: List<Item> get() = present.filter { p -> assign[p.id]?.let { t -> tasks.any { it.id == t } } != true }

    /** 該時段站哨的人（照名單順序，事故的人不算）。 */
    fun guardOf(slotId: String): List<Item> {
        val ids = guard[slotId].orEmpty().toSet()
        return present.filter { it.id in ids }
    }
    fun guardSlotsOf(personId: String): List<Item> = guardSlots.filter { personId in guard[it.id].orEmpty() }

    fun list(kind: ListKind): List<Item> = when (kind) {
        ListKind.PEOPLE -> people
        ListKind.ABSENCE -> absenceTypes
        ListKind.DRILL -> drillTasks
        ListKind.SHOOT -> shootTasks
        ListKind.MAINT -> maintTasks
        ListKind.GUARD -> guardSlots
    }

    fun nameOf(id: String): String =
        (people + absenceTypes + drillTasks + shootTasks + maintTasks + guardSlots).firstOrNull { it.id == id }?.name ?: ""

    // ---------- 編組操作 ----------

    private fun withAssign(map: Map<String, String>) = when (mode) {
        Mode.DRILL -> copy(drillAssign = map)
        Mode.SHOOT -> copy(shootAssign = map)
        Mode.MAINT -> copy(maintAssign = map)
    }

    /** 這些人不在營：從所有編組和衛哨中拿掉。 */
    private fun release(ids: Set<String>) = copy(
        drillAssign = drillAssign - ids,
        shootAssign = shootAssign - ids,
        maintAssign = maintAssign - ids,
        guard = guard.mapValues { (_, l) -> l.filter { it !in ids } },
    )

    /** 事故名單改成 selected：被選的人移入此事故（從工作與衛哨中移除），沒被選的人回到在營。 */
    fun setAbsenceMembers(typeId: String, selected: Set<String>): AppData =
        release(selected).copy(absences = absences.filterValues { it != typeId } + selected.associateWith { typeId })

    fun markAbsent(personId: String, typeId: String?): AppData =
        if (typeId == null) copy(absences = absences - personId)
        else release(setOf(personId)).copy(absences = absences + (personId to typeId))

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

    /** 工作名單改成 selected（只會套用在在營人員上）。 */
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

    // ---------- 清單管理 ----------

    private fun withList(kind: ListKind, list: List<Item>) = when (kind) {
        ListKind.PEOPLE -> copy(people = list)
        ListKind.ABSENCE -> copy(absenceTypes = list)
        ListKind.DRILL -> copy(drillTasks = list)
        ListKind.SHOOT -> copy(shootTasks = list)
        ListKind.MAINT -> copy(maintTasks = list)
        ListKind.GUARD -> copy(guardSlots = list)
    }

    /** 一次加入多個名字，重複的略過。回傳 (新資料, 實際加入數)。 */
    fun addNames(kind: ListKind, raw: String): Pair<AppData, Int> {
        val existing = list(kind).map { it.name }.toMutableSet()
        val added = parseNames(raw).filter { existing.add(it) }.map { Item(newId(), it) }
        return withList(kind, list(kind) + added) to added.size
    }

    fun rename(kind: ListKind, id: String, name: String): AppData {
        val n = name.trim()
        if (n.isEmpty()) return this
        return withList(kind, list(kind).map { if (it.id == id) it.copy(name = n) else it })
    }

    fun move(kind: ListKind, id: String, delta: Int): AppData {
        val l = list(kind).toMutableList()
        val i = l.indexOfFirst { it.id == id }
        val j = i + delta
        if (i < 0 || j !in l.indices) return this
        l.add(j, l.removeAt(i))
        return withList(kind, l)
    }

    /** 刪除時一併清掉相關的事故與分配。 */
    fun remove(kind: ListKind, id: String): AppData {
        val d = withList(kind, list(kind).filter { it.id != id })
        return when (kind) {
            ListKind.PEOPLE -> d.release(setOf(id)).copy(absences = absences - id)
            ListKind.ABSENCE -> d.copy(absences = absences.filterValues { it != id })
            ListKind.DRILL -> d.copy(drillAssign = drillAssign.filterValues { it != id })
            ListKind.SHOOT -> d.copy(shootAssign = shootAssign.filterValues { it != id })
            ListKind.MAINT -> d.copy(maintAssign = maintAssign.filterValues { it != id })
            ListKind.GUARD -> d.copy(guard = guard - id)
        }
    }

    // ---------- 輸出文字 ----------

    fun toText(): String = buildString {
        appendLine("${mmdd(date)} ${mode.label}")
        append("實到：${actual}員　應到：${expected}員　事故：${absentCount}員")

        val absentGroups = absenceTypes.map { it to absentOf(it.id) }.filter { it.second.isNotEmpty() }
        if (absentGroups.isNotEmpty()) {
            appendLine()
            appendLine()
            append("【事故】")
            for ((t, ps) in absentGroups) {
                appendLine()
                append("${t.name}（${ps.size}員）：${ps.joinToString("、") { it.name }}")
            }
        }

        val taskGroups = tasks.map { it to membersOf(it.id) }.filter { it.second.isNotEmpty() }
        val left = unassigned
        if (taskGroups.isNotEmpty() || left.isNotEmpty()) {
            appendLine()
            appendLine()
            append("【編組】")
            for ((t, ps) in taskGroups) {
                appendLine()
                append("${t.name}（${ps.size}員）：${ps.joinToString("、") { it.name }}")
            }
            if (left.isNotEmpty()) {
                appendLine()
                append("未分配（${left.size}員）：${left.joinToString("、") { it.name }}")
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
        fun sample(): AppData {
            val d = AppData()
            val names = "陳志明、林建宏、黃俊傑、張家豪、李承翰、王冠宇、吳宗翰、劉彥廷、蔡宇軒、楊柏翰、" +
                "許哲瑋、鄭凱文、謝昀廷、郭子豪、洪偉倫、邱品睿、曾冠廷、廖育誠、賴俊宏、周柏宇"
            return d.addNames(ListKind.PEOPLE, names).first
        }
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
