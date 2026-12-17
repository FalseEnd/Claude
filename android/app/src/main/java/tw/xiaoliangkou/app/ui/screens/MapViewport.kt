package tw.xiaoliangkou.app.ui.screens

import tw.xiaoliangkou.app.data.LatLng
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asinh
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.log2
import kotlin.math.sinh
import kotlin.math.tan

internal fun LatLng.coordinatesText(): String = String.format(Locale.US, "%.5f, %.5f", lat, lng)

/** 和圖磚相同的 Web Mercator 投影，經度走跨日界線也適用的短邊。 */
internal object MapViewport {
    const val MAX_LAT = 85.0511287798066
    data class Target(val lat: Double, val lng: Double, val zoom: Double)

    private val increments = intArrayOf(1, 2, 5, 10, 20, 50, 100, 200, 500, 1000, 2000, 5000, 10_000, 20_000,
        50_000, 100_000, 200_000, 500_000, 1_000_000, 2_000_000, 5_000_000, 10_000_000, 20_000_000)
    fun scale(maxMeters: Float): Int? = if (maxMeters.isFinite()) increments.lastOrNull { it <= maxMeters } else null

    fun longitude(degrees: Double): Double = ((degrees + 180.0) % 360.0 + 360.0) % 360.0 - 180.0
    private fun y(lat: Double) = asinh(tan(Math.toRadians(lat.coerceIn(-MAX_LAT, MAX_LAT)))) / (2.0 * PI)
    private fun latitude(y: Double) = Math.toDegrees(atan(sinh(y * 2.0 * PI)))

    /** width、height 已扣掉搜尋框、按鈕和頭像邊界。tile 是 0 級圖磚的實際像素寬度。 */
    fun fit(a: LatLng, b: LatLng, width: Int, height: Int, tile: Int): Target {
        val delta = longitude(b.lng - a.lng)
        val ya = y(a.lat)
        val yb = y(b.lat)
        // 兩端都留誤差圈，粗略定位時避免把不確定性藏在畫面外。
        fun radius(p: LatLng): Double {
            val r = p.accuracyM?.takeIf { it.isFinite() && it > 0 } ?: return 0.0
            return r.coerceAtMost(100_000.0) / (40_075_017.0 * cos(Math.toRadians(p.lat.coerceIn(-MAX_LAT, MAX_LAT))))
        }
        val pad = 2.0 * maxOf(radius(a), radius(b))
        fun zoom(span: Double, pixels: Int) =
            log2(pixels.coerceAtLeast(1) / (tile.coerceAtLeast(1) * (span + pad).coerceAtLeast(1e-12)))
        val level = minOf(zoom(abs(delta) / 360, width), zoom(abs(yb - ya), height))
        return Target(latitude((ya + yb) / 2), longitude(a.lng + delta / 2), level.coerceIn(0.0, 16.5))
    }
}
