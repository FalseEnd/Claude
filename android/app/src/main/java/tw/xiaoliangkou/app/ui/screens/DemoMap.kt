package tw.xiaoliangkou.app.ui.screens

import android.content.res.Resources
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Point
import android.graphics.RectF
import android.graphics.Typeface
import kotlinx.coroutines.CoroutineScope
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.TileSystem
import org.osmdroid.views.Projection
import org.osmdroid.views.overlay.Overlay
import tw.xiaoliangkou.app.R
import java.lang.ref.SoftReference
import java.nio.ByteBuffer
import java.util.zip.GZIPInputStream
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.sinh

/**
 * 示範和離線備用的四張台北圖磚。載入時先做好路網路徑，拖曳時跟著真正的地圖投影平移縮放。
 * OpenFreeMap © OpenMapTiles © OpenStreetMap contributors，資料授權見 assets/demo-map-license.txt。
 */
internal class DemoMap private constructor(private val tiles: List<List<Path>>, private val labels: List<Label>) {
    private class Label(val kind: Int, val x: Int, val y: Int, val angle: Int, val name: String)

    companion object {
        private const val EXTENT = 4096
        private const val WORLD = 8192.0
        private val origin = GeoPoint(Math.toDegrees(atan(sinh(PI * (1.0 - 2.0 * 3506 / WORLD)))), 6861 * 360 / WORLD - 180)

        /** 示範路線範圍內不需要下載網路圖磚，移出範圍才恢復正常的地圖服務。 */
        fun covers(pj: Projection): Boolean {
            if (pj.zoomLevel < 12.0) return false
            val start = pj.toPixels(origin, null)
            val side = 2 * TileSystem.MapSize(pj.zoomLevel) / WORLD
            val bounds = pj.screenRect
            return start.x <= bounds.left && start.y <= bounds.top &&
                start.x + side >= bounds.right && start.y + side >= bounds.bottom
        }

        // 只快取不可變的幾何資料。顏色、字級、畫面投影仍各自建立，不會留下 Activity。
        private var cached = SoftReference<DemoMap>(null)

        @Synchronized
        fun read(res: Resources): DemoMap {
            cached.get()?.let { return it }
            // 一次解壓到記憶體，省去逐一讀取每條道路上數十萬個座標的串流開銷。
            val bytes = res.openRawResource(R.raw.demo_taipei).use { stream ->
                GZIPInputStream(stream, 32 * 1024).use { it.readBytes() }
            }
            val input = ByteBuffer.wrap(bytes)
            fun n() = input.short.toInt()
            check(n() == 1)
            val tiles = List(4) {
                List(12) { layer ->
                    Path().apply {
                        repeat(n()) {
                            val size = n()
                            moveTo(n().toFloat(), n().toFloat())
                            repeat(size - 1) { lineTo(n().toFloat(), n().toFloat()) }
                            if (layer < 5) close()
                        }
                    }
                }
            }
            val labels = List(n()) {
                Label(n(), n(), n(), n(), ByteArray(n()).also { input.get(it) }.decodeToString())
            }
            return DemoMap(tiles, labels).also { cached = SoftReference(it) }
        }
    }

    fun overlay(density: Float, dark: Boolean, scope: CoroutineScope, invalidate: () -> Unit): Overlay =
        Streets(density, dark, scope, invalidate)

    private inner class Streets(
        private val dp: Float, private val dark: Boolean, scope: CoroutineScope, invalidate: () -> Unit,
    ) : Overlay() {
        private val buffer = StreetBuffer(scope, invalidate, ::drawRoads)
        private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            strokeJoin = Paint.Join.ROUND
        }
        private val colors = if (dark) intArrayOf(
            0x355956, 0x554951, 0x643F54, 0x494257, 0x355679, 0x776A7B,
            0x494755, 0x585465, 0x625B69, 0x756873, 0xAE806E, 0xC58F76,
        ) else intArrayOf(
            0xB8DFC7, 0xE5E0EE, 0xF5D8DF, 0xF4E3D6, 0xADD9EF, 0xCAC0CB,
            0xFFFDFA, 0xFFFFFF, 0xFFFFFF, 0xFFE7C2, 0xFFDAA2, 0xFFC48E,
        )
        private val widths = floatArrayOf(0f, 0f, 0f, 0f, 0f, 1.5f, 0.8f, 1.6f, 2.8f, 3.5f, 4.4f, 5f)
        private val start = Point()
        private val used = ArrayList<RectF>()
        private val candidate = RectF()

