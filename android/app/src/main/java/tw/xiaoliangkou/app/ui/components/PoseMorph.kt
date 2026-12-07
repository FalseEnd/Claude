package tw.xiaoliangkou.app.ui.components

import android.content.res.Resources
import android.util.LruCache
import tw.xiaoliangkou.app.R
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Each coat has matching horizontal strips through its painted features and outline.
 * Both coordinates increase along their respective axes. The interpolated outline
 * therefore stays ordered, including when a crouching cat turns to the right.
 */
internal object PoseMorph {
    const val GRID = 32
    const val STRIDE = (GRID + 1) * 2
    private const val CELL_SIZE = STRIDE * (GRID + 1)
    private const val COATS = 15
    private var charts: ShortArray? = null

    private data class Key(val coat: Int, val source: CatDrawing, val target: CatDrawing, val mirrored: Boolean)
    private val cache = LruCache<Key, Correspondence>(24)

    @Synchronized
    fun between(resources: Resources, coat: Int, source: CatDrawing, target: CatDrawing, right: Boolean): Correspondence {
        val mirror = right && (source == CatDrawing.PLAYING || target == CatDrawing.PLAYING)
        val key = Key(coat, source, target, mirror)
        cache.get(key)?.let { return it }
        val data = charts ?: resources.openRawResource(R.raw.cat_pose_mesh).use { stream ->
            val shorts = ByteBuffer.wrap(stream.readBytes()).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
            ShortArray(CatDrawing.entries.size * COATS * CELL_SIZE).also {
                require(shorts.remaining() == it.size)
                shorts.get(it)
                charts = it
            }
        }
        fun chart(drawing: CatDrawing) = Chart(data, (drawing.ordinal * COATS + coat) * CELL_SIZE)
        return Correspondence(chart(source), chart(target), mirror).also { cache.put(key, it) }
    }

    internal class Chart(private val data: ShortArray, private val start: Int) {
        fun x(row: Int, col: Int): Float = value(row * STRIDE + col * 2)
        fun y(row: Int): Float = value(row * STRIDE + 1)
        private fun value(index: Int) = (data[start + index].toInt() and 0xffff) / 65535f
    }

    /** Sample the other painted pose at the same point on the moving silhouette. */
    internal class Correspondence(from: Chart, to: Chart, mirrored: Boolean) {
        private val corners = IntArray(CELL_SIZE / 2)
        private val fractions = FloatArray(CELL_SIZE)

        init {
            for (row in 0..GRID) {
                val y = row.toFloat() / GRID
                val band = interval(y) { from.y(it) }
                val v = (y - from.y(band)) / (from.y(band + 1) - from.y(band))
                val destY = mix(to.y(band), to.y(band + 1), v) * GRID
                val destRow = destY.toInt().coerceIn(0, GRID - 1)
                for (col in 0..GRID) {
                    val x = col.toFloat() / GRID
                    fun sourceX(i: Int) = mix(from.x(band, i), from.x(band + 1, i), v)
                    val column = interval(x, ::sourceX)
                    val u = (x - sourceX(column)) / (sourceX(column + 1) - sourceX(column))
                    // UVs stay in the original (left-facing) bitmap; reversed columns
                    // are matched to the front view when one of the drawings is mirrored.
                    val first = if (mirrored) GRID - column else column
                    val next = if (mirrored) first - 1 else first + 1
                    fun targetX(i: Int) = mix(to.x(band, i), to.x(band + 1, i), v)
                    val destX = mix(targetX(first), targetX(next), u) * GRID
                    val destCol = destX.toInt().coerceIn(0, GRID - 1)
                    val vertex = row * (GRID + 1) + col
                    corners[vertex] = destRow * STRIDE + destCol * 2
                    fractions[vertex * 2] = destX - destCol
                    fractions[vertex * 2 + 1] = destY - destRow
                }
            }
        }

        fun move(vertices: FloatArray, target: FloatArray, amount: Float) {
            for (vertex in corners.indices) {
                val i = vertex * 2
                val corner = corners[vertex]
                val u = fractions[i]
                val v = fractions[i + 1]
                for (axis in 0..1) {
                    val a = corner + axis
                    val b = a + STRIDE
                    val atTarget = mix(mix(target[a], target[a + 2], u), mix(target[b], target[b + 2], u), v)
                    vertices[i + axis] = mix(vertices[i + axis], atTarget, amount)
                }
            }
        }
    }

    private inline fun interval(value: Float, at: (Int) -> Float): Int {
        var low = 0
        var high = GRID
        while (high - low > 1) {
            val mid = (low + high) / 2
            if (at(mid) <= value) low = mid else high = mid
        }
        return low
    }

    private fun mix(a: Float, b: Float, fraction: Float) = a + (b - a) * fraction
}
