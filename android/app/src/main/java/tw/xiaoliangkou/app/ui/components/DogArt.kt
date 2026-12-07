package tw.xiaoliangkou.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.delay
import tw.xiaoliangkou.app.R
import tw.xiaoliangkou.app.core.Pet
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** 耳朵：立耳（柴犬）、垂耳（黃金）、半立摺耳（邊牧、雪納瑞）、蝙蝠耳（法鬥） */
internal enum class DogEar { PRICK, FLOP, FOLD, BAT }

/** 尾巴：捲尾（柴犬）、羽毛尾（黃金）、水獺尾（拉不拉多）、短尾（柯基）、細尾（臘腸）、鐮刀尾（哈士奇） */
internal enum class DogTail { CURL, PLUME, OTTER, STUB, THIN, SICKLE }

/** 臉上的花紋 */
internal enum class DogMask { NONE, URAJIRO, CORGI, HUSKY, BLAZE, BEAGLE, BEARD, DARK_MUZZLE }

/**
 * 一種狗的樣子：顏色、耳朵、尾巴，和身形（[legs] 腿長、[body] 身長、[muzzle] 嘴長、[fluff] 蓬鬆、[head] 頭大小，1 是一般）。
 * 混種時數字取兩種的平均，顏色和花紋以主要的品種為主，耳朵不一樣就變成半立的摺耳。
 */
internal data class DogLook(
    val base: Color,
    val light: Color?,
    val dark: Color? = null,
    val ear: DogEar,
    val earSize: Float = 1f,
    val earColor: Color? = null,
    val tail: DogTail,
    val legs: Float = 1f,
    val body: Float = 1f,
    val muzzle: Float = 1f,
    val fluff: Float = 0f,
    val curly: Boolean = false,
    val mask: DogMask = DogMask.NONE,
    val head: Float = 1f,
    val blueEyes: Boolean = false,
    val nose: Color = Color(0xFF3B2A2A),
)

internal val dogLooks: Map<String, DogLook> = mapOf(
    "shiba" to DogLook(Color(0xFFD98A4B), Color(0xFFFFF0DA), ear = DogEar.PRICK, earSize = .9f, tail = DogTail.CURL, legs = .9f,
        muzzle = .95f, fluff = .2f, mask = DogMask.URAJIRO),
    "dachshund" to DogLook(Color(0xFFA0603A), Color(0xFFC88A5E), ear = DogEar.FLOP, earSize = 1.3f, earColor = Color(0xFF8A4E2E),
        tail = DogTail.THIN, legs = .42f, body = 1.45f, muzzle = 1.25f),
    "corgi" to DogLook(Color(0xFFE39A4E), Color(0xFFFFF7EC), ear = DogEar.PRICK, earSize = 1.35f, tail = DogTail.STUB, legs = .45f,
        body = 1.25f, mask = DogMask.CORGI),
    "golden" to DogLook(Color(0xFFE6AE62), Color(0xFFF5D39A), ear = DogEar.FLOP, tail = DogTail.PLUME, body = 1.08f, muzzle = 1.1f,
        fluff = .2f),
    "labrador" to DogLook(Color(0xFFEDCB8C), Color(0xFFF7E2B8), ear = DogEar.FLOP, earSize = .85f, tail = DogTail.OTTER, body = 1.08f,
        muzzle = 1.1f),
    "pomeranian" to DogLook(Color(0xFFF0A257), Color(0xFFFFD8A6), ear = DogEar.PRICK, earSize = .6f, tail = DogTail.CURL, legs = .45f,
        body = .85f, muzzle = .55f, fluff = 1f, head = 1.05f),
    "poodle" to DogLook(Color(0xFFC4814F), Color(0xFFD9A273), ear = DogEar.FLOP, earSize = 1.05f, tail = DogTail.CURL, legs = .8f,
        body = .9f, muzzle = .85f, fluff = .9f, curly = true),
    "frenchie" to DogLook(Color(0xFFDDBE97), Color(0xFFF3E4CC), ear = DogEar.BAT, earSize = 1.25f, tail = DogTail.STUB, legs = .6f,
        muzzle = .45f, mask = DogMask.DARK_MUZZLE, head = 1.08f),
    "husky" to DogLook(Color(0xFF7F8592), Color(0xFFFFFFFF), ear = DogEar.PRICK, tail = DogTail.SICKLE, body = 1.08f, muzzle = 1.05f,
        fluff = .4f, mask = DogMask.HUSKY, blueEyes = true),
    "formosan" to DogLook(Color(0xFF2F2A2C), null, ear = DogEar.PRICK, earSize = 1.1f, tail = DogTail.SICKLE, legs = 1.05f,
        muzzle = 1.12f, nose = Color(0xFF151213)),
    "chihuahua" to DogLook(Color(0xFFE2B07A), Color(0xFFFAE8CF), ear = DogEar.PRICK, earSize = 1.6f, tail = DogTail.THIN, legs = .7f,
        body = .75f, muzzle = .55f, head = 1.12f, mask = DogMask.URAJIRO),
    "border" to DogLook(Color(0xFF2E2A2D), Color(0xFFFFFFFF), ear = DogEar.FOLD, tail = DogTail.PLUME, body = 1.05f, muzzle = 1.05f,
        fluff = .2f, mask = DogMask.BLAZE),
    "maltese" to DogLook(Color(0xFFFFFBF4), Color(0xFFFFFFFF), ear = DogEar.FLOP, earSize = 1.1f, earColor = Color(0xFFF6EBDD),
        tail = DogTail.PLUME, legs = .5f, body = .88f, muzzle = .6f, fluff = .85f),
    "schnauzer" to DogLook(Color(0xFF8B8C94), Color(0xFFE9E9EC), ear = DogEar.FOLD, earSize = .95f, tail = DogTail.STUB, legs = .85f,
        muzzle = 1.05f, fluff = .15f, mask = DogMask.BEARD),
    "beagle" to DogLook(Color(0xFFCB8A4F), Color(0xFFFFFFFF), dark = Color(0xFF3B302E), ear = DogEar.FLOP, earSize = 1.2f,
        earColor = Color(0xFF9A5E33), tail = DogTail.THIN, legs = .8f, body = 1.12f, muzzle = 1.05f, mask = DogMask.BEAGLE),
)

