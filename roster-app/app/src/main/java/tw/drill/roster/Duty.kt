package tw.drill.roster

import kotlinx.serialization.Serializable
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import kotlin.math.abs

/**
 * 勤務表的一列：時段（例如「06-08」「早餐」）＋人員。
 * people 是名單裡的人（id）；others 是貼上時名單裡找不到的名字，原樣保留。
 */
@Serializable
data class DutyEntry(
    val label: String,
    val people: List<String> = emptyList(),
    val others: List<String> = emptyList(),
) {
    val isEmpty: Boolean get() = people.isEmpty() && others.isEmpty()
}

/**
 * 一種勤務（衛哨、餐勤…）。slots 是預設時段；days 存每天實際排的內容，
 * 某天還沒排就用 slots 當空白表格。
 */
@Serializable
data class DutyList(
    val id: String,
    val name: String,
    val slots: List<Item> = emptyList(),
    val days: Map<Long, List<DutyEntry>> = emptyMap(),
    /** 排到的人算事故（例如餐勤）。null＝照預設：只有餐勤算。 */
    val asAbsence: Boolean? = null,
    /** 分時段（衛哨分 06-08…）。null＝照預設：餐勤不分，其他分。 */
    val timed: Boolean? = null,
) {
    /** 不分時段：每天只有一列（名稱就是勤務名稱），直接列人。 */
    val isSingle: Boolean get() = !(timed ?: (id != MEAL_ID))

    fun rows(day: Long): List<DutyEntry> {
        if (isSingle) {
            // 不分時段：當天所有列合成一列（舊資料的早午晚餐也合起來）
            val all = days[day].orEmpty()
            return listOf(DutyEntry(name, all.flatMap { it.people }.distinct(), all.flatMap { it.others }.distinct()))
        }
        return days[day] ?: slots.map { DutyEntry(it.name) }
    }
    /** 算事故：排到的人不在實到裡、不用分配編組，複製時列在事故。 */
    val countsAsAbsence: Boolean get() = asAbsence ?: (id == MEAL_ID)
}

const val GUARD_ID = "duty-guard"
const val MEAL_ID = "duty-meal"

fun defaultDuties(): List<DutyList> = listOf(
    DutyList(
        GUARD_ID, "衛哨",
        items("06-08", "08-10", "10-12", "12-14", "14-16", "16-18", "18-20", "20-22", "22-24", "00-02", "02-04", "04-06"),
    ),
    DutyList(MEAL_ID, "餐勤"),
)

/** 分隔線預設樣式；空字串代表只空一行。 */
val SEPARATORS = listOf("—————————", "-------------------", "＝＝＝＝＝＝＝＝", "＊＊＊＊＊＊＊＊", "・・・・・・・・・", "")
val DEFAULT_SEPARATOR = SEPARATORS.first()

// ---------------------------------------------------------------------------
// 貼上整週名單的解析
// ---------------------------------------------------------------------------

/** 解析結果：每天的勤務列，加上看不懂而略過的行。 */
data class ParsedDuty(val days: Map<Long, List<DutyEntry>>, val skipped: List<String>) {
    val entryCount: Int get() = days.values.sumOf { it.size }
}

private val WEEKDAYS = mapOf(
    '一' to DayOfWeek.MONDAY, '二' to DayOfWeek.TUESDAY, '三' to DayOfWeek.WEDNESDAY, '四' to DayOfWeek.THURSDAY,
    '五' to DayOfWeek.FRIDAY, '六' to DayOfWeek.SATURDAY, '日' to DayOfWeek.SUNDAY, '天' to DayOfWeek.SUNDAY,
    '1' to DayOfWeek.MONDAY, '2' to DayOfWeek.TUESDAY, '3' to DayOfWeek.WEDNESDAY, '4' to DayOfWeek.THURSDAY,
    '5' to DayOfWeek.FRIDAY, '6' to DayOfWeek.SATURDAY, '7' to DayOfWeek.SUNDAY,
)

