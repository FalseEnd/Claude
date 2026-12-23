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
        (people + absenceTypes + rosters.map { Item(it.id, it.name) }).firstOrNull { it.name == name }?.id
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
        assertTrue(d.toText().startsWith("12/08（二） 夜間演習編組\n"))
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
            12/08（二） 射擊編組
            實到：4　應到：6　事故：2

            休假（2）：甲、乙

            【上午】
            佈置靶場勤務（2）：丙、丁
            第一波（1）：戊
            射擊（1）：己

            【下午】
            第二波（4）：丙、丁、戊、己
            """.trimIndent(),
            d.toText(),
        )
    }

    @Test fun amAndPmAreSeparate() {
        var d = shoot()
        d = d.setTaskMembers(d.id("第一波"), setOf(d.id("甲")))
        assertEquals(listOf("甲"), d.membersOf(d.id("第一波")).map { it.name })
        d = d.setPm(true)
        assertTrue(d.membersOf(d.id("第一波")).isEmpty())
        assertEquals(6, d.unassigned.size)
        assertEquals(5, d.setPm(false).unassigned.size)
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
        assertEquals("12/08（二） 射擊編組\n實到：6　應到：6　事故：0\n\n第一波（1）：甲\n射擊（5）：乙、丙、丁、戊、己", d.toText())
        assertFalse(d.toText().contains("【編組】"))
        assertFalse(d.toText().contains("【上午】"))
    }

    @Test fun personColorSurvivesRename() {
        var d = base()
        d = d.setColor(d.id("甲"), "blue")
        d = d.rename(ListRef.People, d.id("甲"), "甲一")
        assertEquals("blue", d.people.first { it.name == "甲一" }.color)
        d = d.setColor(d.id("甲一"), null)
        assertEquals(null, d.people.first().color)
    }

    @Test fun everyoneWithoutAbsenceJoinsTheRoster() {
        var d = base()
        assertEquals("操課編組", d.title)
        assertTrue(d.tasks.isEmpty())
        d = d.setAbsenceMembers(d.id("休假"), setOf(d.id("甲")))
        val head = "實到：5　應到：6　事故：1\n\n休假（1）：甲\n\n"
        assertEquals("12/08（二） 操課編組\n${head}操課（5）：乙、丙、丁、戊、己", d.toText())
        // 換編組就自動變成那個編組；上下午都沒另外指派，只列一次
        assertEquals("12/08（二） 週保養編組\n${head}週保養（5）：乙、丙、丁、戊、己", d.on("週保養編組").toText())
        // 自己新增的編組也一樣
        val own = d.addNames(ListRef.Rosters, "夜間演習").first
        assertTrue(own.on("夜間演習編組").toText().endsWith("\n\n夜間演習（5）：乙、丙、丁、戊、己"))
        // 取消事故就自動回來；餐勤算事故，不列
        assertEquals(6, d.markAbsent(d.id("甲"), null).unassigned.size)
        assertTrue(d.togglePersonDuty(MEAL_ID, 0, d.id("乙")).toText().endsWith("操課（4）：丙、丁、戊、己"))
        // 指派到項目的人不重複列；只排上午時，下午全部人都在編組本身
        d = d.on("週保養編組").let { it.setTaskMembers(it.id("武器保養"), setOf(it.id("乙"))) }
        assertTrue(d.toText().endsWith("【上午】\n武器保養（1）：乙\n週保養（4）：丙、丁、戊、己\n\n【下午】\n週保養（5）：乙、丙、丁、戊、己"))
        // 全部人都有事故：不列空的編組
        d = d.setAbsenceMembers(d.id("休假"), d.people.map { it.id }.toSet())
        assertTrue(d.toText().endsWith("休假（6）：甲、乙、丙、丁、戊、己"))
    }

    @Test fun autoJoinCanBeTurnedOff() {
        assertTrue(base().autoJoin)
        assertTrue(base().missing.isEmpty() && shoot().missing.isEmpty())
        // 舊存檔沒有這個欄位：預設開啟
        assertTrue(Json { ignoreUnknownKeys = true }.decodeFromString<AppData>("{}").autoJoin)
        // 關掉：沒有項目的編組只列人數，不提醒
        val drill = base().setAutoJoin(false)
        assertEquals("12/08（二） 操課編組\n實到：6　應到：6　事故：0", drill.toText())
        assertTrue(drill.missing.isEmpty())
        // 有項目的編組：沒指派的列為未分配，上下午各自提醒
        var d = shoot().setAutoJoin(false)
        d = d.setTaskMembers(d.id("第一波"), setOf(d.id("甲")))
        assertEquals("待分配", d.poolName)
        assertEquals(listOf("上午" to 5, "下午" to 6), d.missing.map { it.first to it.second.size })
        assertTrue(d.toText().endsWith("【上午】\n第一波（1）：甲\n未分配（5）：乙、丙、丁、戊、己\n\n【下午】\n未分配（6）：甲、乙、丙、丁、戊、己"))
        // 再打開就回到自動，已經指派的不動
        d = d.setAutoJoin(true)
        assertTrue(d.missing.isEmpty())
        assertTrue(d.toText().contains("第一波（1）：甲\n射擊（5）：乙、丙、丁、戊、己"))
    }

    @Test fun taskNamedLikeTheRosterIsMerged() {
        var d = base()
        d = d.addNames(ListRef.Tasks(d.currentId), "操課\n補課").first.setSplit(d.currentId, false)
        d = d.setTaskMembers(d.id("操課"), setOf(d.id("乙"))).setTaskMembers(d.id("補課"), setOf(d.id("丙")))
        // setTaskMembers 會保留其他項目的人
        assertTrue(d.toText().endsWith("\n\n操課（5）：甲、乙、丁、戊、己\n補課（1）：丙"))
    }

    @Test fun shootingStartsWithRangeSetup() {
        assertEquals(listOf("佈置靶場勤務", "第一波", "第二波", "第三波", "第四波"), shoot().tasks.map { it.name })
    }

    @Test fun guardTimesSkipZeroMinutes() {
        assertEquals("06-08", base().dutyRows(GUARD_ID).first().label)
        assertEquals("06-08", shortTime("0600-0800"))
        assertEquals("0630-0830", shortTime("0630-0830"))
        assertEquals("夜哨", shortTime("夜哨"))
    }

    @Test fun guardSchedule() {
        var d = base()
        val g = GUARD_ID
        // 還沒排的日期：列出預設時段，文字不輸出
        assertEquals(12, d.dutyRows(g).size)
        assertFalse(d.toText().contains("【衛哨】"))
        d = d.setDutyRow(g, 0, "06-08", setOf(d.id("乙"), d.id("甲")), emptyList())
        d = d.toggleDuty(g, 8, d.id("甲"))
        assertEquals(listOf("甲", "乙"), d.peopleOf(d.dutyRows(g)[0]).map { it.name })
        assertEquals(
            "12/08（二） 操課編組\n實到：6　應到：6　事故：0\n\n操課（6）：甲、乙、丙、丁、戊、己\n—————————\n【衛哨】\n06-08：甲、乙\n22-24：甲",
            d.toText(),
        )
        assertEquals(listOf("06-08", "22-24"), d.dutiesOf(d.id("甲")).map { it.third.label })
        // 再點一次取消
        d = d.toggleDuty(g, 8, d.id("甲"))
        assertEquals(listOf("06-08"), d.dutiesOf(d.id("甲")).map { it.third.label })
        // 衛哨跟事故分開算：請假的人衛哨還在
        d = d.markAbsent(d.id("甲"), d.id("休假"))
        assertEquals(listOf("甲", "乙"), d.peopleOf(d.dutyRows(g)[0]).map { it.name })
        // 改時段名稱、名單外的名字保留
        d = d.setDutyRow(g, 0, "0630-0830", setOf(d.id("乙")), listOf("王大明"))
        assertTrue(d.toText().endsWith("【衛哨】\n0630-0830：乙、王大明"))
        // 新增、刪除一列
        d = d.addDutyRow(g, "夜哨", setOf(d.id("丙")))
        assertEquals("夜哨", d.dutyRows(g).last().label)
        assertEquals(listOf("丙"), d.peopleOf(d.dutyRows(g).last()).map { it.name })
        assertEquals(d, d.addDutyRow(g, "  "))
        d = d.removeDutyRow(g, 0)
        assertFalse(d.toText().contains("0630-0830"))
        assertTrue(d.toText().endsWith("【衛哨】\n夜哨：丙"))
        // 清除今天：回到預設空白時段
        d = d.clearDutyDay()
        assertEquals(12, d.dutyRows(g).size)
        assertFalse(d.toText().contains("【衛哨】"))
    }

    @Test fun dutiesAreKeptPerDate() {
        var d = base()
        d = d.setDutyRow(GUARD_ID, 0, "06-08", setOf(d.id("甲")), emptyList())
        val tomorrow = d.copy(dateEpochDay = d.dateEpochDay + 1)
        assertTrue(tomorrow.dutyRows(GUARD_ID).all { it.isEmpty })
        assertFalse(tomorrow.toText().contains("【衛哨】"))
        assertEquals(listOf("甲"), tomorrow.copy(dateEpochDay = d.dateEpochDay).peopleOf(d.dutyRows(GUARD_ID)[0]).map { it.name })
        // 事故只影響目前這天
        val meal = d.toggleDuty(MEAL_ID, 0, d.id("甲"))
        val other = meal.copy(dateEpochDay = d.dateEpochDay + 1).markAbsent(d.id("甲"), d.id("休假")).copy(dateEpochDay = d.dateEpochDay)
        assertEquals(listOf("甲"), other.peopleOf(other.dutyRows(MEAL_ID).single()).map { it.name })
    }

    @Test fun separatorAndDutiesGoAfterRoster() {
        var d = shoot()
        d = d.setTaskMembers(d.id("第一波"), d.people.map { it.id }.toSet())
        d = d.setPm(true).setTaskMembers(d.id("第二波"), d.people.map { it.id }.toSet())
        d = d.setDutyRow(GUARD_ID, 0, "06-08", setOf(d.id("甲")), emptyList())
        d = d.setDutyRow(MEAL_ID, 0, "", setOf(d.id("乙"), d.id("丙")), emptyList())
        val body = """
            12/08（二） 射擊編組
            實到：6　應到：6　事故：0

            【上午】
            第一波（6）：甲、乙、丙、丁、戊、己

            【下午】
            第二波（6）：甲、乙、丙、丁、戊、己
        """.trimIndent()
        // 餐勤關掉「算事故」時，跟衛哨一樣接在編組後面
        d = d.setDutyAsAbsence(MEAL_ID, false)
        assertEquals("$body\n—————————\n【衛哨】\n06-08：甲\n—————————\n【餐勤】\n乙、丙", d.toText())
        assertEquals("$body\n＝＝＝\n【衛哨】\n06-08：甲\n＝＝＝\n【餐勤】\n乙、丙", d.setSeparator(" ＝＝＝ ").toText())
        // 空白分隔線：只空一行
        assertEquals("$body\n\n【衛哨】\n06-08：甲\n\n【餐勤】\n乙、丙", d.setSeparator("").toText())
    }

    @Test fun weekdayInTitle() {
        val days = (0L..6L).map { base().copy(dateEpochDay = LocalDate.of(2026, 12, 7).toEpochDay() + it).toText().lines().first() }
        assertEquals(
            listOf("一", "二", "三", "四", "五", "六", "日").mapIndexed { i, w -> "12/%02d（$w） 操課編組".format(7 + i) },
            days,
        )
    }

    @Test fun dutyListsAreEditable() {
        var d = base()
        assertEquals(listOf("衛哨", "餐勤"), d.list(ListRef.Duties).map { it.name })
        d = d.addNames(ListRef.Duties, "公差").first
        val extra = d.duties.last().id
        assertTrue(d.dutyRows(extra).isEmpty())
        d = d.addNames(ListRef.Slots(extra), "上午\n下午").first
        assertEquals(listOf("上午", "下午"), d.dutyRows(extra).map { it.label })
        d = d.setDutyRow(extra, 1, "下午", setOf(d.id("丁")), emptyList())
        assertTrue(d.toText().endsWith("【公差】\n下午：丁"))
        // 改名、排序不影響已經排好的內容
        d = d.rename(ListRef.Duties, extra, "打掃")
        d = d.move(ListRef.Duties, extra, -2)
        assertEquals("打掃", d.duties.first().name)
        d = d.setDutyRow(GUARD_ID, 0, "06-08", setOf(d.id("甲")), emptyList())
        assertTrue(d.toText().endsWith("—————————\n【打掃】\n下午：丁\n—————————\n【衛哨】\n06-08：甲"))
        // 預設時段改了，已經排的日期不變；新的日期用新的時段
        d = d.rename(ListRef.Slots(GUARD_ID), d.duty(GUARD_ID)!!.slots[0].id, "0630-0830")
        assertEquals("06-08", d.dutyRows(GUARD_ID).first().label)
        assertEquals("0630-0830", d.copy(dateEpochDay = d.dateEpochDay + 1).dutyRows(GUARD_ID).first().label)
        d = d.remove(ListRef.Duties, extra)
        assertFalse(d.toText().contains("打掃"))
    }

    @Test fun importReplacesOnlyPastedDays() {
        var d = base()
        val today = d.dateEpochDay
        d = d.setDutyRow(GUARD_ID, 0, "06-08", setOf(d.id("甲")), emptyList())
        d = d.copy(dateEpochDay = today + 1).setDutyRow(GUARD_ID, 0, "06-08", setOf(d.id("乙")), emptyList()).copy(dateEpochDay = today)
        val parsed = parseDuty("12/9\n08-10 丙", d.people, d.duty(GUARD_ID)!!.slots.map { it.name }, d.date)
        d = d.importDuty(GUARD_ID, parsed.days)
        assertEquals(listOf("甲"), d.peopleOf(d.dutyRows(GUARD_ID)[0]).map { it.name })
        val next = d.copy(dateEpochDay = today + 1)
        assertEquals(listOf(DutyEntry("08-10", listOf(d.id("丙")))), next.dutyRows(GUARD_ID))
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
        assertEquals("06-08", d.duty(GUARD_ID)!!.slots.first().name)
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
        assertEquals(listOf("06-08", "0630-0830"), d.duty(GUARD_ID)!!.slots.map { it.name })
        // 使用者改過的不動
        val custom = AppData(rosters = defaultRosters().map { if (it.id == "r-drill") it.copy(tasks = items("自訂")) else it }).migrated()
        assertEquals(listOf("自訂"), custom.roster("r-drill")!!.tasks.map { it.name })
        // 再跑一次結果不變
        assertEquals(d, d.migrated())
    }

    @Test fun migratesUndatedGuardFromLastVersion() {
        // 上一版：衛哨時段與人員不分日期
        val old = """
            {"people":[{"id":"p1","name":"甲"},{"id":"p2","name":"乙"}],
             "dateEpochDay":${LocalDate.of(2026, 12, 8).toEpochDay()},
             "guardSlots":[{"id":"g1","name":"06-08"},{"id":"g2","name":"0800-1000"},{"id":"g3","name":"夜哨"}],
             "guard":{"g1":["p2","p1"],"g3":["p2"]}}
        """.trimIndent()
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; explicitNulls = false }
        val d = json.decodeFromString<AppData>(old).migrated()
        assertEquals(listOf("06-08", "08-10", "夜哨"), d.duty(GUARD_ID)!!.slots.map { it.name })
        assertEquals(
            listOf(DutyEntry("06-08", listOf("p2", "p1")), DutyEntry("08-10"), DutyEntry("夜哨", listOf("p2"))),
            d.dutyRows(GUARD_ID),
        )
        assertTrue(d.toText().endsWith("【衛哨】\n06-08：乙、甲\n夜哨：乙"))
        assertEquals(null, d.guardSlots)
        assertEquals(null, d.guard)
        val again = json.decodeFromString<AppData>(json.encodeToString(AppData.serializer(), d)).migrated()
        assertEquals(d, again)
        // 沒人站哨的舊資料：只帶入時段，不建立當天的表
        val empty = json.decodeFromString<AppData>("""{"guardSlots":[{"id":"g1","name":"0600-0800"}],"guard":{}}""").migrated()
        assertEquals(listOf("06-08"), empty.duty(GUARD_ID)!!.slots.map { it.name })
        assertTrue(empty.duty(GUARD_ID)!!.days.isEmpty())
    }

    @Test fun openingJumpsToTodayBeforeMigratingGuard() {
        val today = LocalDate.of(2026, 12, 10).toEpochDay()
        val old = AppData(
            people = listOf(Item("p1", "甲")),
            dateEpochDay = today - 3,
            guardSlots = listOf(Item("g1", "06-08")),
            guard = mapOf("g1" to listOf("p1")),
        )
        val d = old.opened(today)
        assertEquals(today, d.dateEpochDay)
        assertEquals(listOf("甲"), d.peopleOf(d.dutyRows(GUARD_ID)[0]).map { it.name })
        // 未來的日期不動
        assertEquals(today + 2, old.copy(dateEpochDay = today + 2).opened(today).dateEpochDay)
    }

    @Test fun oldDutyDaysArePruned() {
        val today = LocalDate.of(2026, 12, 10).toEpochDay()
        var d = AppData(people = listOf(Item("p1", "甲")), dateEpochDay = today - 90)
        d = d.setDutyRow(GUARD_ID, 0, "06-08", setOf("p1"), emptyList())
        d = d.copy(dateEpochDay = today - 5).setDutyRow(GUARD_ID, 0, "06-08", setOf("p1"), emptyList())
        d = d.copy(dateEpochDay = today + 3).setDutyRow(GUARD_ID, 0, "06-08", setOf("p1"), emptyList())
        assertEquals(setOf(today - 5, today + 3), d.opened(today).duty(GUARD_ID)!!.days.keys)
    }

    @Test fun mealDutyCountsAsAbsence() {
        var d = shoot()
        d = d.markAbsent(d.id("甲"), d.id("休假"))
        d = d.setDutyRow(MEAL_ID, 0, "", setOf(d.id("丙"), d.id("乙")), listOf("名單外"))
        d = d.setDutyRow(GUARD_ID, 0, "06-08", setOf(d.id("丁")), emptyList())
        // 事故＝休假 1 + 餐勤 2（名單外的不算）
        assertEquals(3, d.absentCount)
        assertEquals(3, d.actual)
        assertEquals(listOf("丁", "戊", "己"), d.present.map { it.name })
        assertEquals(listOf("乙", "丙", "丁", "戊", "己"), d.inCamp.map { it.name })
        // 餐勤的人不用分配，也選不進編組
        assertEquals(listOf("丁", "戊", "己"), d.unassigned.map { it.name })
        d = d.setTaskMembers(d.id("第一波"), setOf(d.id("乙"), d.id("丁"), d.id("戊"), d.id("己")))
        assertEquals(listOf("丁", "戊", "己"), d.membersOf(d.id("第一波")).map { it.name })
        assertEquals(
            """
            12/08（二） 射擊編組
            實到：3　應到：6　事故：3

            休假（1）：甲
            餐勤（2）：乙、丙

            【上午】
            第一波（3）：丁、戊、己
            —————————
            【衛哨】
            06-08：丁
            """.trimIndent(),
            d.toText().substringBefore("\n\n【下午】") + "\n" + d.toText().substringAfter("—————————\n").let { "—————————\n$it" },
        )
        assertFalse(d.toText().contains("【餐勤】"))
        // 餐勤的人改成休假：只算一次事故
        d = d.markAbsent(d.id("乙"), d.id("休假"))
        assertEquals(3, d.absentCount)
        assertTrue(d.toText().contains("休假（2）：甲、乙\n餐勤（1）：丙"))
        // 從餐勤拿掉就回到可以分配
        d = d.setDutyRow(MEAL_ID, 0, "", emptySet(), emptyList())
        assertEquals(2, d.absentCount)
        assertTrue(d.present.any { it.name == "丙" })
        // 其他勤務也可以設成算事故
        d = d.setDutyAsAbsence(GUARD_ID, true)
        assertTrue(d.toText().contains("衛哨（1）：丁"))
        assertFalse(d.toText().contains("【衛哨】"))
    }

    @Test fun oldSavedMealDefaultsToAbsence() {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; explicitNulls = false }
        val stored = json.encodeToString(AppData.serializer(), base())
            .replace("\"asAbsence\":null,", "").replace(",\"asAbsence\":null", "")
        val d = json.decodeFromString<AppData>(stored)
        assertTrue(d.duty(MEAL_ID)!!.countsAsAbsence)
        assertFalse(d.duty(GUARD_ID)!!.countsAsAbsence)
        // 關掉後存回去仍然是關的
        val off = json.decodeFromString<AppData>(json.encodeToString(AppData.serializer(), d.setDutyAsAbsence(MEAL_ID, false)))
        assertFalse(off.duty(MEAL_ID)!!.countsAsAbsence)
    }

    @Test fun mealHasNoTimeSlots() {
        var d = base()
        val meal = d.duty(MEAL_ID)!!
        assertTrue(meal.isSingle)
        assertFalse(d.duty(GUARD_ID)!!.isSingle)
        // 每天只有一列，名稱就是「餐勤」
        assertEquals(listOf(DutyEntry("餐勤")), d.dutyRows(MEAL_ID))
        d = d.toggleDuty(MEAL_ID, 0, d.id("乙")).toggleDuty(MEAL_ID, 0, d.id("甲"))
        assertEquals(listOf("甲", "乙"), d.peopleOf(d.dutyRows(MEAL_ID).single()).map { it.name })
        assertTrue(d.toText().contains("\n餐勤（2）：甲、乙"))
        // 不分時段不能新增時段
        assertEquals(d, d.addDutyRow(MEAL_ID, "早餐"))
        // 刪掉這列＝清空
        assertTrue(d.removeDutyRow(MEAL_ID, 0).dutyRows(MEAL_ID).single().isEmpty)
        // 貼上整週：不分早午晚，當天找到的人都算
        val parsed = parseDuty(
            "12/8（二） 早餐：甲 午餐：乙、甲\n12/9（三）\n丙 丁\n晚餐 戊",
            d.people, meal.slots.map { it.name }, d.date, single = meal.name,
        )
        d = d.importDuty(MEAL_ID, parsed.days)
        assertEquals(listOf("甲", "乙"), d.peopleOf(d.dutyRows(MEAL_ID).single()).map { it.name })
        val next = d.copy(dateEpochDay = d.dateEpochDay + 1)
        assertEquals(listOf("丙", "丁", "戊"), next.peopleOf(next.dutyRows(MEAL_ID).single()).map { it.name })
        // 關掉算事故：另外列成一行名字
        assertTrue(next.setDutyAsAbsence(MEAL_ID, false).toText().endsWith("【餐勤】\n丙、丁、戊"))
    }

    @Test fun oldMealSlotsAreMerged() {
        // 上一版的餐勤分早午晚餐
        val day = LocalDate.of(2026, 12, 8).toEpochDay()
        val old = base().let { b ->
            b.copy(duties = b.duties.map {
                if (it.id != MEAL_ID) it
                else it.copy(
                    slots = items("早餐", "午餐", "晚餐"),
                    days = mapOf(day to listOf(DutyEntry("早餐", listOf(b.id("乙"))), DutyEntry("午餐", listOf(b.id("甲"), b.id("乙")), listOf("名單外")))),
                )
            })
        }
        assertEquals(
            listOf(DutyEntry("餐勤", listOf(old.id("乙"), old.id("甲")), listOf("名單外"))),
            old.dutyRows(MEAL_ID),
        )
        assertEquals(2, old.absentCount)
        // 想要分時段的話可以打開，原本的早午晚餐還在
        val timed = old.setDutyTimed(MEAL_ID, true)
        assertEquals(listOf("早餐", "午餐"), timed.dutyRows(MEAL_ID).map { it.label })
        assertEquals(listOf("早餐", "午餐", "晚餐"), timed.copy(dateEpochDay = day + 1).dutyRows(MEAL_ID).map { it.label })
        // 存檔讀回來一樣
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; explicitNulls = false }
        assertEquals(old, json.decodeFromString<AppData>(json.encodeToString(AppData.serializer(), old)))
    }

    /**
     * 按設定閃退的回歸測試：用全新的 ClassLoader，模擬 App 第一次碰到 ListRef 就是 ListRef.People。
     * （同一個 JVM 裡別的測試可能已經初始化過 ListRef，所以要另外載入。）
     */
    @Test fun listRefWorksWhenPeopleIsTouchedFirst() {
        val urls = System.getProperty("java.class.path").split(java.io.File.pathSeparator)
            .map { java.io.File(it).toURI().toURL() }.toTypedArray()
        for (first in listOf("People", "Absence", "Rosters", "Duties")) {
            java.net.URLClassLoader(urls, null).use { loader ->
                val obj = loader.loadClass("tw.drill.roster.ListRef\$$first").getField("INSTANCE").get(null)
                val companion = loader.loadClass("tw.drill.roster.ListRef").getField("Companion").get(null)
                val tabs = companion.javaClass.getMethod("getTabs").invoke(companion) as List<*>
                assertTrue("先碰 $first：$tabs", tabs.none { it == null })
                val key = obj.javaClass.getMethod("getKey").invoke(obj) as String
                val parsed = companion.javaClass.getMethod("parse", String::class.java).invoke(companion, key)
                assertEquals(obj, parsed)
            }
        }
    }

    /** 發版時 build.gradle.kts 和 Changelog.kt 要一起改。 */
    @Test fun versionMatchesChangelog() {
        val gradle = listOf(java.io.File("build.gradle.kts"), java.io.File("app/build.gradle.kts"))
            .first { it.exists() && it.readText().contains("applicationId") }.readText()
        val name = Regex("""versionName = "([^"]+)"""").find(gradle)!!.groupValues[1]
        val code = Regex("""versionCode = (\d+)""").find(gradle)!!.groupValues[1].toInt()
        assertEquals(CURRENT_RELEASE.version, name)
        assertEquals(RELEASES.size, code)
        // 版本號不重複、由新到舊排列、格式是 x.y.z
        assertEquals(RELEASES.size, RELEASES.map { it.version }.toSet().size)
        val nums = RELEASES.map { r -> r.version.split(".").map { it.toInt() }.also { assertEquals(3, it.size) } }
        nums.zipWithNext().forEach { (a, b) ->
            assertTrue("${a} 應該比 ${b} 新", a[0] > b[0] || (a[0] == b[0] && (a[1] > b[1] || (a[1] == b[1] && a[2] > b[2]))))
        }
        assertTrue(RELEASES.all { it.notes.isNotEmpty() })
    }

    @Test fun releaseNotesShowOnceAfterUpdate() {
        // 上一版的資料沒有 seenVersion：顯示這次的更新內容
        val old = base()
        assertEquals(listOf(CURRENT_RELEASE), old.unseenReleases)
        // 看過就不再顯示，存檔讀回來也一樣
        val seen = old.markSeen()
        assertTrue(seen.unseenReleases.isEmpty())
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; explicitNulls = false }
        assertTrue(json.decodeFromString<AppData>(json.encodeToString(AppData.serializer(), seen)).unseenReleases.isEmpty())
        // 跳過好幾版更新：列出中間所有版本
        val from = RELEASES[3].version
        assertEquals(RELEASES.take(3), old.copy(seenVersion = from).unseenReleases)
        // 不認得的版本號：只顯示目前版本
        assertEquals(listOf(CURRENT_RELEASE), old.copy(seenVersion = "9.9.9").unseenReleases)
    }

    @Test fun guardAndAbsenceAreIndependent() {
        var d = base()
        val g = GUARD_ID
        d = d.setDutyRow(g, 0, "06-08", setOf(d.id("甲"), d.id("乙")), emptyList())
        // 標事故（單人、整批）都不動衛哨，人數各算各的
        d = d.markAbsent(d.id("甲"), d.id("休假"))
        d = d.setAbsenceMembers(d.id("公差"), setOf(d.id("乙")))
        assertEquals(2, d.absentCount)
        assertEquals(4, d.actual)
        assertEquals(
            "12/08（二） 操課編組\n實到：4　應到：6　事故：2\n\n休假（1）：甲\n公差（1）：乙\n\n操課（4）：丙、丁、戊、己\n—————————\n【衛哨】\n06-08：甲、乙",
            d.toText(),
        )
        // 幫有事故的人加衛哨，事故不會被取消；衛哨可以選全部人
        d = d.togglePersonDuty(g, 1, d.id("甲"))
        assertEquals(d.id("休假"), d.absences[d.id("甲")])
        assertEquals(listOf("甲"), d.peopleOf(d.dutyRows(g)[1]).map { it.name })
        assertEquals(6, d.dutyPool(d.duty(g)!!).size)
        // 站衛哨不算事故，也不影響編組
        d = d.toggleDuty(g, 2, d.id("丙"))
        assertEquals(2, d.absentCount)
        assertTrue(d.present.any { it.name == "丙" })
        // 餐勤本身是事故：會取代原本的事故，不重複算
        assertEquals(4, d.dutyPool(d.duty(MEAL_ID)!!).size)
        d = d.togglePersonDuty(MEAL_ID, 0, d.id("甲"))
        assertEquals(null, d.absences[d.id("甲")])
        assertEquals(2, d.absentCount)
        assertEquals(listOf("甲", "乙"), d.peopleOf(d.dutyRows(g)[0]).map { it.name })
    }

    @Test fun deletedPersonLeavesNoEmptyDutyRow() {
        var d = base()
        d = d.setDutyRow(GUARD_ID, 0, "06-08", setOf(d.id("甲")), emptyList())
        d = d.copy(dateEpochDay = d.dateEpochDay + 1).setDutyRow(GUARD_ID, 0, "06-08", setOf(d.id("甲")), emptyList())
        d = d.remove(ListRef.People, d.id("甲"))
        assertTrue(d.duty(GUARD_ID)!!.days.values.all { rows -> rows.all { it.isEmpty } })
        assertFalse(d.toText().contains("【衛哨】"))
    }
}
