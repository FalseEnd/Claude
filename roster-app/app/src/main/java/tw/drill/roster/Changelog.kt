package tw.drill.roster

/**
 * 版本紀錄：最新的放最前面。
 *
 * 發新版時：
 * 1. 在最前面加一筆（版本號規則見 README「版本管理」）
 * 2. app/build.gradle.kts 的 versionName 改成同一個版本、versionCode 改成這份清單的筆數
 *    （LogicTest.versionMatchesChangelog 會檢查兩邊一致）
 */
data class Release(val version: String, val date: String, val notes: List<String>)

val RELEASES: List<Release> = listOf(
    Release(
        "2.7.0", "2026-12-09",
        listOf(
            "新的 App 圖示：軍綠漸層底加名單卡片，選中的那一列跟 App 裡選中的樣子一樣",
            "支援 Android 13 以上的主題圖示（桌面圖示跟著桌布配色）",
        ),
    ),
    Release(
        "2.6.0", "2026-12-09",
        listOf(
            "設定頁底部分頁重新設計：選中的分頁有膠囊底色並換成實心圖示",
            "換分頁時膠囊會滑過去、圖示彈一下，人數變動時數字會上下滑動",
            "選人時不再加打勾（名字不會被擠寬）：選中的名字反白顯示，有設定底色的人外圈保留自己的顏色",
        ),
    ),
    Release(
        "2.5.0", "2026-12-09",
        listOf(
            "設定頁的分頁（人員、事故、編組、勤務）移到底部，單手好按",
            "「已刪除」等提示改成小膠囊，不再佔掉一整列；點一下就能復原，幾秒後自動消失",
        ),
    ),
    Release(
        "2.4.0", "2026-12-08",
        listOf(
            "加入版本管理：設定頁右上角 ⓘ 可以看目前版本和每一版更新了什麼",
            "更新後第一次打開會顯示這次的更新內容",
        ),
    ),
    Release("2.3.1", "2026-12-08", listOf("修正按設定會閃退")),
    Release(
        "2.3.0", "2026-12-08",
        listOf("餐勤不分早午晚餐，每天直接列人（設定裡可以改回分時段）", "貼上整週餐勤時，當天找到的人都算進去"),
    ),
    Release(
        "2.2.0", "2026-12-08",
        listOf("餐勤直接算在事故裡：算進事故人數、不算實到、不用分配編組（設定裡可以關掉）"),
    ),
    Release(
        "2.1.0", "2026-12-08",
        listOf(
            "日期後面加星期，例如 12/08（二）",
            "複製文字拿掉【事故】【編組】標題",
            "衛哨、餐勤改成每天一張表，可以貼上整週名單自動辨識日期、時段和人名，再手動修改",
            "編組和勤務之間加分隔線，樣式可以在預覽裡換或自訂",
        ),
    ),
    Release("2.0.0", "2026-12-08", listOf("全新簡約介面", "編組分上午、下午各排一次", "人員可以設定名字底色")),
    Release(
        "1.4.0", "2026-12-08",
        listOf("衛哨整點時段不寫分鐘（06-08）", "操課不分項目", "射擊編組加上佈置靶場勤務", "拿掉「XX員」的員"),
    ),
    Release("1.3.0", "2026-12-08", listOf("編組種類可以自己新增、改名，預設操課、週保養、射擊、測驗、連主檢")),
    Release("1.2.0", "2026-12-08", listOf("新增射擊編組（射擊波次）", "新增衛哨時間表，時段可以自己新增修改")),
    Release("1.1.0", "2026-12-08", listOf("實到、應到、事故放在同一行")),
    Release("1.0.0", "2026-12-08", listOf("第一版：操課、週保養編組，事故登記，點選人員分配，一鍵複製")),
)

val CURRENT_RELEASE: Release get() = RELEASES.first()

/** 從 lastSeen 版本之後新增的版本（lastSeen 找不到就只回傳目前版本）。 */
fun releasesSince(lastSeen: String?): List<Release> {
    val i = RELEASES.indexOfFirst { it.version == lastSeen }
    return if (i < 0) listOf(CURRENT_RELEASE) else RELEASES.take(i)
}