/** [coat] 的樣子；混種（[coat2]）時身形取平均、顏色以 [coat] 為主 */
internal fun dogLook(coat: String?, coat2: String?): DogLook {
    val a = dogLooks[coat] ?: dogLooks.getValue("shiba")
    val b = coat2?.takeIf { it != coat }?.let { dogLooks[it] } ?: return a
    fun avg(x: Float, y: Float) = (x + y) / 2
    return a.copy(
        base = lerp(a.base, b.base, .3f),
        light = a.light ?: b.light,
        dark = a.dark ?: b.dark?.let { lerp(it, a.base, .35f) },
        ear = if (a.ear == b.ear) a.ear else DogEar.FOLD,
        earSize = avg(a.earSize, b.earSize),
        earColor = a.earColor?.let { lerp(it, b.earColor ?: b.base, .3f) },
        legs = avg(a.legs, b.legs),
        body = avg(a.body, b.body),
        muzzle = avg(a.muzzle, b.muzzle),
        fluff = avg(a.fluff, b.fluff),
        curly = a.curly && b.curly,
        mask = if (a.mask == DogMask.NONE) b.mask else a.mask,
        head = avg(a.head, b.head),
    )
}

private val PROP_FOODS = setOf("kibble", "can", "jerky")

/**
 * 狗狗：側面站著、臉朝著你，會搖尾巴。[coat2] 是混到的另一種（純種是 null）。
 * 用法和 [PetCat] 一樣：[prop] 是照顧時拿出來的東西（碗、球、飛盤、牽繩、手、泡泡、梳子），[bounce] 每變一次就再做一次動作；
 * [autonomous] 時閒著會歪頭；[animated] 是 false 時完全靜止（品種清單用）
 */
