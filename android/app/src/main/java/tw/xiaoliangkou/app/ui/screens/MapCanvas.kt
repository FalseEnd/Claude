package tw.xiaoliangkou.app.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Point
import android.graphics.drawable.BitmapDrawable
import android.view.MotionEvent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.TileSystem
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.Projection
import org.osmdroid.views.overlay.DefaultOverlayManager
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Overlay
import tw.xiaoliangkou.app.data.AppState
import tw.xiaoliangkou.app.data.Avatars
import tw.xiaoliangkou.app.data.LatLng
import tw.xiaoliangkou.app.data.Place
import tw.xiaoliangkou.app.data.PlaceHit
import tw.xiaoliangkou.app.ui.components.drawIllustratedSymbol
import tw.xiaoliangkou.app.ui.theme.Cute
import kotlin.math.hypot
import kotlin.math.roundToInt

/** 只在初次載入或補到第二個位置時自動構圖。使用者一旦拖曳、搜尋或選點，就保留他的視角。 */
internal class MapCamera(
    private var lat: Double = Double.NaN,
    private var lng: Double = Double.NaN,
    private var zoom: Double = Double.NaN,
    var manual: Boolean = false,
) {
    private var view: MapView? = null
    private var framed = 0
    private var pending: ((MapView) -> Unit)? = null
    val center get() = if (lat.isFinite() && lng.isFinite()) LatLng(lat, lng) else null
    var selection by mutableStateOf<LatLng?>(null)
        private set
    var picking = false
        set(value) {
            field = value
            selection = if (value) center else null
        }

    fun from(map: MapView) {
        if (map.width == 0 || map.height == 0) return
        val c = map.mapCenter
        lat = c.latitude
        lng = MapViewport.longitude(c.longitude)
        zoom = map.zoomLevelDouble
        if (picking) selection = center
    }

    fun attach(map: MapView, seed: LatLng?) {
        view = map
        if (center != null && zoom.isFinite()) {
            map.controller.setZoom(zoom)
            map.controller.setCenter(GeoPoint(lat, lng))
        } else {
            map.controller.setZoom(if (seed != null) 15.0 else 8.0)
            map.controller.setCenter(if (seed != null) GeoPoint(seed.lat, seed.lng) else GeoPoint(23.7, 120.95))
        }
    }

    fun detach(map: MapView) {
        if (view === map) {
            view = null
            pending = null
        }
    }

    fun initial(me: LatLng?, partner: LatLng?) {
        val map = view ?: return
        val pts = listOfNotNull(me, partner)
        if (map.width == 0 || map.height == 0) {
            map.post { if (view === map && map.width > 0) initial(me, partner) }
            return
        }
        pending?.let { pending = null; it(map); return }
        if (manual || pts.size <= framed) return
        framed = pts.size
        val first = pts.first()
        move(map, first, partner ?: first, if (pts.size == 1) 15.5 else null, false)
    }

    fun takeControl() {
        manual = true
        pending = null
        view?.let { map ->
            if (map.isAnimating) map.controller.stopAnimation(false)
            map.controller.stopPanning()
            from(map)
        }
    }

    fun focus(a: LatLng, b: LatLng = a, level: Double? = null, animate: Boolean = true) {
        if (!a.valid || !b.valid) return
        takeControl()
        val map = view
        if (map == null || map.width == 0) pending = { move(it, a, b, level, animate) }
        else move(map, a, b, level, animate)
    }

    fun zoomBy(delta: Int) {
        takeControl()
        view?.let { map -> map.controller.zoomTo((map.zoomLevelDouble + delta).coerceIn(0.0, 19.0), 260L) }
    }

    private fun move(map: MapView, a: LatLng, b: LatLng, level: Double?, animate: Boolean) {
        val dp = map.resources.displayMetrics.density
        val t = MapViewport.fit(a, b, map.width - (96 * dp).roundToInt(), map.height - (190 * dp).roundToInt(),
            TileSystem.getTileSize())
        val z = if (level != null && level.isFinite()) {
            if (a.accuracyM == null) level else minOf(t.zoom, level)
        } else t.zoom
        val position = GeoPoint(t.lat, t.lng)
        if (animate && android.animation.ValueAnimator.areAnimatorsEnabled() &&
            kotlin.math.abs(map.mapCenter.longitude - t.lng) < 180.0) {
            map.controller.animateTo(position, z.coerceIn(0.0, 19.0), 420L)
        } else {
            map.controller.setZoom(z.coerceIn(0.0, 19.0))
            map.controller.setCenter(position)
        }
        from(map)
    }

    companion object {
        val saver = Saver<MapCamera, DoubleArray>(
            save = { doubleArrayOf(it.lat, it.lng, it.zoom, if (it.manual) 1.0 else 0.0) },
            restore = { MapCamera(it[0], it[1], it[2], it[3] == 1.0) },
        )
    }
}

