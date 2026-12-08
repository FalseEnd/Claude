package tw.drill.roster

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class LogicTest {
    private fun base(): AppData {
        val d = AppData(dateEpochDay = LocalDate.of(2026, 12, 8).toEpochDay())
        return d.addNames(ListKind.PEOPLE, "甲\n乙、丙，丁\n戊\n己").first
    }
    private fun AppData.id(name: String) = (people + absenceTypes + drillTasks + maintTasks).first { it.name == name }.id

    @Test fun parseSplitsOnCommonSeparatorsButKeepsSpaces() {
        assertEquals(listOf("上兵 王小明", "李大華", "陳一"), parseNames("上兵 王小明\n李大華、陳一,\n\n陳一"))
    }

    @Test fun addSkipsDuplicates() {
        val (d, n) = base().addNames(ListKind.PEOPLE, "甲\n庚")
        assertEquals(1, n)
        assertEquals(7, d.people.size)
    }

    @Test fun countsFollowAbsences() {
        var d = base()
        d = d.setAbsenceMembers(d.id("休假"), setOf(d.id("甲"), d.id("乙")))
        d = d.setAbsenceMembers(d.id("公差"), setOf(d.id("丙")))
        assertEquals(6, d.expected)
        assertEquals(3, d.absentCount)
        assertEquals(3, d.actual)
        // 把乙從休假改到公差
        d = d.setAbsenceMembers(d.id("公差"), setOf(d.id("丙"), d.id("乙")))
        assertEquals(listOf("甲"), d.absentOf(d.id("休假")).map { it.name })
        assertEquals(listOf("乙", "丙"), d.absentOf(d.id("公差")).map { it.name })
    }

    @Test fun becomingAbsentRemovesAssignmentInBothModes() {
        var d = base()
        d = d.setTaskMembers(d.id("體能訓練"), setOf(d.id("甲")))
        d = d.copy(mode = Mode.MAINT).setTaskMembers(d.id("武器保養"), setOf(d.id("甲"))).copy(mode = Mode.DRILL)
        d = d.markAbsent(d.id("甲"), d.id("病假"))
        assertTrue(d.drillAssign.isEmpty() && d.maintAssign.isEmpty())
    }

    @Test fun absentPeopleCannotBeAssigned() {
        var d = base()
        d = d.markAbsent(d.id("甲"), d.id("休假"))
        d = d.setTaskMembers(d.id("體能訓練"), setOf(d.id("甲"), d.id("乙")))
        assertEquals(listOf("乙"), d.membersOf(d.id("體能訓練")).map { it.name })
    }

    @Test fun modesKeepSeparateAssignments() {
        var d = base()
        d = d.setTaskMembers(d.id("體能訓練"), setOf(d.id("甲")))
        val m = d.copy(mode = Mode.MAINT)
        assertEquals(6, m.unassigned.size)
        assertEquals(5, m.copy(mode = Mode.DRILL).unassigned.size)
    }

    @Test fun autoDistributeFillsSmallestFirst() {
        var d = base()
        val a = d.id("體能訓練"); val b = d.id("射擊預習")
        d = d.setTaskMembers(a, setOf(d.id("甲"), d.id("乙")))
        d = d.autoDistribute(listOf(a, b))
        assertTrue(d.unassigned.isEmpty())
        assertEquals(3, d.membersOf(a).size)
        assertEquals(3, d.membersOf(b).size)
    }

    @Test fun removingTaskReturnsPeopleToPool() {
        var d = base()
        d = d.setTaskMembers(d.id("體能訓練"), setOf(d.id("甲")))
        d = d.remove(ListKind.DRILL, d.id("體能訓練"))
        assertEquals(6, d.unassigned.size)
    }

    @Test fun textFormat() {
        var d = base()
        d = d.setAbsenceMembers(d.id("休假"), setOf(d.id("甲"), d.id("乙")))
        d = d.setTaskMembers(d.id("體能訓練"), setOf(d.id("丙"), d.id("丁")))
        d = d.setTaskMembers(d.id("衛哨勤務"), setOf(d.id("戊")))
        assertEquals(
            """
            12/08 操課編組
            實到：4員
            事故：2員
            應到：6員

            【事故】
            休假（2員）：甲、乙

            【編組】
            體能訓練（2員）：丙、丁
            衛哨勤務（1員）：戊
            未分配（1員）：己
            """.trimIndent(),
            d.toText(),
        )
        assertTrue(d.copy(mode = Mode.MAINT).toText().startsWith("12/08 週保養編組\n"))
    }

    @Test fun moveAndRename() {
        var d = base()
        d = d.move(ListKind.PEOPLE, d.id("乙"), -1).rename(ListKind.PEOPLE, d.id("甲"), " 甲甲 ")
        assertEquals(listOf("乙", "甲甲", "丙"), d.people.take(3).map { it.name })
    }
}
