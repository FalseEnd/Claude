package tw.xiaoliangkou.app.ui.components

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.graphics.RectF
import android.util.LruCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import tw.xiaoliangkou.app.R
import kotlin.math.abs
import kotlin.math.min

/** 各姿勢都以同一條腳掌基線對齊；臉的位置則依插畫構圖決定。 */
internal enum class CatDrawing(val resource: Int, val mouth: Offset) {
    SITTING(R.drawable.cat_coats, Offset(.453f, .461f)),
    PLAYING(R.drawable.cat_playing, Offset(.19f, .46f)),
    EATING(R.drawable.cat_eating, Offset(.312f, .865f)),
    GROOMING(R.drawable.cat_grooming, Offset(.453f, .526f)),
    SLEEPING(R.drawable.cat_sleeping, Offset(.29f, .775f)),
}

/** 快取最近使用的一張圖集及裁好的單格，每個單格約 400 KiB。 */
internal object CatBitmaps {
    private val cells = LruCache<Pair<CatDrawing, Int>, Bitmap>(18)

    private var atlasDrawing: CatDrawing? = null
    private var atlas: Bitmap? = null

    @Synchronized
    fun get(resources: Resources, drawing: CatDrawing, cell: Int): Bitmap {
        val key = drawing to cell
        cells.get(key)?.let { return it }
        val sheet = atlas?.takeIf { atlasDrawing == drawing } ?: BitmapFactory.decodeResource(resources, drawing.resource).also {
            atlas = it
            atlasDrawing = drawing
        }
        val w = sheet.width / 4
        val h = sheet.height / 4
        return Bitmap.createBitmap(sheet, cell % 4 * w, cell / 4 * h, w, h).also { cells.put(key, it) }
    }
}

internal class PaintedCat(val drawing: CatDrawing, private val resources: Resources, private val cell: Int) {
    private val bitmap = CatBitmaps.get(resources, drawing, cell)
    private val grid = PoseMorph.GRID
    private val vertices = FloatArray((grid + 1) * (grid + 1) * 2)
    private val destination = RectF()
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val face = drawing.mouth
    private val eyeY = if (cell == 12) .344f else .362f
    private val eyeCenter = if (cell == 14) .473f else .453f

    // The sprites contain different amounts of transparent margin. Measure the painted
    // extent on the deformed mesh so switching the texture keeps the same ground line,
    // centre and apparent size, even when a rear leg or a tail is extended.
    private val outline by lazy {
        val stride = grid + 1
        val solid = BooleanArray(stride * stride) { i ->
            val x = (i % stride * (bitmap.width - 1)) / grid
            val y = (i / stride * (bitmap.height - 1)) / grid
            bitmap.getPixel(x, y) ushr 24 >= 96
        }
        solid.indices.filter { i ->
            solid[i] && (i % stride == 0 || i % stride == grid || i < stride || i >= solid.size - stride ||
                !solid[i - 1] || !solid[i + 1] || !solid[i - stride] || !solid[i + stride])
        }.map { it * 2 }.toIntArray()
    }
    private val paintedBounds = RectF()

    private fun measureBounds() {
        val first = outline.first()
        paintedBounds.set(vertices[first], vertices[first + 1], vertices[first], vertices[first + 1])
        for (i in outline) paintedBounds.union(vertices[i], vertices[i + 1])
    }

    fun draw(
        scope: DrawScope, left: Float, top: Float, side: Float, pose: CatPose,
        towards: PaintedCat?, amount: Float,
    ) = with(scope) {
        if (amount == 0f && (drawing == CatDrawing.SLEEPING || pose == neutral)) {
            destination.set(left, top, left + side, top + side)
            drawIntoCanvas { it.nativeCanvas.drawBitmap(bitmap, null, destination, paint) }
            return@with
        }
        setVertices(left, top, side, pose)
        if (towards != null && amount > 0f) {
            towards.setVertices(left, top, side, pose)
            measureBounds()
            towards.measureBounds()
            val end = towards.paintedBounds
            val x = paintedBounds.left + amount * (end.left - paintedBounds.left)
            val floor = paintedBounds.bottom + amount * (end.bottom - paintedBounds.bottom)
            val width = paintedBounds.width() + amount * (end.width() - paintedBounds.width())
            val height = paintedBounds.height() + amount * (end.height() - paintedBounds.height())
            PoseMorph.between(resources, cell, drawing, towards.drawing, pose.faceRight)
                .move(vertices, towards.vertices, amount)
            measureBounds()
            val sx = width / paintedBounds.width()
            val sy = height / paintedBounds.height()
            for (i in vertices.indices step 2) {
                vertices[i] = x + (vertices[i] - paintedBounds.left) * sx
                vertices[i + 1] = floor + (vertices[i + 1] - paintedBounds.bottom) * sy
            }
        }
        drawIntoCanvas { it.nativeCanvas.drawBitmapMesh(bitmap, grid, grid, vertices, 0, null, 0, paint) }
        if (pose.lick > .04f && (drawing == CatDrawing.GROOMING || drawing == CatDrawing.SITTING)) {
            // 嘴也從該格變形後的位置取樣，舌頭會隨著轉頭與低頭移動。
            val u = face.x * grid
            val v = face.y * grid
            val col = u.toInt()
            val row = v.toInt()
            val vertex = (row * (grid + 1) + col) * 2
            val below = vertex + 2 * (grid + 1)
            fun at(axis: Int): Float {
                val topValue = vertices[vertex + axis] + (vertices[vertex + axis + 2] - vertices[vertex + axis]) * (u - col)
                val bottom = vertices[below + axis] + (vertices[below + axis + 2] - vertices[below + axis]) * (u - col)
                return topValue + (bottom - topValue) * (v - row)
            }
            val amount = pose.lick
            drawOval(Color(0xFFCC827C).copy(alpha = amount),
                Offset(at(0) - .012f * side, at(1) - .007f * side), Size(side * .024f, side * (.008f + .032f * amount)))
        }
    }

