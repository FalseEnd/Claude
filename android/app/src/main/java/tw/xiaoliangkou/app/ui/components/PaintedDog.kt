package tw.xiaoliangkou.app.ui.components

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.LightingColorFilter
import android.graphics.Paint
import android.util.LruCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import tw.xiaoliangkou.app.R
import tw.xiaoliangkou.app.core.Pet
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

internal enum class DogPainting(val sprites: Int) {
    STAND(R.array.dog_stand), MEAL(R.array.dog_meal), SLEEP(R.array.dog_sleep)
}

// The atlas order follows Pet.dogBreeds, followed by the golden retriever × poodle painting.
private val eyes = arrayOf(
    Offset(.82f,.22f), Offset(.83f,.22f), Offset(.77f,.29f), Offset(.81f,.17f),
    Offset(.83f,.16f), Offset(.71f,.27f), Offset(.80f,.20f), Offset(.76f,.29f),
    Offset(.79f,.24f), Offset(.80f,.24f), Offset(.75f,.30f), Offset(.80f,.22f),
    Offset(.75f,.24f), Offset(.77f,.26f), Offset(.79f,.20f), Offset(.77f,.23f)
)
private val dogImages = LruCache<Int, Bitmap>(20)
private const val GRID = 24

internal class PaintedDog(resources: Resources, coat: String, coat2: String?, look: DogLook, private val pose: DogPainting) {
    private val breed = Pet.breed(coat).key
    private val pure = dogLook(breed, null)
    private val doodle = (breed == "golden" && coat2 == "poodle") || (breed == "poodle" && coat2 == "golden")
    private val index = if (doodle) eyes.lastIndex else Pet.dogBreeds.indexOfFirst { it.key == breed }
    private val bitmap: Bitmap
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val verts = FloatArray((GRID + 1) * (GRID + 1) * 2)
    private val eye = eyes[index]
    private val headAt = when (pose) {
        DogPainting.STAND -> eye
        DogPainting.MEAL -> Offset(.82f,.74f)
        DogPainting.SLEEP -> Offset(.76f,.57f)
    }
    private val neckAt = Offset(headAt.x - .055f, headAt.y + .18f)
    private val noseAt = Offset(.89f,.88f)
    private val widthFactor = (look.body / pure.body).coerceIn(.78f, 1.22f)
    private val legFactor = (look.legs / pure.legs).coerceIn(.67f, 1.45f)
    private val earChange = if (look.ear == pure.ear) 0f else .05f
    private val muzzleChange = (look.muzzle - pure.muzzle) * .055f
    private val shapeRatio: Float

    init {
        val ids = resources.obtainTypedArray(pose.sprites)
        val id = try { ids.getResourceId(index, 0) } finally { ids.recycle() }
        bitmap = dogImages.get(id) ?: BitmapFactory.decodeResource(resources, id).also { dogImages.put(id, it) }
        shapeRatio = bitmap.width.toFloat() / bitmap.height * widthFactor /
            (if (pose == DogPainting.STAND) .68f + .32f * legFactor else 1f)
        if (coat2 != null && coat2 != breed && Pet.isBreed(coat2) && !doodle) {
            // Retain highlights and dark markings while shifting the primary coat towards the other parent.
            fun tint(delta: Float) = ((1f + delta.coerceAtMost(0f) * .7f) * 255).toInt()
            fun light(delta: Float) = (delta.coerceAtLeast(0f) * 94).toInt()
            val r = look.base.red - pure.base.red
            val g = look.base.green - pure.base.green
            val b = look.base.blue - pure.base.blue
            paint.colorFilter = LightingColorFilter(android.graphics.Color.rgb(tint(r),tint(g),tint(b)),
                android.graphics.Color.rgb(light(r),light(g),light(b)))
        }
    }

    fun displayWidth(unit: Float) = minOf(.90f, .83f * shapeRatio) * unit
    fun displayHeight(unit: Float) = displayWidth(unit) / shapeRatio
    fun head() = point(headAt)
    fun neck() = point(neckAt)
    fun nose() = point(noseAt)

    private fun point(uv: Offset): Offset {
        val x = uv.x * GRID
        val y = uv.y * GRID
        val i = ((GRID + 1) * y.toInt() + x.toInt()) * 2
        val j = i + (GRID + 1) * 2
        val fx = x - x.toInt()
        val fy = y - y.toInt()
        fun at(axis: Int): Float {
            val a = verts[i+axis] * (1-fx) + verts[i+axis+2] * fx
            val b = verts[j+axis] * (1-fx) + verts[j+axis+2] * fx
            return a * (1-fy) + b * fy
        }
        return Offset(at(0),at(1))
    }

    fun draw(scope: DrawScope, left: Float, top: Float, w: Float, h: Float, face: CatFace,
             prop: String?, t: Float, breath: Float, wag: Float, blink: Float) {
        val angle = when (prop) {
            "pet", "tilt" -> .10f * sin(t * PI).toFloat()
            "bath" -> .095f * sin(t * 16 * PI).toFloat() * sin(t * PI).toFloat()
            "brush" -> -.055f * sin(t * 2 * PI).toFloat()
            else -> 0f
        }
        val stride = if (prop == "walk" || prop == "ball") sin(t * 6 * PI).toFloat() else 0f
        val dip = if (pose == DogPainting.MEAL) .023f * sin(t * 8 * PI).toFloat() else 0f
        val blinkAmount = (1f - abs(blink - .72f) / .023f).coerceAtLeast(0f)
        var i = 0
        for (row in 0..GRID) for (col in 0..GRID) {
            val x = col.toFloat()/GRID
            val y = row.toFloat()/GRID
            val head = ((x - .48f)/.23f).coerceIn(0f,1f)
            val limb = if (pose == DogPainting.STAND) ((y-.57f)/.4f).coerceIn(0f,1f) else 0f
            val tail = if (pose == DogPainting.SLEEP) 0f else ((.34f-x)/.28f).coerceIn(0f,1f)
            val eyeRegion = if (pose == DogPainting.STAND) (1f - abs(x-eye.x)/.13f).coerceAtLeast(0f) *
                (1f - abs(y-eye.y)/.055f).coerceAtLeast(0f) else 0f
            val ears = head * ((.27f-y)/.24f).coerceIn(0f,1f)
            val paw = stride * limb * cos((x-.12f)*5.4f*PI).toFloat()
            val dx = head * (-(y-neckAt.y)*angle + muzzleChange) + tail*.015f*wag + .053f*paw
            val dy = head*((x-neckAt.x)*angle + dip) + ears*earChange + .032f*wag*tail -
                .025f*abs(paw) - .010f*breath*(1-y) + eyeRegion*blinkAmount*(eye.y-y)*.9f +
                (if (face == CatFace.SAD) .016f*head else 0f)
            verts[i++] = left + (x+dx)*w
            verts[i++] = top + (y+dy)*h
        }
        scope.drawIntoCanvas { it.nativeCanvas.drawBitmapMesh(bitmap, GRID, GRID, verts, 0, null, 0, paint) }
    }
}
