package tw.drill.roster

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class LogicTest {
    private fun base(): AppData {
        val d = AppData(dateEpochDay = LocalDate.of(2026, 12, 8).toEpochDay())
        return d.addNames(ListRef.People, "甲\n乙、丙，丁\n戊\n己").first
    }
    private fun AppData.id(name: String) =
        (people + absenceTypes + rosters.map { Item(it.id, it.name) } + guardSlots).firstOrNull { it.name == name }?.id
            ?: current!!.tasks.first { it.name == name }.id
    private fun AppData.on(rosterName: String) = select(id(rosterName))
    private fun shoot() = base().on("射擊編組")

    @Test fun parseSplitsOnCommonSeparatorsButKeepsSpaces() {
        assertEquals(listOf("上兵 王小明", "李大華", "陳一"), parseNames("上兵 王小明\n李大華、陳一,\n\n陳一"))
    }

    @Test fun addSkipsDuplicates() {
        val (d, n) = base().addNames(ListRef.People, "甲\n庚")
        assertEquals(1, n)
        assertEquals(7, d.people.size)
    }

    @Test fun defaultRosterList() {
        assertEquals(listOf("操課編組", "週保養編組", "射擊編組", "測驗編組", "連主檢編組"), base().rosters.map { it.name })
        assertEquals("操課編組", base().title)
    }

    @Test fun countsFollowAbsences() {
        var d = base()
        d = d.setAbsenceMembers(d.id("休假"), setOf(d.id("甲"), d.id("乙")))
        d = d.setAbsenceMembers(d.id("公差"), setOf(d.id("丙")))
        assertEquals(6, d.expected)
        assertEquals(3, d.absentCount)
        assertEquals(3, d.actual)
        d = d.setAbsenceMembers(d.id("公差"), setOf(d.id("丙"), d.id("乙")))
        assertEquals(listOf("甲"), d.absentOf(d.id("休假")).map { it.name })
        assertEquals(listOf("乙", "丙"), d.absentOf(d.id("公差")).map { it.name })
    }

    @Test fun becomingAbsentRemovesAssignmentInEveryRoster() {
        var d = shoot()
        d = d.setTaskMembers(d.id("第一波"), setOf(d.id("甲")))
        d = d.on("週保養編組").let { it.setTaskMembers(it.id("武器保養"), setOf(it.id("甲"))) }
        d = d.markAbsent(d.id("甲"), d.id("病假"))
        assertTrue(d.rosters.all { it.assign.isEmpty() })
    }

    @Test fun absentPeopleCannotBeAssigned() {
        var d = shoot()
        d = d.markAbsent(d.id("甲"), d.id("休假"))
        d = d.setTaskMembers(d.id("第一波"), setOf(d.id("甲"), d.id("乙")))
        assertEquals(listOf("乙"), d.membersOf(d.id("第一波")).map { it.name })
    }

    @Test fun rostersKeepSeparateAssignments() {
        var d = shoot()
        d = d.setTaskMembers(d.id("第一波"), setOf(d.id("甲")))
        assertEquals(6, d.on("週保養編組").unassigned.size)
        assertEquals(5, d.on("週保養編組").on("射擊編組").unassigned.size)
    }

    @Test fun autoDistributeFillsSmallestFirst() {
        var d = shoot()
        val a = d.id("第一波"); val b = d.id("第二波")
        d = d.setTaskMembers(a, setOf(d.id("甲"), d.id("乙")))
        d = d.autoDistribute(listOf(a, b))
        assertTrue(d.unassigned.isEmpty())
        assertEquals(3, d.membersOf(a).size)
        assertEquals(3, d.membersOf(b).size)
    }

    @Test fun removingTaskReturnsPeopleToPool() {
        var d = shoot()
        d = d.setTaskMembers(d.id("第一波"), setOf(d.id("甲")))
        d = d.remove(ListRef.Tasks(d.currentId), d.id("第一波"))
        assertEquals(6, d.unassigned.size)
    }

    @Test fun customRosters() {
        var d = base()
        // 自動補「編組」；「射擊」補完變成「射擊編組」，跟預設重複所以略過
        val (d1, n) = d.addNames(ListRef.Rosters, "夜間演習\n裝備檢查編組\n射擊")
        assertEquals(2, n)
        d = d1
        assertEquals(7, d.rosters.size)
        assertEquals(listOf("夜間演習編組", "裝備檢查編組"), d.rosters.takeLast(2).map { it.name })
        d = d.on("夜間演習編組")
        assertTrue(d.tasks.isEmpty())
        d = d.addNames(ListRef.Tasks(d.currentId), "第一組\n第二組").first
        d = d.setTaskMembers(d.id("第一組"), setOf(d.id("甲")))
        assertTrue(d.toText().startsWith("12/08 夜間演習編組\n"))
        assertTrue(d.toText().contains("第一組（1）：甲"))
        // 改名：自動補「編組」，項目和分配保留
        d = d.rename(ListRef.Rosters, d.currentId, "夜訓")
        assertEquals("夜訓編組", d.title)
        assertEquals(1, d.membersOf(d.id("第一組")).size)
        // 刪掉目前的編組，會切回第一個
        d = d.remove(ListRef.Rosters, d.currentId)
        assertEquals("操課編組", d.title)
    }

    @Test fun cannotDeleteLastRoster() {
        var d = base()
        while (d.rosters.size > 1) d = d.remove(ListRef.Rosters, d.rosters.last().id)
        assertEquals(d, d.remove(ListRef.Rosters, d.rosters.first().id))
    }

    @Test fun reorderRostersKeepsTheirItems() {
        var d = base()
        val shoot = d.id("射擊編組")
        d = d.move(ListRef.Rosters, shoot, -2)
        assertEquals("射擊編組", d.rosters.first().name)
        assertEquals(listOf("佈置靶場勤務", "第一波", "第二波", "第三波", "第四波"), d.roster(shoot)!!.tasks.map { it.name })
    }

    @Test fun textFormat() {
        var d = shoot()
        d = d.setAbsenceMembers(d.id("休假"), setOf(d.id("甲"), d.id("乙")))
        d = d.setTaskMembers(d.id("佈置靶場勤務"), setOf(d.id("丙"), d.id("丁")))
        d = d.setTaskMembers(d.id("第一波"), setOf(d.id("戊")))
        d = d.setPm(true)
        d = d.setTaskMembers(d.id("第二波"), setOf(d.id("丙"), d.id("丁"), d.id("戊"), d.id("己")))
        assertEquals(
            """
            12/08 射擊編組
            實到：4　應到：6　事故：2

            【事故】
            休假（2）：甲、乙

            【上午】
            佈置靶場勤務（2）：丙、丁
            第一波（1）：戊
            未分配（1）：己

            【下午】
            第二波（4）：丙、丁、戊、己
            """.trimIndent(),
            d.toText(),
        )
        assertEquals(listOf("上午" to listOf("己")), d.missing.map { (h, ps) -> h to ps.map { it.name } })
    }

    @Test fun amAndPmAreSeparate() {
        var d = shoot()
        d = d.setTaskMembers(d.id("第一波"), setOf(d.id("甲")))
        assertEquals(listOf("甲"), d.membersOf(d.id("第一波")).map { it.name })
        d = d.setPm(true)
        assertTrue(d.membersOf(d.id("第一波")).isEmpty())
        assertEquals(6, d.unassigned.size)
        assertEquals(listOf(5, 6), d.missing.map { it.second.size })
        // 下午照上午排
        d = d.copyAmToPm()
        assertEquals(listOf("甲"), d.membersOf(d.id("第一波")).map { it.name })
        // 事故會從上下午都拿掉
        d = d.markAbsent(d.id("甲"), d.id("休假"))
        assertTrue(d.membersOf(d.id("第一波")).isEmpty())
        assertTrue(d.setPm(false).membersOf(d.id("第一波")).isEmpty())
    }

    @Test fun turningSplitOffUsesOneList() {
        var d = shoot().setPm(true)
        d = d.setSplit(d.currentId, false)
        assertFalse(d.split)
        assertFalse(d.isPm)
        d = d.setTaskMembers(d.id("第一波"), setOf(d.id("甲")))
        assertTrue(d.toText().contains("【編組】\n第一波（1）：甲"))
        assertFalse(d.toText().contains("【上午】"))
        assertEquals(listOf("" to 5), d.missing.map { it.first to it.second.size })
    }

    @Test fun personColorSurvivesRename() {
        var d = base()
        d = d.setColor(d.id("甲"), "blue")
        d = d.rename(ListRef.People, d.id("甲"), "甲一")
        assertEquals("blue", d.people.first { it.name == "甲一" }.color)
        d = d.setColor(d.id("甲一"), null)
        assertEquals(null, d.people.first().color)
    }

    @Test fun drillHasNoItemsSoNobodyIsUnassigned() {
        var d = base()
        assertEquals("操課編組", d.title)
        assertTrue(d.tasks.isEmpty())
        assertTrue(d.unassigned.isEmpty())
        d = d.setAbsenceMembers(d.id("休假"), setOf(d.id("甲")))
        assertEquals("12/08 操課編組\n實到：5　應到：6　事故：1\n\n【事故】\n休假（1）：甲", d.toText())
    }

    @Test fun shootingStartsWithRangeSetup() {
        assertEquals(listOf("佈置靶場勤務", "第一波", "第二波", "第三波", "第四波"), shoot().tasks.map { it.name })
    }

    @Test fun guardTimesSkipZeroMinutes() {
        assertEquals("06-08", base().guardSlots.first().name)
        assertEquals("06-08", shortTime("0600-0800"))
        assertEquals("0630-0830", shortTime("0630-0830"))
        assertEquals("夜哨", shortTime("夜哨"))
    }

    @Test fun guardSchedule() {
        var d = base()
        val s1 = d.id("06-08"); val s2 = d.id("22-24")
        d = d.setGuardMembers(s1, setOf(d.id("乙"), d.id("甲")))
        d = d.toggleGuard(s2, d.id("甲"))
        assertEquals(listOf("甲", "乙"), d.guardOf(s1).map { it.name })
        assertTrue(d.toText().endsWith("【衛哨】\n06-08：甲、乙\n22-24：甲"))
        d = d.markAbsent(d.id("甲"), d.id("休假"))
        assertEquals(listOf("乙"), d.guardOf(s1).map { it.name })
        d = d.rename(ListRef.Guard, s1, "0630-0830")
        assertTrue(d.toText().contains("0630-0830：乙"))
        d = d.remove(ListRef.Guard, s1)
        assertFalse(d.toText().contains("【衛哨】"))
    }

    @Test fun migratesOldSavedData() {
        // 舊版存的 JSON：固定三種編組
        val old = """
            {"people":[{"id":"p1","name":"甲"},{"id":"p2","name":"乙"}],
             "drillTasks":[{"id":"t1","name":"體能"}],
             "shootTasks":[{"id":"w1","name":"第一波"},{"id":"w9","name":"第九波"}],
             "maintTasks":[{"id":"m1","name":"擦槍"}],
             "mode":"SHOOT",
             "drillAssign":{"p1":"t1"},"shootAssign":{"p2":"w9"},"maintAssign":{"p1":"m1"},
             "absences":{},"guard":{}}
        """.trimIndent()
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; explicitNulls = false }
        val d = json.decodeFromString<AppData>(old).migrated()
        assertEquals("射擊編組", d.title)
        assertEquals(listOf("第一波", "第九波"), d.tasks.map { it.name })
        assertEquals(listOf("乙"), d.membersOf("w9").map { it.name })
        assertEquals(mapOf("p1" to "t1"), d.roster("r-drill")!!.assign)
        assertEquals(listOf("擦槍"), d.roster("r-maint")!!.tasks.map { it.name })
        assertEquals(5, d.rosters.size)
        assertEquals(null, d.drillTasks)
        assertEquals("06-08", d.guardSlots.first().name)
        // 存回去再讀，不會重複轉換
        val again = json.decodeFromString<AppData>(json.encodeToString(AppData.serializer(), d)).migrated()
        assertEquals(d, again)
    }

    @Test fun upgradesUntouchedOldDefaults() {
        // 上一版存的資料：操課還有舊的預設項目、射擊沒有佈置靶場、衛哨時段有分鐘
        val old = defaultRosters().map {
            when (it.id) {
                "r-drill" -> it.copy(tasks = items("體能訓練", "基本教練", "射擊預習", "戰鬥教練", "衛哨勤務", "公差勤務"))
                "r-shoot" -> it.copy(tasks = items("第一波", "第二波", "第三波", "第四波"), assign = mapOf("p1" to items("第一波").first().id))
                else -> it
            }
        }
        val d = AppData(
            rosters = old,
            guardSlots = listOf(Item("g1", "0600-0800"), Item("g2", "0630-0830")),
        ).migrated()
        assertTrue(d.roster("r-drill")!!.tasks.isEmpty())
        assertEquals("佈置靶場勤務", d.roster("r-shoot")!!.tasks.first().name)
        assertEquals(mapOf("p1" to items("第一波").first().id), d.roster("r-shoot")!!.assign)
        assertEquals(listOf("06-08", "0630-0830"), d.guardSlots.map { it.name })
        // 使用者改過的不動
        val custom = AppData(rosters = defaultRosters().map { if (it.id == "r-drill") it.copy(tasks = items("自訂")) else it }).migrated()
        assertEquals(listOf("自訂"), custom.roster("r-drill")!!.tasks.map { it.name })
        // 再跑一次結果不變
        assertEquals(d, d.migrated())
    }
}