@Composable
fun PetDog(
    coat: String, coat2: String?, stage: Int, face: CatFace, modifier: Modifier = Modifier, prop: String? = null, bounce: Int = 0,
    animated: Boolean = true, autonomous: Boolean = false,
) {
    val look = remember(coat, coat2) { dogLook(coat, coat2) }
    val label = Pet.breedLabel(coat, coat2)
    val resources = androidx.compose.ui.platform.LocalContext.current.resources
    val painting = when {
        face == CatFace.SLEEPING && prop == null -> DogPainting.SLEEP
        animated && prop in PROP_FOODS -> DogPainting.MEAL
        else -> DogPainting.STAND
    }
    val portrait = remember(resources, coat, coat2, painting) {
        PaintedDog(resources, coat, coat2, look, painting)
    }
    val hand = if (prop == "pet") ImageBitmap.imageResource(R.drawable.petting_hand) else null
    if (!animated) {
        Canvas(modifier.semantics { contentDescription = "$label，${face.dogText()}" }) {
            drawDog(portrait, stage, face, null, 0f, .25f, .25f, 0f, null)
        }
        return
    }
    var idle by remember(coat, coat2, prop, bounce, face, autonomous) { mutableStateOf(false) }
    LaunchedEffect(coat, coat2, prop, bounce, face, autonomous) {
        if (autonomous && prop == null && face != CatFace.SLEEPING) {
            while (true) {
                delay(Random.nextLong(4500, 8500))
                idle = true
                delay(MOTION_MS.toLong())
                idle = false
            }
        }
    }
    val action = prop ?: if (idle) "tilt" else null
    val progress = remember(action, bounce) { Animatable(0f) }
    LaunchedEffect(progress) {
        if (action != null) progress.animateTo(1f, tween(MOTION_MS, easing = LinearEasing))
    }
    val excited = face == CatFace.HAPPY || face == CatFace.PURRING || face == CatFace.PLAYING || prop != null
    val transition = rememberInfiniteTransition(label = "dog")
    val breathe by transition.animateFloat(
        0f, 1f, infiniteRepeatable(tween(if (face == CatFace.SLEEPING) 3400 else 2400, easing = LinearEasing)), label = "breathe",
    )
    val wag by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(if (excited) 380 else 1300, easing = LinearEasing)), label = "wag")
    val blink by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(5300, easing = LinearEasing)), label = "blink")
    val description = when (action) {
        null -> face.dogText()
        "tilt" -> "歪著頭看你"
        "walk" -> "開心地散步"
        "ball" -> "追著球跑"
        "frisbee" -> "跳起來接飛盤"
        else -> face.dogText()
    }
    Canvas(modifier.semantics { contentDescription = "$label，$description" }) {
        drawDog(portrait, stage, face, action, if (action == null) 0f else progress.value, breathe, wag, blink, hand)
    }
}

private fun CatFace.dogText() = when (this) {
    CatFace.PURRING -> "舒服地瞇起眼睛"
    else -> description()
}

