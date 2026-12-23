package tw.drill.roster

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.LocalDate

/** 存檔和匯出檔共用的 JSON 設定。 */
internal val appJson = Json { ignoreUnknownKeys = true; encodeDefaults = true; explicitNulls = false }

private const val BACKUP_APP = "drill-roster"
/** 匯出檔的格式版本：改到舊版 App 讀不懂時才加 1。 */
private const val BACKUP_FORMAT = 1

/** 匯出檔。full＝連排好的事故、編組、勤務一起；否則只有設定。 */
@Serializable
data class Backup(
    val app: String = "",
    val format: Int = 0,
    val version: String = "",
    val exportedDay: Long = 0,
    val full: Boolean = false,
    val data: AppData = AppData(),
)

/** 只看檔頭：先確認是不是我們的檔案、版本讀不讀得懂，再讀內容。 */
@Serializable
private data class BackupHead(val app: String = "", val format: Int = 0)

sealed interface BackupResult {
    data class Ok(val backup: Backup) : BackupResult
    data class Error(val message: String) : BackupResult
}

/** 去掉排好的內容，只留名單、類別、項目、時段和分隔線。 */
fun AppData.settingsOnly(): AppData = copy(
    rosters = rosters.map { it.copy(assign = emptyMap(), pmAssign = emptyMap()) },
    duties = duties.map { it.copy(days = emptyMap()) },
    absences = emptyMap(),
    pm = false,
)

fun exportBackup(data: AppData, full: Boolean, today: Long): String = appJson.encodeToString(
    Backup.serializer(),
    Backup(BACKUP_APP, BACKUP_FORMAT, CURRENT_RELEASE.version, today, full, (if (full) data else data.settingsOnly()).copy(seenVersion = null)),
)

fun backupFileName(full: Boolean, today: Long): String {
    val d = LocalDate.ofEpochDay(today)
    return "編組助手_${if (full) "全部" else "設定"}_%04d%02d%02d.json".format(d.year, d.monthValue, d.dayOfMonth)
}

fun parseBackup(raw: String, today: Long): BackupResult {
    val text = raw.removePrefix("\uFEFF").trim()
    val head = runCatching { appJson.decodeFromString(BackupHead.serializer(), text) }.getOrNull()
    if (head == null || head.app != BACKUP_APP) return BackupResult.Error("這不是編組助手匯出的檔案")
    if (head.format > BACKUP_FORMAT) return BackupResult.Error("這個檔案是較新版本匯出的，請先更新 App")
    val b = runCatching { appJson.decodeFromString(Backup.serializer(), text) }.getOrNull()
        ?: return BackupResult.Error("檔案內容不完整，無法匯入")
    return BackupResult.Ok(b.copy(data = b.data.migrated().sanitized(today)))
}

/** 檔案可能被手動改過：重複的 id 或離譜的日期會讓畫面閃退，先整理掉。 */
private fun AppData.sanitized(today: Long): AppData = copy(
    people = people.distinctBy { it.id },
    absenceTypes = absenceTypes.distinctBy { it.id },
    rosters = rosters.distinctBy { it.id }.map { r -> r.copy(tasks = r.tasks.distinctBy { it.id }) }.ifEmpty { defaultRosters() },
    duties = duties.distinctBy { it.id }.map { d -> d.copy(slots = d.slots.distinctBy { it.id }) },
    dateEpochDay = if (dateEpochDay in today - 3650..today + 3650) dateEpochDay else today,
)

/** 全部匯入：整個換成檔案裡的內容。 */
fun AppData.restoreAll(b: Backup, today: Long): AppData = b.data.opened(today).copy(seenVersion = seenVersion)

/**
 * 只匯入設定：名單、類別、項目、時段、分隔線換成檔案裡的；
 * 目前排好的內容，對得到的（同 id，或名字一樣）照留，對不到的拿掉。
 */
fun AppData.restoreSettings(b: Backup): AppData {
    val s = b.data.settingsOnly()
    val person = idMap(people, s.people)
    val type = idMap(absenceTypes, s.absenceTypes)
    val rosterIds = idMap(rosters.map { Item(it.id, it.name) }, s.rosters.map { Item(it.id, it.name) })
    val dutyIds = idMap(duties.map { Item(it.id, it.name) }, s.duties.map { Item(it.id, it.name) })
    return s.copy(
        rosters = s.rosters.map { r ->
            val old = rosters.firstOrNull { rosterIds[it.id] == r.id } ?: return@map r
            val task = idMap(old.tasks, r.tasks)
            r.copy(assign = old.assign.remap(person, task), pmAssign = old.pmAssign.remap(person, task))
        },
        duties = s.duties.map { d ->
            val old = duties.firstOrNull { dutyIds[it.id] == d.id } ?: return@map d
            d.copy(days = old.days.mapValues { (_, rows) ->
                rows.map { e ->
                    val ids = e.people.mapNotNull { person[it] }.toSet()
                    e.copy(people = s.people.map { it.id }.filter { it in ids })
                }
            })
        },
        absences = absences.remap(person, type),
        currentId = rosterIds[currentId] ?: s.currentId,
        dateEpochDay = dateEpochDay,
        pm = pm,
        seenVersion = seenVersion,
    )
}

/** 舊清單的 id → 新清單的 id：先比 id，再比名字；對不到的不列。 */
private fun idMap(old: List<Item>, new: List<Item>): Map<String, String> {
    val ids = new.map { it.id }.toSet()
    val byName = new.associate { it.name to it.id }
    return old.mapNotNull { o -> (if (o.id in ids) o.id else byName[o.name])?.let { o.id to it } }.toMap()
}

private fun Map<String, String>.remap(keys: Map<String, String>, values: Map<String, String>): Map<String, String> =
    entries.mapNotNull { (k, v) -> keys[k]?.let { nk -> values[v]?.let { nk to it } } }.toMap()
