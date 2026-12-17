package tw.xiaoliangkou.app.ui.components

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.util.LruCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import tw.xiaoliangkou.app.R
import tw.xiaoliangkou.app.core.Pet

internal enum class DogPainting(val sprites: Int) {
    STAND(R.array.dog_stand), MEAL(R.array.dog_meal), SLEEP(R.array.dog_sleep),
    BOW(R.array.dog_bow), BOUND(R.array.dog_bound), LEAP(R.array.dog_leap),
    EXTEND(R.array.dog_extend);

    val pitch get() = when (this) {
        EXTEND -> .18f
        MEAL -> .76f
        else -> 0f
    }
}

// Normalized anchors measured on each illustration, in dogBreeds order plus goldendoodle.
// The attachment point is inside the jaw, not the tip of the nose.
private val mouths = arrayOf(
    Offset(.90f,.354f), Offset(.90f,.32f), Offset(.88f,.46f), Offset(.88f,.27f),
    Offset(.89f,.27f), Offset(.78f,.365f), Offset(.83f,.28f), Offset(.84f,.40f),
    Offset(.89f,.325f), Offset(.935f,.34f), Offset(.85f,.365f), Offset(.87f,.30f),
    Offset(.83f,.365f), Offset(.87f,.384f), Offset(.88f,.298f), Offset(.85f,.346f),
)
private val boundMouths = arrayOf(
    Offset(.815f,.218f), Offset(.88f,.184f), Offset(.84f,.30f), Offset(.85f,.19f),
    Offset(.86f,.212f), Offset(.79f,.24f), Offset(.87f,.245f), Offset(.88f,.307f),
    Offset(.86f,.21f), Offset(.86f,.223f), Offset(.82f,.25f), Offset(.91f,.208f),
    Offset(.83f,.297f), Offset(.875f,.249f), Offset(.87f,.207f), Offset(.862f,.24f),
)
private val leapMouths = arrayOf(
    Offset(.895f,.164f), Offset(.835f,.14f), Offset(.887f,.207f), Offset(.862f,.13f),
    Offset(.88f,.152f), Offset(.816f,.195f), Offset(.855f,.215f), Offset(.863f,.23f),
    Offset(.886f,.192f), Offset(.885f,.20f), Offset(.875f,.18f), Offset(.903f,.149f),
    Offset(.844f,.225f), Offset(.869f,.212f), Offset(.862f,.172f), Offset(.866f,.198f),
)
private val mealMouths = arrayOf(
    Offset(.856f, .877f), Offset(.946f, .907f), Offset(.912f, .86f), Offset(.913f, .883f),
    Offset(.926f, .868f), Offset(.851f, .876f), Offset(.899f, .86f), Offset(.818f, .863f),
    Offset(.915f, .863f), Offset(.92f, .903f), Offset(.88f, .861f), Offset(.897f, .892f),
    Offset(.903f, .873f), Offset(.914f, .894f), Offset(.938f, .862f), Offset(.919f, .878f),
)
// Contact points for the two hind and two front feet in the standing drawing.
private val paws = arrayOf(
    floatArrayOf(.06f,.265f,.68f,.825f), floatArrayOf(.14f,.246f,.67f,.774f),
    floatArrayOf(.115f,.254f,.649f,.763f), floatArrayOf(.135f,.278f,.68f,.82f),
    floatArrayOf(.137f,.307f,.696f,.845f), floatArrayOf(.226f,.367f,.687f,.79f),
    floatArrayOf(.119f,.252f,.64f,.767f), floatArrayOf(.09f,.281f,.587f,.756f),
    floatArrayOf(.17f,.29f,.646f,.785f), floatArrayOf(.067f,.244f,.672f,.827f),
    floatArrayOf(.083f,.236f,.698f,.829f), floatArrayOf(.15f,.299f,.669f,.811f),
    floatArrayOf(.127f,.326f,.65f,.812f), floatArrayOf(.113f,.285f,.652f,.814f),
    floatArrayOf(.078f,.265f,.623f,.748f), floatArrayOf(.118f,.294f,.642f,.797f),
)

