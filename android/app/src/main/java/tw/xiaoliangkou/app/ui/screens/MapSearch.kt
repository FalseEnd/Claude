package tw.xiaoliangkou.app.ui.screens

import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.mapSaver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import tw.xiaoliangkou.app.core.Geo
import tw.xiaoliangkou.app.data.LatLng
import tw.xiaoliangkou.app.data.Place
import tw.xiaoliangkou.app.data.PlaceHit
import tw.xiaoliangkou.app.data.PlaceSearch
import tw.xiaoliangkou.app.data.PlaceSearcher
import java.io.IOException

internal data class MapResult(val hit: PlaceHit, val savedId: String? = null) {
    val point get() = LatLng(hit.lat, hit.lng)

    fun distanceFrom(me: LatLng?): Double? {
        if (me == null || !me.valid || !point.valid) return null
        val distance = Geo.distance(me.lat, me.lng, hit.lat, hit.lng)
        return distance.takeIf { it > (me.accuracyM ?: 0.0) }
    }

    /** 尚未儲存的地點也要能由另一支手機離線回到同一點。地點欄最多 40 個字元。 */
    fun dateAddress(): String {
        val coords = point.coordinatesText()
        val label = hit.title.trim().takeIf { it.isNotEmpty() && it != "座標位置" } ?: return coords
        val prefix = label.take(40 - coords.length - 2).trimEnd { it.isHighSurrogate() || it.isWhitespace() }
        return "$prefix（$coords）"
    }
}

internal fun Place.result() = MapResult(PlaceHit(name, "已儲存 · 半徑 $radiusM 公尺", lat, lng, 16.0), id)

/** 只在送出時向外搜尋。新查詢、清空、手動選點都會取消舊工作，忽略無法取消的舊回呼。 */
internal class MapSearch(private val scope: CoroutineScope, private val source: PlaceSearcher) {
    var query by mutableStateOf("")
        private set
    var busy by mutableStateOf(false)
        private set
    var results by mutableStateOf<List<MapResult>>(emptyList())
        private set
    var selected by mutableStateOf<MapResult?>(null)
        private set
    var message by mutableStateOf<String?>(null)
    private var job: Job? = null
    private var generation = 0L

    val hasContent get() = busy || message != null || results.isNotEmpty() || selected != null || query.isNotEmpty()

    /** 只還原同一位使用者與配對的輸入或選點，還原畫面不重新送出搜尋。 */
    companion object {
        fun saver(scope: CoroutineScope, source: PlaceSearcher, userId: String?, pairId: String?) = mapSaver(
            save = { state: MapSearch ->
                val selection = state.selected
                mapOf("user" to userId, "pair" to pairId, "query" to state.query,
                    "savedId" to selection?.savedId, "name" to selection?.hit?.title,
                    "subtitle" to selection?.hit?.subtitle, "lat" to selection?.hit?.lat,
                    "lng" to selection?.hit?.lng, "zoom" to selection?.hit?.zoom)
            },
            restore = { values ->
                if (values["user"] != userId || values["pair"] != pairId) null else MapSearch(scope, source).apply {
                    edit(values["query"] as? String ?: "")
                    val lat = values["lat"] as? Double
                    val lng = values["lng"] as? Double
                    if (lat != null && lng != null && LatLng(lat, lng).valid) {
                        val hit = PlaceHit(values["name"] as? String ?: "", values["subtitle"] as? String ?: "",
                            lat, lng, values["zoom"] as? Double ?: 16.0)
                        pick(MapResult(hit, values["savedId"] as? String))
                    }
                }
            },
        )
    }

    fun stop() {
        generation++
        job?.cancel()
        job = null
        busy = false
    }

    fun dismiss(keepText: Boolean = false) {
        stop()
        if (!keepText) query = ""
        message = null
        results = emptyList()
        selected = null
    }

    fun edit(value: String) {
        dismiss()
        query = value.take(200)
    }

    fun pick(item: MapResult) {
        dismiss()
        selected = item
    }

    fun run(places: List<Place>, near: LatLng?, choose: (MapResult) -> Unit, localOnly: Boolean = false) {
        val text = query.trim()
        if (text.isEmpty() || busy) return
        dismiss(keepText = true)
        val named = text.endsWith('）') && '（' in text
        val coordinates = PlaceSearch.coordinates(if (named) text.substringAfterLast('（').dropLast(1) else text)
        if (coordinates != null) {
            if (!coordinates.valid) message = "請依序輸入緯度（−90 到 90）、經度（−180 到 180）"
            else {
                val label = if (named) text.substringBeforeLast('（').trim().ifBlank { "座標位置" } else "座標位置"
                choose(MapResult(PlaceHit(label, coordinates.coordinatesText(), coordinates.lat, coordinates.lng)))
            }
            return
        }
        val saved = places.filter { it.name.contains(text, ignoreCase = true) && LatLng(it.lat, it.lng).valid }
            .sortedByDescending { it.name.equals(text, ignoreCase = true) }.map { it.result() }
        if (saved.isNotEmpty()) {
            if (saved.size == 1 && saved.first().hit.title.equals(text, ignoreCase = true)) {
                choose(saved.first())
            } else {
                results = saved
            }
            return
        }
        if (localOnly) {
            // 刪除標點後，舊約會可能只剩私人名稱。由使用者決定要不要把文字交給地址服務。
            message = "找不到對應的標點。按「搜尋」可用地址服務查詢。"
            return
        }
        val id = generation
        busy = true
        job = scope.launch {
            try {
                val hits = withTimeoutOrNull(16_000) { source.search(text, near) } ?: throw IOException("timeout")
                if (id != generation || !isActive) return@launch
                val valid = hits.filter { LatLng(it.lat, it.lng).valid }.map { MapResult(it) }
                when (valid.size) {
                    0 -> message = "找不到「$text」，試試加上縣市或路名"
                    1 -> choose(valid.first())
                    else -> results = valid
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (id == generation) message = "搜尋失敗，請確認網路連線"
            } finally {
                if (id == generation) busy = false
            }
        }
    }
}
