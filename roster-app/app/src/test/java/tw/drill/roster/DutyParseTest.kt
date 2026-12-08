package tw.drill.roster

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** 貼上整週衛哨、餐勤的解析。今天假設是 2026/12/08（二）。 */
class DutyParseTest {
    private val near = LocalDate.of(2026, 12, 8)
    private val people = listOf("王小明", "李大華", "陳志明", "林建宏", "黃俊傑", "王明", "王明輝")
        .mapIndexed { i, n -> Item("p$i", n) }
    private val guardSlots = defaultDuties().first { it.id == GUARD_ID }.slots.map { it.name }
    private val mealSlots = defaultDuties().first { it.id == MEAL_ID }.slots.map { it.name }

    private fun parse(text: String, slots: List<String> = guardSlots) = parseDuty(text, people, slots, near)
    private fun day(m: Int, d: Int) = LocalDate.of(2026, m, d).toEpochDay()
    private fun names(e: DutyEntry) = e.people.map { id -> people.first { it.id == id }.name } + e.others.map { "$it?" }

    /** 每天變成「06-08 王小明、李大華」這種字串，方便比對 */
    private fun ParsedDuty.show(): Map<String, List<String>> = days.toSortedMap().entries.associate { (k, v) ->
        val d = LocalDate.ofEpochDay(k)
        "${mmdd(d)}" to v.map { "${it.label} ${names(it).joinToString("、")}" }
    }

    @Test fun basicWeek() {
        val r = parse(
            """
            12/8（二）
            0600-0800 王小明
            08-10 李大華、陳志明

            12/9（三）
            06-08 林建宏
            """.trimIndent(),
        )
        assertEquals(
            mapOf("12/08" to listOf("06-08 王小明", "08-10 李大華、陳志明"), "12/09" to listOf("06-08 林建宏")),
            r.show(),
        )
        assertTrue(r.skipped.isEmpty())
        assertEquals(3, r.entryCount)
    }

    @Test fun weekdayOnlyMeansThisWeek() {
        val r = parse("星期一\n06-08 王小明\n週三\n06-08 李大華\n(日)\n06-08 陳志明\n禮拜五 08-10 林建宏")
        assertEquals(
            mapOf(
                "12/07" to listOf("06-08 王小明"),
                "12/09" to listOf("06-08 李大華"),
                "12/11" to listOf("08-10 林建宏"),
                "12/13" to listOf("06-08 陳志明"),
            ),
            r.show(),
        )
    }

    @Test fun manyDateFormats() {
        val r = parse("12月10日（四）06-08 王小明\n2026/12/11 06-08 李大華\n12.12 06-08 陳志明")
        assertEquals(
            mapOf("12/10" to listOf("06-08 王小明"), "12/11" to listOf("06-08 李大華"), "12/12" to listOf("06-08 陳志明")),
            r.show(),
        )
    }

    @Test fun manyTimeFormats() {
        val r = parse("06:00-08:00 王小明\n8~10 李大華\n2200至2400 陳志明\n0630-0830 林建宏\n14：00－16：00 黃俊傑".replace("：", ":"))
        assertEquals(
            listOf("06-08 王小明", "08-10 李大華", "22-24 陳志明", "0630-0830 林建宏", "14-16 黃俊傑"),
            r.show()["12/08"],
        )
    }

    @Test fun noDateMeansCurrentPage() {
        val r = parse("06-08 王小明")
        assertEquals(setOf(near.toEpochDay()), r.days.keys)
    }

    @Test fun mealsOnOneLine() {
        val r = parse("12/10 早餐：王小明 午餐：李大華、陳志明 晚餐：林建宏", mealSlots)
        assertEquals(listOf("早餐 王小明", "午餐 李大華、陳志明", "晚餐 林建宏"), r.show()["12/10"])
    }

    @Test fun shortMealNames() {
        val r = parse("12/10\n早：王小明\n午 李大華\n晚:陳志明", mealSlots)
        assertEquals(listOf("早餐 王小明", "午餐 李大華", "晚餐 陳志明"), r.show()["12/10"])
        // 「早上」不是早餐
        assertTrue(parse("早上集合", mealSlots).days.isEmpty())
    }

    @Test fun namesOnNextLine() {
        val r = parse("12/8\n06-08\n王小明 李大華\n08-10：\n陳志明")
        assertEquals(listOf("06-08 王小明、李大華", "08-10 陳志明"), r.show()["12/08"])
    }

    @Test fun nameBeforeTime() {
        assertEquals(listOf("06-08 王小明"), parse("王小明 06-08").show()["12/08"])
    }

    @Test fun unknownNamesAreKept() {
        val r = parse("06-08 王小明、張三豐\n08-10 趙子龍")
        assertEquals(listOf("06-08 王小明、張三豐?", "08-10 趙子龍?"), r.show()["12/08"])
    }