/** 標點的範圍圈：半透明填色 + 外框，半徑依地圖縮放換算成像素 */
private class FenceOverlay(private val fences: List<Triple<GeoPoint, Float, Int>>) : Overlay() {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 3f }
    override fun draw(c: Canvas, pj: org.osmdroid.views.Projection) {
        fences.forEach { (gp, meters, color) ->
            val pt = pj.toPixels(gp, null)
            val r = pj.metersToPixels(meters, gp.latitude, pj.zoomLevel)
            fill.color = (color and 0x00FFFFFF) or 0x30000000
            stroke.color = color
            c.drawCircle(pt.x.toFloat(), pt.y.toFloat(), r, fill)
            c.drawCircle(pt.x.toFloat(), pt.y.toFloat(), r, stroke)
        }
    }
}

/** 圓形頭像（地圖標記用）：照片、表情或暱稱的最後一個字，外圈白邊 */
private fun avatarBitmap(context: Context, avatar: String?, name: String, color: Int, sizeDp: Int = 32): BitmapDrawable {
    val d = context.resources.displayMetrics.density
    return BitmapDrawable(context.resources, Avatars.circle(context, avatar, name, color, (sizeDp * d).toInt(), 3 * d))
}

/** 地點標記也使用手繪小圖，避免系統 emoji 字型改變地圖的樣子。 */
private fun emojiBitmap(context: Context, emoji: String, bg: Int): BitmapDrawable {
    val d = context.resources.displayMetrics.density
    val size = (34 * d).toInt()
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    p.color = android.graphics.Color.WHITE
    c.drawCircle(size / 2f, size / 2f, size / 2f, p)
    p.color = bg
    c.drawCircle(size / 2f, size / 2f, size / 2f - 2 * d, p)
    drawIllustratedSymbol(c, emoji, size * 0.18f, size * 0.18f, size * 0.64f)
    return BitmapDrawable(context.resources, bmp)
}

/** 搜尋結果的水滴形大頭針，尖端對準地點 */
private fun pinBitmap(context: Context, color: Int): BitmapDrawable {
    val d = context.resources.displayMetrics.density
    val w = (30 * d).toInt()
    val h = (40 * d).toInt()
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val cx = w / 2f
    val r = w / 2f - 2 * d
    val cy = r + 2 * d
    val shape = Path().apply {
        addCircle(cx, cy, r, Path.Direction.CW)
        op(Path().apply { moveTo(cx - r * 0.7f, cy + r * 0.7f); lineTo(cx, h - 2 * d); lineTo(cx + r * 0.7f, cy + r * 0.7f); close() }, Path.Op.UNION)
    }
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    p.color = color
    c.drawPath(shape, p)
    p.style = Paint.Style.STROKE
    p.strokeWidth = 2.5f * d
    p.color = android.graphics.Color.WHITE
    c.drawPath(shape, p)
    p.style = Paint.Style.FILL
    c.drawCircle(cx, cy, r * 0.38f, p)
    return BitmapDrawable(context.resources, bmp)
}

