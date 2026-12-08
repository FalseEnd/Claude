package tw.drill.roster

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import java.time.LocalDate

private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; explicitNulls = false }

/** 所有資料存成一段 JSON，放在手機本機。 */
class RosterStore(context: Context) {
    private val prefs = context.getSharedPreferences("roster", Context.MODE_PRIVATE)

    fun load(): AppData = prefs.getString("data", null)
        ?.let { runCatching { json.decodeFromString<AppData>(it) }.getOrNull() }
        ?.migrated()
        ?: AppData()

    fun save(d: AppData) = prefs.edit().putString("data", json.encodeToString(AppData.serializer(), d)).apply()
}

class RosterViewModel(app: Application) : AndroidViewModel(app) {
    private val store = RosterStore(app)
    private val _data = MutableStateFlow(store.load().let { d ->
        // 日期停在過去的話，打開時自動跳到今天
        val today = LocalDate.now().toEpochDay()
        if (d.dateEpochDay < today) d.copy(dateEpochDay = today) else d
    })
    val data: StateFlow<AppData> = _data.asStateFlow()

    fun update(f: (AppData) -> AppData) {
        val next = f(_data.value)
        _data.value = next
        store.save(next)
    }
}