    @Test fun namesWithoutSeparators() {
        assertEquals(listOf("06-08 王小明、李大華"), parse("06-08王小明李大華").show()["12/08"])
    }

    @Test fun longestNameWins() {
        assertEquals(listOf("06-08 王明輝", "08-10 王明"), parse("06-08 王明輝\n08-10 王明").show()["12/08"])
    }

    @Test fun ranksAndPostsAreNotNames() {
        val r = parse("大門哨\n06-08 上兵王小明、班長 李大華\n08-10 大門哨 陳志明")
        assertEquals(listOf("06-08 王小明、李大華", "08-10 陳志明"), r.show()["12/08"])
        // 只有哨所名稱的行當作標題，直接略過
        assertTrue(r.skipped.isEmpty())
    }

    @Test fun repeatedSlotsMerge() {
        assertEquals(listOf("06-08 王小明、李大華"), parse("06-08 王小明\n06-08 李大華\n06-08 王小明").show()["12/08"])
    }

    @Test fun emptySlotsAndDaysAreDropped() {
        val r = parse("12/8\n06-08\n08-10\n12/9\n06-08 王小明")
        assertEquals(mapOf("12/09" to listOf("06-08 王小明")), r.show())
    }

    @Test fun pendingSlotDoesNotLeakIntoNextDay() {
        val r = parse("12/8\n06-08\n12/9\n王小明")
        assertTrue(r.days.isEmpty())
        assertEquals(listOf("王小明"), r.skipped)
    }

    @Test fun headersAndDecorationsAreIgnored() {
        val r = parse(
            """
            ===== 本週衛哨 =====
            【12/8（二）】
            ★06-08 王小明
            ------
            """.trimIndent(),
        )
        assertEquals(mapOf("12/08" to listOf("06-08 王小明")), r.show())
        assertTrue(r.skipped.isEmpty())
    }

    @Test fun tableWithTabs() {
        val r = parse("日期\t時段\t人員\n12/8\t06-08\t王小明\n12/8\t08-10\t李大華\n12/9\t06-08\t陳志明")
        assertEquals(
            mapOf("12/08" to listOf("06-08 王小明", "08-10 李大華"), "12/09" to listOf("06-08 陳志明")),
            r.show(),
        )
        assertTrue(r.skipped.isEmpty())
    }

    @Test fun yearWrapsToNearestDate() {
        val r = parseDuty("1/2 06-08 王小明\n12/31 06-08 李大華", people, guardSlots, LocalDate.of(2026, 12, 30))
        assertEquals(setOf(LocalDate.of(2027, 1, 2).toEpochDay(), LocalDate.of(2026, 12, 31).toEpochDay()), r.days.keys)
    }

    @Test fun customSlotNames() {
        val r = parse("12/8 大門：王小明 營區巡邏：李大華", listOf("大門", "營區巡邏"))
        assertEquals(listOf("大門 王小明", "營區巡邏 李大華"), r.show()["12/08"])
    }

    @Test fun invalidTimesAreNotSlots() {
        val r = parse("99-12 王小明")
        assertTrue(r.days.isEmpty())
        assertEquals(listOf("99-12 王小明"), r.skipped)
    }

    @Test fun realisticLineMessage() {
        val r = parse(
            """
            本週衛哨表
            12/7(一)
            06-08 王小明 08-10 李大華
            10-12 陳志明
            12/8(二)
            06-08 林建宏、黃俊傑
            22-24 王明輝
            12/9(三)
            00-02 王明
            備註：請準時交接
            """.trimIndent(),
        )
        assertEquals(
            mapOf(
                "12/07" to listOf("06-08 王小明", "08-10 李大華", "10-12 陳志明"),
                "12/08" to listOf("06-08 林建宏、黃俊傑", "22-24 王明輝"),
                "12/09" to listOf("00-02 王明"),
            ),
            r.show(),
        )
        // 備註、標題不是名字，直接略過
        assertTrue(r.skipped.isEmpty())
    }

    @Test fun singleListIgnoresMealsAndTimes() {
        val r = parseDuty(
            """
            本週餐勤
            12/8（二）王小明、李大華
            12/9（三）
            早餐 陳志明 午餐 林建宏
            1100-1300 黃俊傑
            備註：準時
            """.trimIndent(),
            people, emptyList(), near, single = "餐勤",
        )
        assertEquals(
            mapOf("12/08" to listOf("餐勤 王小明、李大華"), "12/09" to listOf("餐勤 陳志明、林建宏、黃俊傑")),
            r.show(),
        )
        assertEquals(listOf("備註：準時"), r.skipped)
    }
}