/** 12/8、12/08、12月8日、12.8 */
private val DATE = Regex("""(?<!\d)(\d{1,2})\s*(?:/|月|\.)\s*(\d{1,2})(?!\d)\s*日?""")
/** 星期一、週一、禮拜一、(一)、（一） */
private val WEEKDAY = Regex("""(?:星期|週|周|禮拜|礼拜)([一二三四五六日天1-7])|[（(]([一二三四五六日天])[）)]""")
/** 0600-0800、06-08、6~8、06:00-08:00、2200至2400 */
private val TIME = Regex("""(?<!\d)(\d{1,2})(?::?(\d{2}))?\s*[-~～－—–至到]\s*(\d{1,2})(?::?(\d{2}))?(?!\d)""")
private val MEALS = listOf("早餐", "午餐", "晚餐", "宵夜", "消夜", "早點", "午點")
private val SHORT_MEALS = mapOf('早' to "早餐", '午' to "午餐", '晚' to "晚餐")
private val SPLIT = Regex("""[\s、，,／/；;：:＋+&＆|｜]+""")
private val CJK_NAME = Regex("""^[一-鿿]{2,4}$""")
private val STOP = setOf(
    "衛哨", "餐勤", "名單", "時間", "人員", "勤務", "日期", "時段", "班表", "輪值", "值星", "編組", "本週", "下週",
    "星期", "上午", "下午", "晚上", "早上", "中午", "夜間", "哨所", "正哨", "副哨", "安全士官", "備註", "注意",
    // 階級、職稱：常寫在名字前面
    "二兵", "一兵", "上兵", "下士", "中士", "上士", "士長", "士官長", "少尉", "中尉", "上尉", "少校", "中校", "上校",
    "班長", "副班長", "排長", "副排長", "連長", "副連長", "輔導長", "值星官", "大門", "營門", "彈藥庫", "庫房",
)

/** 這些字結尾的通常是哨所、表格名稱，不是人名（大門哨、衛哨表…）。 */
private const val NOT_NAME_END = "哨表勤組餐班"

private fun two(n: Int) = "%02d".format(n)

/** 時間範圍統一寫法：整點只寫小時（06-08），不是整點寫完整（0630-0830）。 */
private fun timeLabel(m: MatchResult): String? {
    val (h1, m1, h2, m2) = m.destructured
    val a = h1.toInt(); val b = h2.toInt()
    val am = m1.ifEmpty { "00" }.toInt(); val bm = m2.ifEmpty { "00" }.toInt()
    if (a > 24 || b > 24 || am > 59 || bm > 59) return null
    return if (am == 0 && bm == 0) "${two(a)}-${two(b)}" else "${two(a)}${two(am)}-${two(b)}${two(bm)}"
}

/** 只有月日時，挑最接近 near 的年份。 */
private fun nearestDate(month: Int, day: Int, near: LocalDate): LocalDate? =
    (near.year - 1..near.year + 1).mapNotNull { y -> runCatching { LocalDate.of(y, month, day) }.getOrNull() }
        .minByOrNull { abs(it.toEpochDay() - near.toEpochDay()) }

/**
 * 解析貼上的整週勤務表。支援常見寫法，例如：
 *
 *     12/8（一）
 *     0600-0800 王小明
 *     08-10 李大華、陳志明
 *     12/9 早餐：林建宏 午餐：黃俊傑
 *
 * 日期可以是 12/8、12月8日，或只寫星期幾（算在 near 那一週）；
 * 時段是時間範圍、餐別，或這種勤務原本就有的時段名稱；
 * 人員優先比對名單，名單外的 2～4 字中文名字也會保留。
 * 一行可以有好幾個時段；只有時段沒有人時，下一行的人算在這個時段。
 */