// The atlas order follows Pet.dogBreeds, followed by the golden retriever × poodle painting.
private val eyes = arrayOf(
    Offset(.82f,.22f), Offset(.83f,.22f), Offset(.77f,.29f), Offset(.81f,.17f),
    Offset(.83f,.16f), Offset(.71f,.27f), Offset(.80f,.20f), Offset(.76f,.29f),
    Offset(.79f,.24f), Offset(.80f,.24f), Offset(.75f,.30f), Offset(.80f,.22f),
    Offset(.75f,.24f), Offset(.77f,.26f), Offset(.79f,.20f), Offset(.77f,.23f)
)
private val dogImages = LruCache<Int, Bitmap>(20)
internal fun trimPetImages() {
    // A composable may still be drawing when this is called. Release cache references only.
    dogImages.evictAll()
    CatBitmaps.clear()
}

private const val GRID = 32
private val footPhase = floatArrayOf(0f, .5f, .75f, .25f)

internal class PaintedDog(resources: Resources, coat: String, coat2: String?, look: DogLook, val pose: DogPainting) {
    private val breed = Pet.breed(coat).key
    private val pure = dogLook(breed, null)
    private val doodle = (breed == "golden" && coat2 == "poodle") || (breed == "poodle" && coat2 == "golden")
    private val index = if (doodle) eyes.lastIndex else Pet.dogBreeds.indexOfFirst { it.key == breed }
    private val bitmap = image(resources, pose)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val shading = coatShading(pose, breed, look, pure, !doodle && coat2 != null && coat2 != breed && Pet.isBreed(coat2))
    private val verts = FloatArray((GRID + 1) * (GRID + 1) * 2)
    private val mouthAt = when (pose) {
        DogPainting.STAND -> mouths[index]
        DogPainting.EXTEND -> Offset(.946f, .343f)
        DogPainting.MEAL -> mealMouths[index]
        DogPainting.BOUND -> boundMouths[index]
        DogPainting.LEAP -> leapMouths[index]
        DogPainting.BOW -> Offset(.905f,.45f)
        DogPainting.SLEEP -> Offset(.86f,.84f)
    }
    private val headAt = when (pose) {
        DogPainting.STAND -> eyes[index]
        DogPainting.EXTEND -> Offset(.86f, .232f)
        DogPainting.MEAL -> mouthAt - Offset(.041f, .162f)
        DogPainting.SLEEP -> Offset(.76f,.57f)
        DogPainting.BOW -> Offset(.805f,.324f)
        DogPainting.LEAP -> mouthAt - Offset(.115f,.059f)
        DogPainting.BOUND -> mouthAt - Offset(.107f,.085f)
    }
    private val neckAt = when (pose) {
        DogPainting.STAND -> headAt + Offset(-.055f, .18f)
        DogPainting.EXTEND -> headAt + Offset(-.147f, .146f)
        DogPainting.MEAL -> headAt - Offset(.117f,.20f)
        DogPainting.BOW -> headAt + Offset(-.11f,.175f)
        DogPainting.BOUND, DogPainting.LEAP -> headAt + Offset(-.104f,.156f)
        DogPainting.SLEEP -> Offset(.68f,.52f)
    }
    private val wrist = when (pose) {
        DogPainting.STAND -> Offset((paws[index][2]+paws[index][3]) * .5f, .956f)
        DogPainting.MEAL -> Offset(.61f, .953f)
        DogPainting.EXTEND -> Offset(.628f, .953f)
        DogPainting.BOW -> Offset(.834f,.932f)
        DogPainting.BOUND -> Offset(.862f,.637f)
        DogPainting.LEAP -> Offset(.904f,.45f)
        DogPainting.SLEEP -> Offset(.67f,.88f)
    }
    private val hip = when (pose) {
        DogPainting.STAND -> Offset(.27f,.50f)
        DogPainting.EXTEND -> Offset(.216f, .49f)
        DogPainting.MEAL -> Offset(.224f, .35f)
        DogPainting.BOW -> Offset(.236f,.419f)
        DogPainting.BOUND -> Offset(.257f,.519f)
        DogPainting.LEAP -> Offset(.307f,.63f)
        DogPainting.SLEEP -> Offset(.256f,.615f)
    }
    private val widthFactor = (look.body / pure.body).coerceIn(.78f, 1.22f)
    private val legFactor = (look.legs / pure.legs).coerceIn(.67f, 1.45f)
    private val earChange = if (look.ear == pure.ear) 0f else .05f
    private val muzzleChange = (look.muzzle - pure.muzzle) * .055f
    private val shapeRatio: Float

