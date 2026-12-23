package tw.drill.roster

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate

/** 所有資料存成一段 JSON，放在手機本機。 */
class RosterStore(context: Context) {
    private val prefs = context.getSharedPreferences("roster", Context.MODE_PRIVATE)

    fun load(today: Long): AppData = prefs.getString("data", null)
        ?.let { runCatching { appJson.decodeFromString<AppData>(it) }.getOrNull() }
        ?.opened(today)
        // 新安裝：不用顯示更新內容
        ?: AppData(dateEpochDay = today).markSeen()

    fun save(d: AppData) = prefs.edit().putString("data", appJson.encodeToString(AppData.serializer(), d)).apply()
}

class RosterViewModel(app: Application) : AndroidViewModel(app) {
    private val store = RosterStore(app)
    private val _data = MutableStateFlow(store.load(LocalDate.now().toEpochDay()))
    val data: StateFlow<AppData> = _data.asStateFlow()

    fun update(f: (AppData) -> AppData) {
        val next = f(_data.value)
        _data.value = next
        store.save(next)
    }
}