fun parseDuty(raw: String, people: List<Item>, slotNames: List<String>, near: LocalDate, single: String? = null): ParsedDuty {
    val byLength = people.filter { it.name.isNotBlank() }.sortedByDescending { it.name.length }
    val labels = (slotNames + MEALS).filter { it.isNotBlank() }.distinct().sortedByDescending { it.length }
    val weekStart = near.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    val out = linkedMapOf<Long, MutableList<DutyEntry>>()
    val skipped = mutableListOf<String>()
    var day = near.toEpochDay()
    var pending: String? = null // 上一行只有時段、還沒有人

    fun add(label: String, ids: List<String>, others: List<String>) {
        val list = out.getOrPut(day) { mutableListOf() }
        val i = list.indexOfFirst { it.label == label }
        if (i < 0) list += DutyEntry(label, ids.distinct(), others.distinct())
        else list[i] = list[i].copy(people = (list[i].people + ids).distinct(), others = (list[i].others + others).distinct())
    }

    /** 從一段文字找出人：先比對名單（長的名字優先），剩下的看像不像名字。 */
    fun names(text: String): Pair<List<String>, List<String>> {
        var rest = text
        val ids = mutableListOf<Pair<Int, String>>()
        for (p in byLength) {
            var at = rest.indexOf(p.name)
            while (at >= 0) {
                ids += at to p.id
                rest = rest.substring(0, at) + " ".repeat(p.name.length) + rest.substring(at + p.name.length)
                at = rest.indexOf(p.name)
            }
        }
        val others = rest.split(SPLIT).map { it.trim() }
            .filter { it.matches(CJK_NAME) && it !in STOP && it !in labels && it.last() !in NOT_NAME_END }
        return ids.sortedBy { it.first }.map { it.second } to others
    }

    for (rawLine in raw.lines()) {
        var line = rawLine.trim()
        if (line.isEmpty()) continue

        // 1. 日期／星期：改變目前的日期，並從這行拿掉
        val date = DATE.find(line)
        val wd = WEEKDAY.find(line)
        when {
            date != null -> nearestDate(date.groupValues[1].toInt(), date.groupValues[2].toInt(), near)?.let {
                day = it.toEpochDay(); pending = null
            }
            wd != null -> {
                val c = (wd.groupValues[1] + wd.groupValues[2]).first()
                WEEKDAYS[c]?.let { day = weekStart.with(TemporalAdjusters.nextOrSame(it)).toEpochDay(); pending = null }
            }
        }
        if (date != null) line = line.replaceRange(date.range, " ")
        WEEKDAY.find(line)?.let { line = line.replaceRange(it.range, " ") }
        line = line.trim()
        if (line.isEmpty()) continue

        // 不分時段（例如餐勤）：這行找到的人都算當天的
        if (single != null) {
            val (ids, others) = names(line)
            // 沒有名單裡的人、又有「備註」這類字的行，不當成名字（列在略過裡讓人看）
            val noise = ids.isEmpty() && line.split(SPLIT).any { it.trim() in STOP }
            when {
                noise -> if (others.isNotEmpty()) skipped += rawLine.trim()
                ids.isNotEmpty() || others.isNotEmpty() -> add(single, ids, others)
            }
            continue
        }

        // 2. 找出這行所有時段的位置
        val marks = mutableListOf<Pair<IntRange, String>>()
        TIME.findAll(line).forEach { m -> timeLabel(m)?.let { marks += m.range to it } }
        for (l in labels) {
            var from = 0
            while (true) {
                val at = line.indexOf(l, from)
                if (at < 0) break
                val r = at until at + l.length
                if (marks.none { it.first.first <= r.last && r.first <= it.first.last }) marks += r to l
                from = at + l.length
            }
        }
        // 單字「早／午／晚」只認在行首或前面是分隔符號、後面接冒號或空白
        Regex("""(?:^|[\s、，,])([早午晚])(?=[\s：:])""").findAll(line).forEach { m ->
            val r = m.groups[1]!!.range
            if (marks.none { it.first.first <= r.last && r.first <= it.first.last }) marks += r to SHORT_MEALS.getValue(m.groupValues[1].first())
        }
        marks.sortBy { it.first.first }

        if (marks.isEmpty()) {
            val (ids, others) = names(line)
            val label = pending
            if (label != null && (ids.isNotEmpty() || others.isNotEmpty())) add(label, ids, others)
            else if (ids.isEmpty() && others.isEmpty()) Unit // 標題之類的字，忽略
            else skipped += rawLine.trim()
            continue
        }

        // 3. 每個時段到下一個時段之間的文字就是這個時段的人
        marks.forEachIndexed { i, (range, label) ->
            val end = if (i + 1 < marks.size) marks[i + 1].first.first else line.length
            val (ids, others) = names(line.substring(range.last + 1, end))
            if (ids.isEmpty() && others.isEmpty()) {
                pending = label
                out.getOrPut(day) { mutableListOf() }.let { list -> if (list.none { it.label == label }) list += DutyEntry(label) }
            } else {
                pending = null
                add(label, ids, others)
            }
        }
        // 時段前面也有名字（例如「王小明 06-08」）：算在第一個時段
        val before = line.substring(0, marks.first().first.first)
        val (ids, others) = names(before)
        if (ids.isNotEmpty() || others.isNotEmpty()) add(marks.first().second, ids, others)
    }

    // 一整天都沒有人的時段不算
    val days = out.mapValues { (_, l) -> l.filterNot { it.isEmpty } }.filterValues { it.isNotEmpty() }
    return ParsedDuty(days, skipped)
}