    private fun image(resources: Resources, drawing: DogPainting): Bitmap {
        val ids = resources.obtainTypedArray(drawing.sprites)
        val id = try { ids.getResourceId(index, 0) } finally { ids.recycle() }
        return dogImages.get(id) ?: BitmapFactory.decodeResource(resources, id).also { dogImages.put(id, it) }
    }

    suspend fun warm(resources: Resources) = withContext(Dispatchers.Default) {
        for (drawing in DogPainting.entries) {
            ensureActive()
            image(resources, drawing).prepareToDraw()
        }
    }

    init {
        shapeRatio = bitmap.width.toFloat() / bitmap.height * widthFactor /
            (if (pose == DogPainting.STAND) .68f + .32f * legFactor else 1f)
    }

    fun displayWidth(unit: Float) = minOf(if (pose == DogPainting.STAND) .94f else 1.012f, .84f * shapeRatio) * unit
    fun displayHeight(unit: Float) = displayWidth(unit) / shapeRatio
    fun head() = point(headAt)
    fun neck() = point(neckAt)
    fun mouth() = point(mouthAt)
    fun dishX(unit: Float) = displayWidth(unit) * (mouthAt.x - .5f)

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

    /**
     * Render just one painted exposure. Head, shoulders, haunches and wrists follow
     * the same world-space joint tracks on either side of a change of drawing.
     */
    fun draw(
        scope: DrawScope, center: Float, floor: Float, unit: Float, other: PaintedDog?, toward: Float,
        frame: DogPose, breath: Float, wag: Float, blink: Float, sad: Boolean,
    ) {
        val w = displayWidth(unit)
        val h = displayHeight(unit)
        val left = center - w * .5f
        val top = floor - h
        val ow = other?.displayWidth(unit) ?: w
        val oh = other?.displayHeight(unit) ?: h
        fun shift(anchor: Offset, target: Offset?): Offset {
            if (target == null || toward == 0f) return Offset.Zero
            return Offset((target.x - .5f) * ow - (anchor.x - .5f) * w,
                (target.y - 1f) * oh - (anchor.y - 1f) * h) * toward
        }
        val skull = shift(headAt, other?.headAt)
        val collar = shift(neckAt, other?.neckAt)
        val foreleg = shift(wrist, other?.wrist)
        val rump = shift(hip, other?.hip)
        val standing = pose == DogPainting.STAND
        val asleep = pose == DogPainting.SLEEP
        val lowered = pose == DogPainting.MEAL
        val bending = ((other?.pose?.pitch ?: pose.pitch) - pose.pitch) * toward
        val angle = frame.headAngle + bending
        val c = cos(angle) - 1f
        val s = sin(angle)
        val close = maxOf(blink, frame.squint)
        val shake = frame.shake * unit
        val squat = frame.crouch * unit
        val dip = (frame.headDip + if (sad) .025f else 0f) * unit
        val leg = paws[index]
        if (standing && frame.stride > 0f) {
            // Four-beat walk. A foot only lifts during the forward half of its stride.
            for (foot in 0..3) {
                val phase = (frame.gait + footPhase[foot]) * (2 * PI).toFloat()
                strideX[foot] = -.037f * cos(phase) * frame.stride * unit
                strideY[foot] = -.046f * sin(phase).coerceAtLeast(0f) * frame.stride * unit
            }
        }
        var i = 0
        for (row in 0..GRID) for (col in 0..GRID) {
            val x = col.toFloat() / GRID
            val y = row.toFloat() / GRID
            // During a sniff the muzzle passes in front of the far wrist. Keep the
            // bottom of the leg out of the neck rotation, even on short-legged dogs.
            val muzzle = if (lowered) smooth((x - .706f) / .135f) else 1f
            val head = smooth((x - headAt.x + .30f) / .195f) *
                smooth((.31f - abs(y - headAt.y)) / .169f) * muzzle
            val shoulder = smooth((x - .29f) / .31f)
            val fore = if (pose == DogPainting.LEAP || pose == DogPainting.BOUND)
                smooth((x - .61f) / .235f) * smooth((y - headAt.y - .10f) / .175f)
            else smooth((y - .60f) / .31f) * shoulder * (1f - head)
            val hipWeight = (1f - shoulder) * smooth((1f - y) / .39f)
            val torso = (1f - head) * (1f - fore) * shoulder
            val tail = if (asleep) 0f else smooth((.32f - x) / .23f) * smooth((hip.y + .14f - y) / .27f)
            val ear = head * smooth((headAt.y - y) / .16f)
            val jaw = if (frame.jaw > 0f) head * smooth((y - mouthAt.y + .018f) / .084f) else 0f
            val eye = if (standing && close > 0f)
                smooth(1f - abs(x - headAt.x) / .145f) * smooth(1f - abs(y - headAt.y) / .073f) else 0f
            val rx = (x - headAt.x) * w
            val ry = (y - headAt.y) * h
            var dx = head * (skull.x + rx*c - ry*s + muzzleChange*w) +
                collar.x*torso + foreleg.x*fore + rump.x*hipWeight +
                (.062f*head - .021f*hipWeight)*shake + tail*wag*.046f*w
            var dy = head * (skull.y + rx*s + ry*c + dip) +
                collar.y*torso + foreleg.y*fore + rump.y*hipWeight +
                ear*(earChange + frame.ears)*h + jaw*.018f*h + .062f*wag*tail*h -
                .012f*breath*(1f - y)*h + eye*close*(headAt.y - y)*h*.89f +
                squat*smooth((1f-y)/.39f)*(.57f+.43f*shoulder)
            if (standing && y > .55f && frame.stride > 0f) {
                // Blend across the gap between the two paws. Switching to a different
                // phase at a single column can fold the mesh as the legs pass each other.
                val pair = if (x < .46f) 0 else 2
                val near = leg[pair]
                val far = leg[pair + 1]
                val t = smooth((x - near) / (far - near))
                val gap = maxOf(near - x, x - far, 0f)
                val weight = smooth((y - .55f) / .39f) * smooth((.15f - gap) / .10f)
                dx += weight * (strideX[pair] * (1f - t) + strideX[pair + 1] * t)
                dy += weight * (strideY[pair] * (1f - t) + strideY[pair + 1] * t)
            }
            verts[i++] = left + x*w + dx
            verts[i++] = top + y*h + dy
        }
        scope.drawIntoCanvas { it.nativeCanvas.drawBitmapMesh(bitmap, GRID, GRID, verts, 0, shading, 0, paint) }
    }