/**
 * 外層的頁面可以上下捲動，手指一按在地圖上就請外層不要搶走這次觸控，
 * 不然往上下拖地圖時，拖到一半會變成整頁在捲（地圖「斷觸」）。
 */
private class TouchMapView(context: Context) : MapView(context) {
    var onTouchStart: () -> Unit = {}

    // 本機底圖只補在正式圖磚下面，已緩存或正在下載的街道不會被蓋住。
    var fallback: Overlay? = null
        set(value) {
            if (field === value) return
            field = value
            invalidate()
        }

    init {
        overlayManager = object : DefaultOverlayManager(overlayManager.tilesOverlay) {
            override fun onDraw(canvas: Canvas, map: MapView) {
                fallback?.draw(canvas, map.projection)
                super.onDraw(canvas, map)
            }
        }
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
            parent?.requestDisallowInterceptTouchEvent(true)
            onTouchStart()
        }
        return super.dispatchTouchEvent(ev)
    }
}

private data class MapColors(val me: Int, val partner: Int, val meSoft: Int, val partnerSoft: Int, val thread: Int, val pin: Int)

/** 在螢幕座標畫出位置誤差、兩人的連線和頭像。靠在一起時把頭像並排，實際座標留在原點。 */
private class People(
    private val left: LatLng?,
    private val right: LatLng?,
    private val myImage: BitmapDrawable?,
    private val otherImage: BitmapDrawable?,
    private val col: MapColors,
    private val dp: Float,
    private val recent: Boolean,
    private val selected: GeoPoint?,
) : Overlay() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val line = Path()
    private val a = Point()
    private val b = Point()
    private val marker = Point()
    private val me = left?.let { GeoPoint(it.lat, it.lng) }
    private val partner = right?.let { GeoPoint(it.lat, it.lng) }

    override fun draw(c: Canvas, pj: Projection) {
        fun accuracy(position: LatLng?, pt: Point, color: Int) {
            val meters = position?.accuracyM ?: return
            val radius = pj.metersToPixels(meters.toFloat(), position.lat, pj.zoomLevel)
            if (!radius.isFinite() || radius < 12 * dp) return
            paint.style = Paint.Style.FILL
            paint.color = (color and 0x00FFFFFF) or 0x1D000000
            c.drawCircle(pt.x.toFloat(), pt.y.toFloat(), radius, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = dp * 1.4f
            paint.color = (color and 0x00FFFFFF) or 0x60000000
            c.drawCircle(pt.x.toFloat(), pt.y.toFloat(), radius, paint)
        }
        if (me != null) {
            pj.toPixels(me, a)
            accuracy(left, a, col.me)
        }
        if (partner != null) {
            pj.toPixels(partner, b)
            if (recent) accuracy(right, b, col.partner)
        }

        var ax = a.x.toFloat()
        var bx = b.x.toFloat()
        val ay = a.y.toFloat()
        val by = b.y.toFloat()
        if (me != null && partner != null) {
            val length = hypot(bx - ax, by - ay)
            val mid = (ax + bx) / 2
            if (length < 46f * dp) {
                val sign = if (bx >= ax) 1 else -1
                ax = mid - sign * 21f * dp
                bx = mid + sign * 21f * dp
            } else if (recent && kotlin.math.abs(bx - ax) <= TileSystem.MapSize(pj.zoomLevel) / 2) {
                val lift = minOf(36f * dp, length * 0.15f)
                line.rewind()
                line.moveTo(ax, ay)
                line.quadTo(mid, (ay + by) / 2 - lift, bx, by)
                paint.style = Paint.Style.STROKE
                paint.color = 0xDDFFFFFF.toInt()
                paint.strokeWidth = 5 * dp
                c.drawPath(line, paint)
                paint.color = col.thread
                paint.strokeWidth = 2.8f * dp
                c.drawPath(line, paint)
            }
        }
        // 圖釘的尖端留在原座標；人和標點重合時只移動頭像，用短線連回定位點。
        if (selected != null) {
            pj.toPixels(selected, marker)
            val cx = marker.x.toFloat()
            val cy = marker.y.toFloat()
            fun displaced(x: Float, y: Float, other: Float?): Float {
                if (kotlin.math.abs(x - cx) >= 39f * dp || y < cy - 58f * dp || y > cy + 21f * dp) return x
                val side = when {
                    cx < 62 * dp -> 1
                    cx > pj.screenRect.right - 62 * dp -> -1
                    other != null && other > x -> -1
                    other != null && other < x -> 1
                    x < cx -> -1
                    else -> 1
                }
                return cx + side * 42f * dp
            }
            val originalX = ax
            if (me != null) ax = displaced(ax, ay, if (partner == null) null else bx)
            if (partner != null) bx = displaced(bx, by, if (me == null) null else originalX)
        }
        fun leader(point: Point, x: Float, color: Int) {
            if (kotlin.math.abs(x - point.x) < 6f * dp) return
            val y = point.y.toFloat()
            paint.style = Paint.Style.STROKE
            paint.color = android.graphics.Color.WHITE
            paint.strokeWidth = 4.5f * dp
            c.drawLine(point.x.toFloat(), y, x, y, paint)
            paint.color = color
            paint.strokeWidth = 2f * dp
            c.drawLine(point.x.toFloat(), y, x, y, paint)
            paint.style = Paint.Style.FILL
            c.drawCircle(point.x.toFloat(), y, 3 * dp, paint)
        }
        if (me != null) leader(a, ax, col.me)
        if (partner != null) leader(b, bx, col.partner)
        fun avatar(image: BitmapDrawable?, x: Float, y: Float, faded: Boolean = false) {
            if (image == null) return
            val size = image.bitmap.width / 2f
            paint.style = Paint.Style.FILL
            paint.color = 0x1A623C48
            c.drawCircle(x, y + 2 * dp, size + dp, paint)
            paint.color = android.graphics.Color.WHITE
            c.drawCircle(x, y, size + 1.7f * dp, paint)
            paint.alpha = if (faded) 145 else 255
            c.drawBitmap(image.bitmap, x - size, y - size, paint)
        }
        avatar(myImage, ax, ay)
        avatar(otherImage, bx, by, faded = !recent)
    }
}