    private fun setVertices(left: Float, top: Float, side: Float, pose: CatPose) {
        if (drawing == CatDrawing.PLAYING) setPlayingVertices(left, top, side, pose)
        else setBodyVertices(left, top, side, pose)
    }

    private fun setBodyVertices(left: Float, top: Float, side: Float, pose: CatPose) {
        val sitting = drawing == CatDrawing.SITTING
        val grooming = drawing == CatDrawing.GROOMING
        val eating = drawing == CatDrawing.EATING
        // 抬掌、埋頭的插畫已經有完整輪廓，只需要在頸部、下顎接續小動作。
        val headX = if (sitting) pose.headX else 0f
        val headY = when (drawing) {
            CatDrawing.SITTING -> pose.headY
            CatDrawing.GROOMING -> .019f * pose.lick
            CatDrawing.EATING -> .023f * pose.jaw - .012f
            CatDrawing.SLEEPING, CatDrawing.PLAYING -> 0f
        }
        val roll = if (sitting) pose.headRoll else if (grooming) -.025f * pose.lick else 0f
        var i = 0
        for (row in 0..grid) for (column in 0..grid) {
            val x = column.toFloat() / grid
            val y = row.toFloat() / grid
            val head = if (eating) (1f - abs(x - face.x) / .32f).coerceIn(0f, 1f) * ((y - .45f) / .3f).coerceIn(0f, 1f)
                else ((.77f - y) / .29f).coerceIn(0f, 1f)
            val tail = ((x - .66f) / .12f).coerceIn(0f, 1f) * ((y - .43f) / .15f).coerceIn(0f, 1f)
            val paw = if (sitting) (1f - abs(x - .39f) / .16f).coerceAtLeast(0f) * ((y - .58f) / .29f).coerceIn(0f, 1f) else 0f
            val ear = if (sitting) ((.29f - y) / .18f).coerceIn(0f, 1f) else 0f
            val eye = min(abs(x - (eyeCenter - .075f)), abs(x - (eyeCenter + .075f)))
            val lid = if (sitting) min(((.07f - eye) / .035f).coerceIn(0f, 1f),
                ((.082f - abs(y - eyeY)) / .045f).coerceIn(0f, 1f)) * pose.eyesClosed else 0f
            val dx = head * (headX - (y - face.y - .08f) * roll) + paw * pose.pawX +
                tail * pose.tail - ear * (x - face.x) * pose.ears * .18f
            val dy = head * (headY + (x - face.x) * roll) - paw * pose.paw +
                tail * pose.tailY - ear * pose.ears * .035f + lid * (eyeY + .009f - y) * .94f
            vertices[i++] = left + (x + dx) * side
            vertices[i++] = top + (y + dy) * side
        }
    }

    // The outstretched and tucked paws have distinct silhouettes in the side-view painting.
    // Influence grows away from each shoulder or hip so toes travel farther than joints.
    private fun setPlayingVertices(left: Float, top: Float, side: Float, pose: CatPose) {
        var i = 0
        for (row in 0..grid) for (column in 0..grid) {
            val x = column.toFloat() / grid
            val y = row.toFloat() / grid
            val front = ((.38f - x) / .29f).coerceIn(0f, 1f) * band(y, .59f, .105f)
            val otherFront = band(x, .325f, .14f) * ((y - .57f) / .12f).coerceIn(0f, 1f)
            val rear = ((x - .68f) / .22f).coerceIn(0f, 1f) * ((y - .56f) / .28f).coerceIn(0f, 1f)
            val otherRear = band(x, .635f, .125f) * ((y - .63f) / .12f).coerceIn(0f, 1f)
            val dx = (.083f * front - .085f * otherFront) * pose.stride +
                (.075f * rear - .065f * otherRear) * pose.kick
            val dy = (.084f * front - .070f * otherFront) * pose.stride +
                (.097f * rear - .060f * otherRear) * pose.kick + front * .22f * pose.tap
            val localX = if (pose.faceRight) 1f - x - dx else x + dx
            vertices[i++] = left + localX * side
            vertices[i++] = top + (y + dy) * side
        }
    }

    private fun band(value: Float, center: Float, radius: Float) =
        (1f - abs(value - center) / radius).coerceIn(0f, 1f)

}

private val neutral = CatPose()
