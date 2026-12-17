package tw.xiaoliangkou.app.ui.screens

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.ceil

/**
 * 本機底圖的投影。x、y 是四張圖磚的共同原點，tile 是單張圖磚在這個畫布的邊長。
 * 動畫時用相同投影換算舊圖的顯示位置，圖釘與街道在每個縮放層級都能對齊。
 */
internal data class StreetView(
    val x: Float, val y: Float, val tile: Float,
    val width: Int, val height: Int, val density: Float, val fine: Boolean,
) {
    /** 四周留出平移空間，限制最長邊，放到第 19 級也不會配置整張圖磚大小的紋理。 */
    fun buffered(): StreetView {
        val factor = minOf(1f, 1536f / (1.4f * maxOf(width, height)))
        val w = ceil(width * 1.4f * factor).toInt().coerceIn(1, 1536)
        val h = ceil(height * 1.4f * factor).toInt().coerceIn(1, 1536)
        return StreetView(
            (x - width / 2f) * factor + w / 2f, (y - height / 2f) * factor + h / 2f,
            tile * factor, w, h, density * factor, fine,
        )
    }

    fun project(target: StreetView, into: RectF) {
        val ratio = target.tile / tile
        val left = target.x - x * ratio
        val top = target.y - y * ratio
        into.set(left, top, left + width * ratio, top + height * ratio)
    }
}

/** 背景繪製兩張有大小上限的圖。手勢進行時只移動、縮放既有底圖，路名仍即時排版。 */
internal class StreetBuffer(
    private val scope: CoroutineScope,
    private val invalidate: () -> Unit,
    private val drawRoads: (Canvas, StreetView) -> Unit,
) {
    private class Frame(val bounds: StreetView, val bitmap: Bitmap)
    private val filter = Paint(Paint.FILTER_BITMAP_FLAG)
    private val dst = RectF()
    private var overview: Frame? = null
    private var detail: Frame? = null
    private var requested: StreetView? = null
    private var rendering: Job? = null

    private suspend fun render(bounds: StreetView) = withContext(Dispatchers.Default) {
        val bitmap = Bitmap.createBitmap(bounds.width, bounds.height, Bitmap.Config.ARGB_8888)
        drawRoads(Canvas(bitmap), bounds)
        bitmap.prepareToDraw()
        Frame(bounds, bitmap)
    }

    fun draw(canvas: Canvas, view: StreetView) {
        val high = detail
        high?.bounds?.project(view, dst)
        val covers = high != null && dst.contains(0f, 0f, view.width.toFloat(), view.height.toFloat())
        val frame = if (covers) high else overview
        if (frame != null) {
            frame.bounds.project(view, dst)
            canvas.drawBitmap(frame.bitmap, null, dst, filter)
        }
        val target = view.buffered()
        requested = when {
            !view.fine && target.tile in 410f..540f -> null
            covers && high.bounds.fine == view.fine && high.bounds.tile / target.tile in 0.86f..1.18f -> null
            else -> target
        }
        if (rendering?.isActive == true || (overview != null && requested == null)) return
        rendering = scope.launch {
            if (overview == null) {
                overview = render(StreetView(0f, 0f, 512f, 1024, 1024, 1.5f, false))
                invalidate()
            }
            // 合併短時間內連續的手勢，只畫最近一次的可見範圍。
            delay(90)
            val next = requested ?: return@launch
            detail = render(next)
            invalidate()
        }
    }
}