/** 整數比例尺，在拖曳選點及展開時才顯示，長度以此時畫面中心的緯度計算。 */
private class ScaleBar(private val dp: Float) : Overlay() {
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 11f * dp
        typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
        textAlign = Paint.Align.CENTER
        strokeCap = Paint.Cap.ROUND
    }
    private val path = Path()
    private var distance = 0
    private var label = ""

    override fun draw(c: Canvas, pj: Projection) {
        val ppm = pj.metersToPixels(1f)
        val meters = MapViewport.scale(86f * dp / ppm) ?: return
        if (meters != distance) {
            distance = meters
            label = if (meters < 1000) "$meters 公尺" else "${meters / 1000} 公里"
        }
        val w = meters * ppm
        val left = 24f * dp
        val y = pj.screenRect.bottom - 91 * dp
        val mid = left + w / 2f
        path.rewind()
        path.moveTo(left, y - 4f * dp)
        path.lineTo(left, y)
        path.lineTo(left + w, y)
        path.lineTo(left + w, y - 4f * dp)
        ink.style = Paint.Style.STROKE
        ink.strokeJoin = Paint.Join.ROUND
        ink.strokeWidth = 4.5f * dp
        ink.color = android.graphics.Color.WHITE
        c.drawPath(path, ink)
        ink.strokeWidth = 3f * dp
        c.drawText(label, mid, y - 5f * dp, ink)
        ink.color = 0xFF483E49.toInt()
        ink.strokeWidth = 1.6f * dp
        c.drawPath(path, ink)
        ink.style = Paint.Style.FILL
        c.drawText(label, mid, y - 5f * dp, ink)
    }
}