        override fun draw(canvas: Canvas, pj: Projection) {
            if (pj.zoomLevel < 12.0) return
            pj.toPixels(origin, start)
            val size = (TileSystem.MapSize(pj.zoomLevel) / WORLD).toFloat()
            if (start.x >= canvas.width || start.y >= canvas.height || start.x + size * 2 < 0 || start.y + size * 2 < 0) return
            val view = StreetView(start.x.toFloat(), start.y.toFloat(), size, canvas.width, canvas.height, dp, pj.zoomLevel >= 14.0)
            // 硬體畫布的巨大路徑會產生整張圖磚大小的 GPU 紋理。靜態影像的軟體畫布可直接裁切。
            if (canvas.isHardwareAccelerated) buffer.draw(canvas, view) else drawRoads(canvas, view)
            drawNames(canvas, size / EXTENT, pj.zoomLevel)
        }

        private fun drawRoads(canvas: Canvas, view: StreetView) {
            val brush = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                strokeJoin = Paint.Join.ROUND
                strokeCap = Paint.Cap.ROUND
            }
            val size = view.tile
            val scale = size / EXTENT
            val roadWidth = (size / (1024f * view.density)).coerceIn(0.65f, 2.3f) * view.density / scale
            for ((index, layers) in tiles.withIndex()) {
                val left = view.x + index / 2 * size
                val top = view.y + index % 2 * size
                if (left > canvas.width || top > canvas.height || left + size < 0 || top + size < 0) continue
                val save = canvas.save()
                canvas.translate(left, top)
                canvas.scale(scale, scale)
                canvas.clipRect(0f, 0f, EXTENT + 0.5f, EXTENT + 0.5f)
                canvas.drawColor(if (dark) 0xFF363543.toInt() else 0xFFF3EEE6.toInt())
                for ((i, path) in layers.withIndex()) {
                    if (i == 6 && !view.fine) continue
                    brush.color = colors[i] or (0xFF shl 24)
                    brush.style = if (i < 5) Paint.Style.FILL else Paint.Style.STROKE
                    brush.strokeWidth = widths[i] * roadWidth
                    canvas.drawPath(path, brush)
                }
                canvas.restoreToCount(save)
            }
        }

        private fun drawNames(canvas: Canvas, scale: Float, zoom: Double) {
            used.clear()
            for (label in labels) {
                if (label.kind == 2 && zoom < 15.0 || label.kind == 1 && zoom < 13.3) continue
                val x = start.x + label.x * scale
                val y = start.y + label.y * scale
                if (x !in 0f..canvas.width.toFloat() || y !in 0f..canvas.height.toFloat()) continue
                val station = label.kind == 0
                text.textSize = (if (station) 11f else 10f) * dp
                val half = text.measureText(label.name) / 2 + 5 * dp
                val tall = 10 * dp
                val horizontal = label.angle in -45..45
                val dx = if (horizontal) half else tall
                val dy = if (horizontal) tall else half
                candidate.set(x - dx, y - dy, x + dx, y + dy)
                if (candidate.left < 0 || candidate.right > canvas.width || candidate.top < 0 ||
                    candidate.bottom > canvas.height || used.any { RectF.intersects(it, candidate) }) continue
                used += RectF(candidate)
                val save = canvas.save()
                canvas.translate(x, y)
                if (!station) canvas.rotate(label.angle.toFloat())
                text.style = Paint.Style.STROKE
                text.strokeWidth = 3f * dp
                text.color = if (dark) 0xFF39374B.toInt() else 0xFFFFFDF8.toInt()
                val line = (if (station) 4 else 3) * dp
                canvas.drawText(label.name, 0f, line, text)
                text.style = Paint.Style.FILL
                text.color = if (dark) 0xFFEBE1E7.toInt() else if (station) 0xFF476580.toInt() else 0xFF85746C.toInt()
                canvas.drawText(label.name, 0f, line, text)
                if (station) {
                    text.color = 0xFF7298C5.toInt()
                    canvas.drawCircle(0f, -10 * dp, 3.5f * dp, text)
                    text.color = android.graphics.Color.WHITE
                    canvas.drawCircle(0f, -10 * dp, 1.6f * dp, text)
                }
                canvas.restoreToCount(save)
            }
        }
    }
}