/** [t] 是這次動作的進度 0～1 */
private fun DrawScope.drawDog(
    dog: PaintedDog, stage: Int, face: CatFace, prop: String?, t: Float, breathe: Float, wag: Float, blink: Float, hand: ImageBitmap?,
) {
    val st = stage.coerceIn(0, 4)
    val u = minOf(size.width, size.height) * STAGE_SCALE[st]
    val cx = size.width / 2
    val floor = size.height * .93f
    val breath = sin(breathe * 2 * PI).toFloat()
    val ease = sin(t * PI).toFloat().coerceAtLeast(0f)
    val sleeping = face == CatFace.SLEEPING && prop == null
    val lift = when (prop) {
        "frisbee" -> u * .15f * sin(((t - .25f) / .5f).coerceIn(0f, 1f) * PI).toFloat()
        "ball" -> u * .033f * abs(sin(t * 4 * PI).toFloat())
        else -> 0f
    }
    val width = dog.displayWidth(u)
    val height = dog.displayHeight(u)
    val left = cx - width / 2 + (if (prop == "walk") u * .05f * sin(t * 2 * PI).toFloat() else 0f)
    val top = floor - height - lift
    val hr = minOf(width * .205f, height * .34f)
    val phase = sin(wag * 2 * PI).toFloat()
    drawOval(Brush.radialGradient(listOf(Color(0x32785E50), Color.Transparent),
        center = Offset(left + width * .53f, floor), radius = width * .48f),
        Offset(left + width * .08f, floor - u * .024f), Size(width * .84f, u * .038f))
    dog.draw(this, left, top, width, height, face, prop, t, breath, phase, blink)
    val head = dog.head()
    val hx = head.x
    val hy = head.y
    val bx = left + width * .47f
    val by = top + height * .55f
    val bodyW = width * .72f
    val bodyH = height * .45f
    if (!sleeping && prop !in PROP_FOODS) {
        accessories(dog.neck(), hr, st, below = true)
        accessories(head, hr, st, below = false)
    }
    if (face == CatFace.DIRTY) dirt(Offset(bx, by - bodyH * .4f), bodyW * .9f, bodyH, hr)
    // 吃東西：碗（肉乾直接放在地上）在嘴巴前面
    if (prop in PROP_FOODS) {
        val at = Offset(dog.nose().x, dog.nose().y + hr * .28f)
        if (prop == "jerky") jerky(at, hr * .7f) else bowl(prop!!, at, hr * .78f, t)
    }

    // 手上、空中的東西
    when (prop) {
        "ball" -> {
            val bxp = (hx + hr * 1.5f).coerceAtMost(size.width - hr * .35f)
            val byp = floor - hr * .3f - abs(sin(t * 4 * PI).toFloat()) * u * .3f
            tennisBall(Offset(bxp, byp), hr * .3f, t)
        }
        "frisbee" -> {
            val fx = size.width * (1f - t) + hx * t
            val fy = hy - hr * (1.5f - .3f * ease)
            frisbee(Offset(fx.coerceIn(hr * .5f, size.width - hr * .2f), fy), hr * .5f, t)
        }
        "walk" -> {
            val collar = dog.neck()
            val handAt = Offset(size.width * .06f, size.height * .04f)
            val leash = Path().apply {
                moveTo(collar.x, collar.y)
                quadraticTo((collar.x + handAt.x) / 2, (collar.y + handAt.y) / 2 + u * .12f, handAt.x, handAt.y)
            }
            drawPath(leash, Color(0xFFE07A8A), style = Stroke(u * .018f, cap = StrokeCap.Round))
        }
        "pet" -> hand?.let {
            val stroke = (1f - cos(t * 4f * PI).toFloat()) / 2f
            val contact = minOf(t / .11f, (1f - t) / .13f).coerceIn(0f, 1f)
            val tip = Offset(hx - hr * .35f + hr * .5f * stroke, hy - hr * .25f + hr * .15f * stroke - hr * .6f * (1f - contact))
            val w = hr * 2.4f
            val h = w * it.height / it.width
            rotate(-5f + stroke * 9f, tip) {
                drawImage(it, dstOffset = IntOffset((tip.x - w * .06f).toInt(), (tip.y - h * .94f).toInt()),
                    dstSize = IntSize(w.toInt().coerceAtLeast(1), h.toInt().coerceAtLeast(1)), alpha = contact, filterQuality = FilterQuality.High)
            }
        }
        "bath" -> bubbles(Offset(hx, hy), hr, t, floor)
        "brush" -> brush(Offset(bx + bodyW * (.15f * cos(t * 4 * PI).toFloat()), by - bodyH * .45f), hr * .9f, t)
    }

    if (face == CatFace.SLEEPING) {
        zzz(Offset(hx + hr * .55f, hy - hr * .7f), hr * 1.2f, breathe)
    } else if (face != CatFace.OK && prop == null) {
        moodIllustration(face, Offset((hx + hr * 1.25f).coerceAtMost(size.width - u * .09f), hy - hr * 1.05f), u * .075f, wag)
    }
}

