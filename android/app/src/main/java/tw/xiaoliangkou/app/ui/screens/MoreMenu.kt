package tw.xiaoliangkou.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.StickyNote2
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import tw.xiaoliangkou.app.R
import tw.xiaoliangkou.app.data.AppState
import tw.xiaoliangkou.app.ui.components.CuteCard
import tw.xiaoliangkou.app.ui.components.CuteField
import tw.xiaoliangkou.app.ui.components.MenuRow
import tw.xiaoliangkou.app.ui.theme.Cute

internal data class MoreEntry(
    val route: String, val title: String, val subtitle: String,
    val icon: ImageVector, val tint: Color, val background: Color,
    val aliases: String = "", val illustration: Int? = null,
) {
    fun matches(terms: List<String>): Boolean = terms.all { term ->
        title.contains(term, ignoreCase = true) || subtitle.contains(term, ignoreCase = true) ||
            aliases.contains(term, ignoreCase = true)
    }
}

internal data class MenuGroup(val name: String, val entries: List<MoreEntry>)

@Composable
internal fun moreMenu(s: AppState, locked: Boolean, query: String): List<MenuGroup> {
    val c = Cute.colors
    val colors = MaterialTheme.colorScheme
    val groups = listOf(
        MenuGroup("我們的日常", listOf(
            MoreEntry(s.petRoute(), "我們的寵物", petMenuText(s), Icons.Rounded.Pets, c.peach, c.butter.copy(.3f),
                "貓咪 狗狗 養貓 養狗 領養 散步 餵食 陪玩 摸摸 梳毛 洗澡", R.drawable.pet_item_paw),
            MoreEntry("memos", "備忘錄", "文字、照片、語音，可以放在桌面", Icons.AutoMirrored.Rounded.StickyNote2,
                c.peach, c.peach.copy(.25f), "筆記 錄音"),
            MoreEntry("mood", "心情紀錄", "設定今天的心情，看看這週", Icons.Rounded.EmojiEmotions, c.butter, c.butter.copy(.25f)),
            MoreEntry("anniv", "紀念日", "生日、週年、里程碑提醒", Icons.Rounded.Favorite, c.partner, c.partnerSoft,
                "周年", R.drawable.shortcut_anniversary),
            MoreEntry("cycle", "經期", if (s.cycleVisible) "預測、排卵日、易孕期" else "尚未開始",
                Icons.Rounded.WaterDrop, c.period, c.periodSoft, "月經 生理期", R.drawable.shortcut_cycle),
            MoreEntry("fortune", "星座運勢與御神籤", "今天的運勢、兩人速配、抽一支籤", Icons.Rounded.AutoAwesome, c.lavender, c.fertileSoft, "抽籤"),
            MoreEntry("weather", "天氣與外出建議", "兩邊的天氣、空氣品質，提醒 ${s.partnerName} 要注意什麼",
                Icons.Rounded.WbSunny, c.butter, c.butter.copy(.3f), "氣溫 下雨"),
        )),
        MenuGroup("個人資料與紀錄", listOf(
            MoreEntry("profile", "我的資料", "暱稱、生日、身高、血型…${s.partnerName} 也看得到", Icons.Rounded.Badge, c.me, c.meSoft, "名字"),
            MoreEntry("partner", "${s.partnerName} 的資料與備註", "對方的資料，和只有你看得到的備註", Icons.Rounded.FavoriteBorder, c.partner, c.partnerSoft, "另一半"),
            MoreEntry("history", "歷史紀錄", "所有互動的時間軸", Icons.Rounded.History, c.lavender, c.fertileSoft, "安撫 訊息"),
        )),
        MenuGroup("設定與隱私", buildList {
            add(MoreEntry("privacy", "分享與隱私", if (s.mySharing?.paused == true) "暫停分享中" else "決定 ${s.partnerName} 能看到什麼",
                Icons.Rounded.Shield, c.mint, colors.secondaryContainer, "位置 定位 暫停分享"))
            add(MoreEntry("security", "App 安全性", if (locked) "已上鎖 · 指紋、臉部或密碼" else "用指紋、臉部或密碼鎖住小倆口",
                Icons.Rounded.Lock, c.lavender, c.fertileSoft, "解鎖 上鎖"))
            add(MoreEntry("notif", "通知設定", "通知列顯示 ${s.partnerName} 的狀態、想收到哪些通知",
                Icons.Rounded.Notifications, c.peach, c.peach.copy(.25f), "推播 提醒"))
            add(MoreEntry("widgets", "桌面小工具", "在桌面看在一起的天數、${s.partnerName} 的狀態、備忘錄",
                Icons.Rounded.Widgets, c.butter, c.butter.copy(.25f), "Widget"))
            if (s.demo) {
                add(MoreEntry("demo", "示範控制台", "扮演 ${s.partnerName}，看看會跳出什麼通知",
                    Icons.Rounded.Science, c.lavender, c.fertileSoft, "體驗"))
            } else {
                add(MoreEntry("permissions", "權限與背景執行", "位置、通知、省電、自動記帳", Icons.Rounded.Tune, c.me, c.meSoft, "定位 電池"))
                val gains = upgradeGains(s)
                val subtitle = when {
                    s.schemaOutdated -> "資料庫需要更新，點這裡看怎麼做"
                    gains.isNotEmpty() -> "可以再更新一次資料庫（${gains.joinToString("、") { it.first }}）"
                    else -> "連線、邀請另一半、GIPHY 貼圖、改密碼、登出"
                }
                add(MoreEntry("account", "Supabase 與帳號", subtitle, Icons.Rounded.Cloud, c.sky, c.meSoft,
                    "帳戶 資料庫 邀請 連線 密碼 登出 GIPHY 貼圖"))
            }
        }),
    )
    if (query.isBlank()) return groups
    val terms = query.trim().split(Regex("\\s+"))
    return groups.mapNotNull { group ->
        val results = group.entries.filter { it.matches(terms) }
        if (results.isEmpty()) null else MenuGroup(group.name, results)
    }
}

@Composable
internal fun MenuSection(group: MenuGroup, open: (String) -> Unit) {
    CuteCard {
        Text(group.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 4.dp))
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            group.entries.forEach { entry ->
                MenuRow(entry.icon, entry.tint, entry.background, entry.title, entry.subtitle, illustration = entry.illustration) {
                    open(entry.route)
                }
            }
        }
    }
}

@Composable
internal fun MenuSearch(query: String, change: (String) -> Unit, close: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        CuteField(query, change, "搜尋功能", modifier = Modifier.weight(1f).focusRequester(focus),
            placeholder = "試試看「寵物」或「通知」",
            trailing = {
                if (query.isNotEmpty()) IconButton({ change("") }) {
                    Icon(Icons.Rounded.Close, "清除搜尋")
                }
            })
        TextButton(close) { Text("取消") }
    }
}