    private val strideX = FloatArray(4)
    private val strideY = FloatArray(4)
    private fun smooth(t: Float): Float {
        val f = t.coerceIn(0f, 1f)
        return f * f * (3f - 2f * f)
    }
}

/**
 * Apply pigment to the same vertices as the fur. The Shiba's saddle bends
 * with the spine. Opaque vertex colors keep the bitmap's own alpha even on
 * devices where a separate mesh color filter can hide the entire animal.
 */
private fun coatShading(pose: DogPainting, breed: String, look: DogLook, pure: DogLook, mixed: Boolean): IntArray? {
    val bow = pose == DogPainting.BOW
    val saddle = breed == "shiba" && (bow || pose == DogPainting.BOUND)
    if (!mixed && !bow && !saddle) return null
    val red = if (mixed) look.base.red - pure.base.red else 0f
    val green = if (mixed) look.base.green - pure.base.green else 0f
    val blue = if (mixed) look.base.blue - pure.base.blue else 0f
    // Preserve highlights, darken complementary channels for a lighter parent.
    val peak = maxOf(0f, red, green, blue) * .5f
    fun tint(delta: Float) = (255 * (1f + minOf(0f, delta - peak) * .65f)).toInt()
    val r = tint(red) - if (bow) 17 else 0
    val g = tint(green)
    val b = tint(blue)
    val count = (GRID + 1) * (GRID + 1)
    if (!saddle) {
        val color = android.graphics.Color.rgb(r, g, b)
        return IntArray(count) { color }
    }
    return IntArray(count) { vertex ->
        val x = (vertex % (GRID + 1)).toFloat() / GRID
        val y = (vertex / (GRID + 1)).toFloat() / GRID
        val spine = if (bow) .386f + (x - .4f) * .74f else .398f - (x - .4f) * .50f
        val u = (x - .409f) / .287f
        val v = (y - spine) / .213f
        val t = (1f - u * u - v * v).coerceAtLeast(0f)
        val shade = t * t * (3f - 2f * t)
        android.graphics.Color.rgb(r - (81 * shade).toInt(), g - (66 * shade).toInt(), b - (33 * shade).toInt())
    }
}