private fun DrawScope.accessories(c: Offset, r: Float, stage: Int, below: Boolean) {
    if (below) {
        if (stage == 0) return
        if (stage == 3) {
            // 成犬：圍巾三角巾
            val p = Path().apply {
                moveTo(c.x - r * .7f, c.y - r * .1f)
                quadraticTo(c.x, c.y + r * .12f, c.x + r * .6f, c.y - r * .12f)
                lineTo(c.x - r * .02f, c.y + r * .55f)
                close()
            }
            drawPath(p, Color(0xFFADCBD1))
            drawCircle(Color.White.copy(alpha = .8f), r * .04f, Offset(c.x - r * .1f, c.y + r * .15f))
            drawCircle(Color.White.copy(alpha = .8f), r * .04f, Offset(c.x + r * .15f, c.y + r * .05f))
            return
        }
        drawArc(Color(0xFFE6A39D), 15f, 150f, false, Offset(c.x - r * .62f, c.y - r * .32f), Size(r * 1.24f, r * .5f), style = Stroke(r * .12f, cap = StrokeCap.Round))
        drawCircle(Color(0xFFEAC577), r * .1f, Offset(c.x, c.y + r * .22f))
        return
    }
    if (stage == 2) {
        val bx = c.x + r * .72f
        val by = c.y - r * .78f
        val left = Path().apply { moveTo(bx, by); lineTo(bx - r * .24f, by - r * .14f); lineTo(bx - r * .24f, by + r * .14f); close() }
        val right = Path().apply { moveTo(bx, by); lineTo(bx + r * .24f, by - r * .14f); lineTo(bx + r * .24f, by + r * .14f); close() }
        drawPath(left, Color(0xFFE8AEA7)); drawPath(right, Color(0xFFE8AEA7))
        drawCircle(Color(0xFFBD7F7E), r * .07f, Offset(bx, by))
    }
    if (stage == 4) {
        val y = c.y - r * .86f
        val crown = Path().apply {
            moveTo(c.x - r * .36f, y)
            lineTo(c.x - r * .4f, y - r * .34f)
            lineTo(c.x - r * .18f, y - r * .16f)
            lineTo(c.x, y - r * .42f)
            lineTo(c.x + r * .18f, y - r * .16f)
            lineTo(c.x + r * .4f, y - r * .34f)
            lineTo(c.x + r * .36f, y)
            close()
        }
        drawPath(crown, Color(0xFFF0CE83))
        drawPath(crown, Color(0xFFBF9A58), style = Stroke(width = r * .035f, join = StrokeJoin.Round))
        drawCircle(Color(0xFFE6A39D), r * .06f, Offset(c.x, y - r * .12f))
    }
}

/** 肉乾：一根放在地上 */
private fun DrawScope.jerky(at: Offset, r: Float) = propAt(at, r) {
    drawOval(Color(0x30745343), Offset(-.6f, -.08f), Size(1.2f, .14f))
    rotate(-8f, Offset(0f, -.15f)) {
        drawRoundRect(Color(0xFF8C4A2F), Offset(-.55f, -.3f), Size(1.1f, .26f), CornerRadius(.13f))
        drawRoundRect(Color(0xFFB4673F), Offset(-.5f, -.27f), Size(1f, .09f), CornerRadius(.05f))
        for (i in 0..3) drawLine(Color(0xFF6E3823), Offset(-.35f + i * .22f, -.29f), Offset(-.3f + i * .22f, -.06f), .02f, StrokeCap.Round)
    }
}

private fun DrawScope.tennisBall(c: Offset, r: Float, t: Float) {
    drawOval(Color(0x22745343), Offset(c.x - r, size.height * .93f - r * .2f), Size(r * 2, r * .3f))
    drawCircle(Color(0xFFD8E75A), r, c)
    rotate(t * 720f, c) {
        drawArc(Color.White, -60f, 120f, false, Offset(c.x - r * 1.5f, c.y - r * .8f), Size(r * 1.4f, r * 1.6f), style = Stroke(r * .14f))
        drawArc(Color.White, 120f, 120f, false, Offset(c.x + r * .1f, c.y - r * .8f), Size(r * 1.4f, r * 1.6f), style = Stroke(r * .14f))
    }
}

private fun DrawScope.frisbee(c: Offset, r: Float, t: Float) {
    rotate(-10f + 20f * sin(t * 6 * PI).toFloat(), c) {
        drawOval(Color(0xFFE88BA0), Offset(c.x - r, c.y - r * .32f), Size(r * 2, r * .64f))
        drawOval(Color(0xFFF7B6C4), Offset(c.x - r * .7f, c.y - r * .22f), Size(r * 1.4f, r * .38f))
        drawOval(Color(0xFFE88BA0), Offset(c.x - r * .35f, c.y - r * .11f), Size(r * .7f, r * .2f))
    }
}