private data class MapContent(
    val places: List<Place>,
    val myId: String?,
    val me: LatLng?,
    val partner: LatLng?,
    val partnerRecent: Boolean,
    val myName: String,
    val myAvatar: String?,
    val partnerName: String,
    val partnerAvatar: String?,
    val pin: PlaceHit?,
    val colors: MapColors,
    val demo: Overlay?,
    val selectionRadius: Int?,
    val showScale: Boolean,
)

/** 標點和頭像快取；位置採樣時間或手機電量更新時，不重新解碼照片。 */
private class MapLayers(
    private val context: Context,
    private val map: MapView,
    private val gestures: Overlay,
    private val onPlace: (Place) -> Unit,
) {
    private var shown: MapContent? = null
    private val scale = ScaleBar(context.resources.displayMetrics.density)
    private val icons = android.util.LruCache<String, BitmapDrawable>(30)
    private fun icon(key: String, make: () -> BitmapDrawable) = icons.get(key) ?: make().also { icons.put(key, it) }

    fun show(c: MapContent) {
        if (c == shown) return
        shown = c
        val col = c.colors
        val layers = mutableListOf(gestures)
        c.demo?.let { layers += it }
        layers += FenceOverlay(c.places.map { p ->
            Triple(GeoPoint(p.lat, p.lng), p.radiusM.toFloat(), if (p.watchUser == c.myId) col.me else col.partner)
        })
        c.places.forEach { p ->
            if (c.pin?.let { it.lat == p.lat && it.lng == p.lng } == true) return@forEach
            val bg = if (p.watchUser == c.myId) col.meSoft else col.partnerSoft
            val emoji = placeEmoji(p.icon)
            layers += Marker(map).apply {
                position = GeoPoint(p.lat, p.lng)
                icon = icon("place:$emoji:$bg") { emojiBitmap(context, emoji, bg) }
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                title = p.name
                setInfoWindow(null)
                setOnMarkerClickListener { _, _ -> onPlace(p); true }
            }
        }
        val me = c.me?.let { icon("me:${c.myName}:${c.myAvatar.hashCode()}:${col.me}") {
            avatarBitmap(context, c.myAvatar, c.myName, col.me, 36)
        } }
        val partner = c.partner?.let { icon("other:${c.partnerName}:${c.partnerAvatar.hashCode()}:${col.partner}") {
            avatarBitmap(context, c.partnerAvatar, c.partnerName, col.partner, 38)
        } }
        layers += People(c.me, c.partner, me, partner, col, context.resources.displayMetrics.density, c.partnerRecent,
            c.pin?.let { GeoPoint(it.lat, it.lng) })
        c.pin?.let { hit ->
            layers += Marker(map).apply {
                position = GeoPoint(hit.lat, hit.lng)
                title = hit.title
                setInfoWindow(null)
                icon = icon("pin:${col.pin}") { pinBitmap(context, col.pin) }
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                setOnMarkerClickListener { _, _ -> true }
            }
        }
        c.selectionRadius?.let { radius ->
            layers += object : Overlay() {
                private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
                override fun draw(canvas: Canvas, pj: Projection) {
                    val pixels = pj.metersToPixels(radius.toFloat())
                    val x = map.width / 2f
                    val y = map.height / 2f
                    paint.color = col.pin
                    paint.alpha = 42
                    paint.style = Paint.Style.FILL
                    canvas.drawCircle(x, y, pixels, paint)
                    paint.alpha = 205
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = context.resources.displayMetrics.density * 1.8f
                    canvas.drawCircle(x, y, pixels, paint)
                }
            }
        }
        if (c.showScale) layers += scale
        map.overlays.clear()
        map.overlays.addAll(layers)
        map.invalidate()
    }
}

