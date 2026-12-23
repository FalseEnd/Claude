package tw.drill.roster

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class BackupTest {
    private val today = LocalDate.of(2026, 12, 23).toEpochDay()

    private fun people(names: String) = AppData(dateEpochDay = today).markSeen().addNames(ListRef.People, names).first
    private fun AppData.id(name: String) = (people + absenceTypes).first { it.name == name }.id
    private fun ok(raw: String) = (parseBackup(raw, today) as BackupResult.Ok).backup
    private fun err(raw: String) = (parseBackup(raw, today) as BackupResult.Error).message

    /** 有顏色、事故、上下午編組、衛哨、餐勤和自訂分隔線的資料。 */
    private fun arranged(): AppData {
        var d = people("甲、乙、丙、丁").select("r-maint").setSeparator("＊＊＊").setAutoJoin(false)
        d = d.setColor(d.id("甲"), "red").markAbsent(d.id("甲"), d.id("休假"))
        d = d.setDutyRow(GUARD_ID, 0, "06-08", setOf(d.id("甲"), d.id("乙")), listOf("支援兵"))
        d = d.togglePersonDuty(MEAL_ID, 0, d.id("丁"))
        d = d.assignOne(d.id("乙"), d.tasks[0].id).setPm(true)
        return d.assignOne(d.id("丙"), d.tasks[1].id)
    }

    @Test fun fullRoundTrip() {
        val d = arranged()
        val b = ok(exportBackup(d, full = true, today = today))
        assertTrue(b.full)
        assertEquals(CURRENT_RELEASE.version, b.version)
        val r = people("別人").restoreAll(b, today)
        assertEquals(d, r)
        assertEquals(d.toText(), r.toText())
    }

    @Test fun settingsFileHasNoArrangement() {
        val d = arranged()
        val b = ok(exportBackup(d, full = false, today = today))
        assertFalse(b.full)
        assertTrue(b.data.absences.isEmpty())
        assertTrue(b.data.rosters.all { it.assign.isEmpty() && it.pmAssign.isEmpty() })
        assertTrue(b.data.duties.all { it.days.isEmpty() })
        // 新手機：設定都過去，內容是空的
        val r = AppData(dateEpochDay = today).markSeen().restoreSettings(b)
        assertEquals(d.people, r.people)
        assertEquals("＊＊＊", r.separator)
        assertFalse(r.autoJoin)
        assertEquals(4, r.actual)
        assertTrue(r.unseenReleases.isEmpty())
    }

    @Test fun importingSettingsKeepsMatchingArrangement() {
        val d = arranged()
        val same = d.restoreSettings(ok(exportBackup(d, full = false, today = today)))
        assertEquals(d, same)
        // 另一支手機的名單：id 都不同，用名字對；少了乙、多了戊，順序也不同
        val other = people("戊、丁、丙、甲").let { it.addNames(ListRef.Absence, "補休").first }
        val r = d.restoreSettings(ok(exportBackup(other, full = false, today = today)))
        assertEquals(listOf("戊", "丁", "丙", "甲"), r.people.map { it.name })
        assertEquals(r.id("休假"), r.absences[r.id("甲")])
        assertEquals(listOf("甲", "支援兵"), r.namesOf(r.dutyRows(GUARD_ID)[0]))
        assertEquals(listOf("丁"), r.namesOf(r.dutyRows(MEAL_ID)[0]))
        assertEquals("r-maint", r.currentId)
        val roster = r.roster("r-maint")!!
        assertTrue(roster.assign.isEmpty())
        assertEquals(mapOf(r.id("丙") to roster.tasks[1].id), roster.pmAssign)
        assertEquals(DEFAULT_SEPARATOR, r.separator)
    }

    @Test fun deletedTypesAndRostersAreDropped() {
        val d = arranged()
        val other = d.remove(ListRef.Absence, d.id("休假")).remove(ListRef.Rosters, "r-maint").remove(ListRef.Duties, GUARD_ID)
        val r = d.restoreSettings(ok(exportBackup(other, full = false, today = today)))
        assertTrue(r.absences.isEmpty())
        assertTrue(r.roster(r.currentId) != null)
        assertFalse(r.toText().contains("衛哨"))
    }

    @Test fun rejectsWrongFiles() {
        val good = exportBackup(arranged(), full = true, today = today)
        for (bad in listOf("", "hello", "[]", "{}", """{"app":"other","format":1}""", good.dropLast(20)))
            assertEquals("這不是編組助手匯出的檔案", err(bad))
        assertTrue(err(good.replaceFirst("\"format\":1", "\"format\":99")).contains("請先更新"))
        assertTrue(err("""{"app":"drill-roster","format":1,"data":{"people":[{"id":"a"}]}}""").contains("不完整"))
        // 有些程式存檔會在最前面加 BOM
        assertEquals(4, ok("\uFEFF$good\n").data.people.size)
    }

    @Test fun editedFileCannotBreakTheApp() {
        val raw = """{"app":"drill-roster","format":1,"full":true,"data":{"people":[{"id":"a","name":"甲"},{"id":"a","name":"乙"}],
            "rosters":[],"dateEpochDay":999999999999999}}"""
        val r = people("丙").restoreAll(ok(raw), today)
        assertEquals(1, r.people.size)
        assertEquals(LocalDate.of(2026, 12, 23), r.date)
        assertTrue(r.rosters.isNotEmpty())
        assertTrue(r.toText().startsWith("12/23（三）"))
    }

    @Test fun oldFileOpensOnToday() {
        val b = ok(exportBackup(arranged(), full = true, today = today))
        val r = people("別人").restoreAll(b, today + 3)
        assertEquals(today + 3, r.dateEpochDay)
        assertEquals(listOf("甲", "乙", "支援兵"), r.copy(dateEpochDay = today).let { it.namesOf(it.dutyRows(GUARD_ID)[0]) })
    }

    @Test fun fileNames() {
        assertEquals("編組助手_設定_20261223.json", backupFileName(false, today))
        assertEquals("編組助手_全部_20261223.json", backupFileName(true, today))
    }
}