@Composable
internal fun OsmMap(
    s: AppState,
    me: LatLng?,
    camera: MapCamera,
    pin: PlaceHit?,
    selectionRadius: Int?,
    online: Boolean,
    fallback: Boolean,
    showScale: Boolean,
    onTouch: () -> Unit,
    onTap: () -> Unit,
    onPlace: (Place) -> Unit,
    onLongPress: (Double, Double) -> Unit,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val colors = MapColors(
        me = Cute.colors.me.toArgb(), partner = Cute.colors.partner.toArgb(),
        meSoft = Cute.colors.meSoft.toArgb(), partnerSoft = Cute.colors.partnerSoft.toArgb(),
        thread = Cute.colors.thread.toArgb(), pin = MaterialTheme.colorScheme.primary.toArgb(),
    )
    val loading = MaterialTheme.colorScheme.surfaceVariant.toArgb()
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.45f
    val localData by produceState<DemoMap?>(null, s.demo || fallback) {
        if (s.demo || fallback) value = withContext(Dispatchers.IO) {
            runCatching { DemoMap.read(context.resources) }.getOrNull()
        }
    }
    val canDownload by rememberUpdatedState(online)
    val tap by rememberUpdatedState(onTap)
    val touch by rememberUpdatedState(onTouch)
    val place by rememberUpdatedState(onPlace)
    val longPress by rememberUpdatedState(onLongPress)
    val partner = s.sharedLocation?.point
    val map = remember(camera, s.demo) {
        TouchMapView(context).apply {
            onTouchStart = { camera.takeControl(); touch() }
            setUseDataConnection(!s.demo && online)
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            isTilesScaledToDpi = true
            isVerticalMapRepetitionEnabled = false
            minZoomLevel = 0.0
            maxZoomLevel = 19.0
            camera.attach(this, me ?: partner)
            addMapListener(object : MapListener {
                fun changed(): Boolean {
                    camera.from(this@apply)
                    if (s.demo && width > 0 && height > 0) {
                        val download = canDownload && !DemoMap.covers(projection)
                        if (useDataConnection() != download) setUseDataConnection(download)
                    }
                    return false
                }
                override fun onScroll(event: ScrollEvent?) = changed()
                override fun onZoom(event: ZoomEvent?) = changed()
            })
        }
    }
    val scope = rememberCoroutineScope()
    val streets = remember(map, localData, dark) {
        localData?.overlay(context.resources.displayMetrics.density, dark, scope, map::postInvalidateOnAnimation)
    }
    val layers = remember(map) {
        MapLayers(context, map, MapEventsOverlay(object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(p: GeoPoint?): Boolean { tap(); return true }
            override fun longPressHelper(p: GeoPoint?): Boolean {
                if (p != null) longPress(p.latitude, MapViewport.longitude(p.longitude))
                return true
            }
        }), onPlace = { place(it) })
    }
    DisposableEffect(lifecycle, map) {
        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_RESUME -> map.onResume()
                Lifecycle.Event.ON_PAUSE -> map.onPause()
                else -> Unit
            }
        }
        lifecycle.addObserver(obs)
        onDispose {
            lifecycle.removeObserver(obs)
            camera.detach(map)
            map.onDetach()
        }
    }
    val content = MapContent(
        s.places.filter { LatLng(it.lat, it.lng).valid }, s.myId, me?.copy(recordedAt = null),
        partner?.copy(recordedAt = null), partner?.recent() == true,
        s.me?.displayName ?: "我", s.me?.avatarUrl, s.partnerName, s.partner?.avatarUrl, pin, colors, streets.takeIf { s.demo }, selectionRadius, showScale,
    )
    AndroidView(factory = { map }, modifier = Modifier.fillMaxSize()) { mv ->
        mv.fallback = streets.takeIf { fallback }
        val tiles = mv.overlayManager.tilesOverlay
        val background = if (mv.fallback == null) loading else android.graphics.Color.TRANSPARENT
        if (tiles.loadingBackgroundColor != background) {
            tiles.loadingBackgroundColor = background
            tiles.loadingLineColor = background
        }
        val download = online && (!s.demo || mv.width > 0 && !DemoMap.covers(mv.projection))
        if (mv.useDataConnection() != download) {
            mv.setUseDataConnection(download)
            mv.invalidate()
        }
        layers.show(content)
        camera.initial(me, partner)
    }
}
