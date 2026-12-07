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
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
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
    val hand = if (prop == "pet") ImageBitmap.imageResource(R.drawable.petting_hand) else null
    if (!animated) {
        Canvas(modifier.semantics { contentDescription = "$label，${face.dogText()}" }) {
            drawDog(look, stage, face, null, 0f, .25f, .25f, 0f, null)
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
        drawDog(look, stage, face, action, if (action == null) 0f else progress.value, breathe, wag, blink, hand)
    }
}

private fun CatFace.dogText() = when (this) {
    CatFace.PURRING -> "舒服地瞇起眼睛"
    else -> description()
}

/** [t] 是這次動作的進度 0～1 */
private fun DrawScope.drawDog(
    look: DogLook, stage: Int, face: CatFace, prop: String?, t: Float, breathe: Float, wag: Float, blink: Float, hand: ImageBitmap?,
) {
    val st = stage.coerceIn(0, 4)
    val u = minOf(size.width, size.height) * STAGE_SCALE[st]
    val cx = size.width / 2
    val floor = size.height * .93f
    val breath = sin(breathe * 2 * PI).toFloat()
    val ease = sin(t * PI).toFloat().coerceAtLeast(0f)
    val sleeping = face == CatFace.SLEEPING && prop == null
    val line = lerp(look.base, INK, .5f)
    val lw = u * .012f
    // 小狗頭比較大
    val puppy = 1.16f - .045f * st

    val legH = u * .19f * look.legs * (if (sleeping) .2f else 1f)
    val bodyW = u * .5f * look.body
    val bodyH = u * .25f
    val walking = prop == "walk"
    val step = if (walking) sin(t * 6 * PI).toFloat() else 0f
    val lift = when (prop) {
        "frisbee" -> u * .2f * sin(((t - .25f) / .5f).coerceIn(0f, 1f) * PI).toFloat()
        "ball" -> u * .03f * abs(sin(t * 4 * PI).toFloat())
        else -> 0f
    } + (if (walking) u * .012f * abs(step) else 0f)
    val bx = cx - u * .07f + (if (walking) u * .05f * sin(t * 2 * PI).toFloat() else 0f)
    val by = floor - legH - bodyH * .42f - lift + breath * u * .004f
    val hr = u * .19f * look.head * puppy
    var hx = bx + bodyW * .42f + (if (sleeping) hr * .25f else 0f)
    var hy = if (sleeping) floor - hr * .9f else by - bodyH * .5f - hr * .32f
    // 吃東西：低頭到碗裡（嘴巴碰到碗）
    val dip = if (prop in PROP_FOODS) minOf(t / .15f, (1f - t) / .15f, 1f).coerceIn(0f, 1f) else 0f
    val eatY = floor - hr * 1.05f
    hy += (eatY - hy).coerceAtLeast(0f) * dip
    hx += hr * .3f * dip
    val headRoll = when (prop) {
        "tilt" -> 16f * ease
        "pet" -> 7f * sin(t * 4 * PI).toFloat()
        "bath" -> 12f * sin(t * 16 * PI).toFloat() * ease
        "ball" -> 6f * sin(t * 4 * PI).toFloat()
        else -> 0f
    }
    val happy = face == CatFace.HAPPY || face == CatFace.PURRING || face == CatFace.PLAYING || prop != null

    // The penumbra stays on the floor. Only paws that carry weight leave a contact shadow.
    val shadowW = (bodyW + hr) * (1.04f - lift / u)
    val shadowAt = Offset(bx + bodyW * .08f, floor - u * .004f)
    propAt(shadowAt, shadowW) {
        val canvas = drawContext.canvas
        canvas.save()
        try {
            canvas.scale(1f, u * .075f / shadowW)
            drawCircle(Brush.radialGradient(listOf(Color(0x386A5147), Color(0x1A9D8070), Color.Transparent),
                Offset.Zero, .54f), .54f, Offset.Zero)
        } finally {
            canvas.restore()
        }
    }

    val tailBase = Offset(bx - bodyW * .43f, by - bodyH * .15f)
    val wagAngle = sin(wag * 2 * PI).toFloat() * (if (sleeping) 4f else if (happy) 24f else 10f)
    rotate(wagAngle, tailBase) { tail(look, tailBase, u, line, lw) }

    val paw = look.light ?: lerp(look.base, Color(0xFFFFD9B4), .13f)
    if (!sleeping) {
        val legW = u * (.069f + .008f * look.fluff)
        val rear = bx - bodyW * .31f
        val front = bx + bodyW * .31f
        val farColor = lerp(look.base, Color(0xFF625053), .28f)
        val farPaw = lerp(paw, farColor, .34f)
        val backStep = -step * legW * .70f
        val frontStep = step * legW * .70f
        val pawLift = if (prop == "ball") legH * .39f * ease else 0f
        val rightFootY = floor - lift - pawLift
        fun limb(x: Float, stride: Float, ground: Float, hind: Boolean, far: Boolean) {
            val swing = if (walking) (stride / legW).coerceAtLeast(0f) * legH * .20f else 0f
            val sole = ground - swing - (if (far) u * .017f else 0f)
            if (floor - sole < .03f * u) {
                val alpha = ((1f - (floor - sole) / (.03f * u)) * .16f).coerceIn(0f, .18f)
                drawOval(line.copy(alpha = alpha), Offset(x + stride - legW * .75f, floor - u * .012f),
                    Size(legW * 1.85f, u * .020f))
            }
            leg(Offset(x, by + bodyH * .08f), legW * (if (far) .87f else 1f), sole, stride, hind,
                if (far) farColor else look.base, if (far) farPaw else paw, line, lw)
        }
        limb(rear + legW * .96f, -backStep, floor - lift, hind = true, far = true)
        limb(front + legW * .98f, -frontStep, rightFootY, hind = false, far = true)
        limb(rear, backStep, floor - lift, hind = true, far = false)
        limb(front, frontStep, rightFootY - pawLift * .36f, hind = false, far = false)
    } else {
        // Fold the foreleg under the chest; the pale toes rest just beyond the chin.
        propAt(Offset(hx - hr * .58f, floor), hr) {
            val foreleg = Path().apply {
                moveTo(-.18f, -.39f)
                cubicTo(.09f, -.32f, .41f, -.23f, .74f, -.23f)
                cubicTo(1.12f, -.30f, 1.26f, -.07f, 1.07f, -.02f)
                cubicTo(.70f, .04f, .03f, -.005f, -.18f, -.10f)
                close()
            }
            drawPath(foreleg, look.base)
            clipPath(foreleg) { drawOval(paw, Offset(.73f, -.28f), Size(.53f, .32f)) }
            drawPath(foreleg, line, style = Stroke(lw / hr, join = StrokeJoin.Round))
        }
    }

    dogBody(look, Offset(bx, by), bodyW, bodyH, line, lw)
    if (face == CatFace.DIRTY) dirt(Offset(bx, by - bodyH * .4f), bodyW * .9f, bodyH, hr)


    // 項圈和長大的配件（在頭下面）
    accessories(Offset(hx - hr * .08f, hy + hr * .78f), hr, st, below = true)

    // 頭
    rotate(headRoll, Offset(hx, hy + hr * .7f)) {
        head(look, Offset(hx, hy), hr, face, prop, happy, blink, line, lw)
        accessories(Offset(hx, hy), hr, st, below = false)
    }

    // 吃東西：碗（肉乾直接放在地上）在嘴巴前面
    if (prop in PROP_FOODS) {
        val at = Offset(bx + bodyW * .42f + hr * .3f, floor - u * .005f)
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
            val collar = Offset(hx - hr * .45f, hy + hr * .7f)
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

/** 大腿和胸部連成不同弧度，保留腰窩和胸毛的輪廓。 */
private fun DrawScope.dogBody(look: DogLook, center: Offset, width: Float, height: Float, line: Color, lw: Float) =
    propAt(center, width) {
        val h = height / width
        val fluff = look.fluff
        val body = Path().apply {
            moveTo(-.50f, -.03f * h)
            cubicTo(-.52f, -.36f * h, -.40f, -.56f * h, -.23f, -.50f * h)
            cubicTo(.04f, -.42f * h, .22f, -.57f * h, .34f, -.70f * h)
            cubicTo(.46f, -.63f * h, .54f, -.40f * h, .51f, -.04f * h)
            quadraticTo(.53f + .022f * fluff, .18f * h, .50f, .23f * h)
            if (fluff > .12f) {
                quadraticTo(.52f, .26f * h, .53f, .28f * h)
                quadraticTo(.49f, .30f * h, .47f, .29f * h)
            }
            cubicTo(.43f, .52f * h, .28f, .58f * h, .15f, .48f * h)
            cubicTo(-.04f, .31f * h, -.12f, .29f * h, -.23f, .39f * h)
            cubicTo(-.39f, .52f * h, -.51f, .32f * h, -.50f, -.03f * h)
            close()
        }
        val sunlight = lerp(look.base, Color(0xFFFFE8BF), .24f)
        val shade = lerp(look.base, Color(0xFF604947), .31f)
        drawPath(body, Brush.linearGradient(listOf(sunlight, look.base, shade),
            Offset(-.19f, -.54f * h), Offset(.04f, .56f * h)))
        clipPath(body) {
            val saddle = look.dark ?: if (look.mask == DogMask.HUSKY) lerp(look.base, Color(0xFF444654), .58f) else null
            if (saddle != null) {
                val mantle = Path().apply {
                    moveTo(-.55f, -.76f * h); lineTo(.30f, -.76f * h)
                    cubicTo(.22f, -.28f * h, .11f, -.06f * h, -.02f, -.03f * h)
                    cubicTo(-.13f, .00f, -.15f, .18f * h, -.27f, .19f * h)
                    quadraticTo(-.41f, .14f * h, -.56f, -.06f * h); close()
                }
                drawPath(mantle, Brush.verticalGradient(listOf(lerp(saddle, sunlight, .18f), saddle), -.55f * h, .2f * h))
            }
            look.light?.let { bib ->
                val chest = Path().apply {
                    moveTo(.45f, -.68f * h)
                    cubicTo(.27f, -.49f * h, .28f, -.09f * h, .20f, .07f * h)
                    quadraticTo(.19f, .00f, .18f, -.04f * h)
                    cubicTo(.14f, .21f * h, -.04f, .39f * h, -.22f, .37f * h)
                    quadraticTo(.12f, .77f * h, .55f, .54f * h); lineTo(.60f, -.67f * h); close()
                }
                drawPath(chest, Brush.linearGradient(listOf(lerp(bib, sunlight, .22f), lerp(bib, shade, .22f)),
                    Offset(.33f, -.21f * h), Offset(.42f, .52f * h)))
            }
            // Short, curved strokes follow the hip rather than repeating across the whole coat.
            val nap = if (saddle != null) lerp(saddle, sunlight, .34f) else sunlight
            for (i in 0..3) {
                val x = -.38f + i * .044f
                val y = h * (-.25f - .04f * (i % 3))
                val stroke = Path().apply {
                    moveTo(x, y)
                    if (look.curly) cubicTo(x + .035f, y - .065f * h, x + .061f, y + .037f * h, x + .030f, y + .055f * h)
                    else quadraticTo(x + .02f, y - .05f * h, x + .057f + fluff * .025f, y - .05f * h)
                }
                drawPath(stroke, nap.copy(alpha = .65f), style = Stroke(.0065f, cap = StrokeCap.Round))
            }
            val haunch = Path().apply {
                moveTo(-.40f, .19f * h)
                cubicTo(-.36f, .33f * h, -.29f, .33f * h, -.24f, .24f * h)
            }
            drawPath(haunch, shade.copy(alpha = .58f), style = Stroke(.008f, cap = StrokeCap.Round))
        }
        drawPath(body, line.copy(alpha = .78f), style = Stroke(lw / width, join = StrokeJoin.Round))
    }

/** 前腳承重，後腳彎曲；腳掌始終指向行進方向。 */
private fun DrawScope.leg(top: Offset, width: Float, ground: Float, reach: Float, hind: Boolean,
    color: Color, paw: Color, line: Color, lw: Float) = propAt(top, width) {
    val h = (ground - top.y) / width
    val toe = reach / width
    val heel = if (hind) -.60f else -.27f
    val topLeft = if (hind) -.66f else -.42f
    val foot = Path().apply {
        moveTo(topLeft, 0f)
        cubicTo(topLeft - .12f, h * .25f, heel - .21f, h * .45f, toe + heel, h * .67f)
        quadraticTo(toe - .30f, h * .80f, toe - .36f, h - .24f)
        cubicTo(toe - .39f, h - .06f, toe - .28f, h, toe - .12f, h)
        lineTo(toe + .46f, h)
        cubicTo(toe + .76f, h, toe + .79f, h - .27f, toe + .57f, h - .39f)
        quadraticTo(toe + .40f, h - .49f, toe + .25f, h - .45f)
        quadraticTo(toe + .13f, h * .70f, toe + .18f, h * .56f)
        cubicTo(if (hind) .69f else .34f, h * .34f, .57f, h * .18f, .46f, .03f)
        close()
    }
    val shade = lerp(color, line, .32f)
    drawPath(foot, Brush.horizontalGradient(listOf(shade, color, lerp(color, Color(0xFFFFE3B7), .12f)), -.7f, .55f))
    clipPath(foot) {
        val sock = Path().apply {
            moveTo(toe - .55f, h - .37f)
            quadraticTo(toe - .13f, h - .24f, toe + .18f, h - .64f)
            quadraticTo(toe + .30f, h - .43f, toe + .87f, h - .49f)
            lineTo(toe + .9f, h + .1f); lineTo(toe - .55f, h + .1f); close()
        }
        drawPath(sock, paw)
        val toes = Path().apply {
            moveTo(toe + .21f, h - .03f); quadraticTo(toe + .25f, h - .16f, toe + .22f, h - .22f)
            moveTo(toe + .45f, h - .025f); quadraticTo(toe + .50f, h - .12f, toe + .46f, h - .16f)
        }
        drawPath(toes, line.copy(alpha = .65f), style = Stroke(.046f, cap = StrokeCap.Round))
    }
    drawPath(foot, line.copy(alpha = .8f), style = Stroke(lw / width, join = StrokeJoin.Round))
}

private fun DrawScope.tail(look: DogLook, base: Offset, unit: Float, line: Color, lw: Float) = propAt(base, unit) {
    val tail = Path().apply {
        moveTo(.025f, .037f)
        when (look.tail) {
            DogTail.CURL -> {
                cubicTo(-.044f, .046f, -.119f, -.024f, -.109f, -.108f)
                cubicTo(-.102f, -.177f, -.045f, -.211f, .010f, -.188f)
                cubicTo(.060f, -.170f, .060f, -.111f, .023f, -.095f)
                quadraticTo(.040f, -.158f, -.014f, -.150f)
                cubicTo(-.075f, -.134f, -.055f, -.035f, .036f, -.025f)
            }
            DogTail.PLUME -> {
                cubicTo(-.021f, .050f, -.094f, .029f, -.128f, -.021f)
                quadraticTo(-.106f, -.010f, -.103f, -.018f)
                quadraticTo(-.159f, -.065f, -.167f, -.123f)
                quadraticTo(-.151f, -.104f, -.140f, -.104f)
                cubicTo(-.157f, -.150f, -.132f, -.188f, -.112f, -.203f)
                cubicTo(-.117f, -.130f, -.061f, -.069f, .037f, -.029f)
            }
            DogTail.OTTER -> {
                cubicTo(-.004f, .057f, -.144f, .026f, -.188f, -.086f)
                cubicTo(-.147f, -.062f, -.079f, -.031f, .032f, -.033f)
            }
            DogTail.SICKLE -> {
                cubicTo(-.095f, .011f, -.155f, -.088f, -.116f, -.166f)
                quadraticTo(-.092f, -.218f, -.042f, -.226f)
                cubicTo(-.111f, -.159f, -.085f, -.070f, .034f, -.024f)
            }
            DogTail.THIN -> {
                cubicTo(-.044f, .030f, -.119f, -.026f, -.135f, -.155f)
                cubicTo(-.111f, -.110f, -.086f, -.043f, .033f, -.018f)
            }
            DogTail.STUB -> {
                cubicTo(-.015f, .045f, -.074f, .010f, -.070f, -.042f)
                quadraticTo(-.065f, -.063f, -.037f, -.045f)
                quadraticTo(.001f, -.054f, .027f, -.024f)
            }
        }
        close()
    }
    val light = look.light ?: lerp(look.base, Color(0xFFFFEACB), .26f)
    drawPath(tail, Brush.linearGradient(listOf(lerp(light, look.base, .38f), look.base, lerp(look.base, line, .32f)),
        Offset(-.12f, -.17f), Offset(.02f, .035f)))
    if (look.mask == DogMask.BEAGLE && look.tail == DogTail.THIN) {
        clipPath(tail) { drawOval(light, Offset(-.17f, -.20f), Size(.097f, .12f)) }
    }
    drawPath(tail, line, style = Stroke(lw / unit, join = StrokeJoin.Round))
}


/** The same face rig is used in the breed picker and during care. Coordinates below are head radii. */
private fun DrawScope.head(look: DogLook, c: Offset, r: Float, face: CatFace, prop: String?, happy: Boolean, blink: Float, line: Color, lw: Float) = propAt(c, r) {
    val base = look.base
    val cream = look.light ?: lerp(base, Color(0xFFBFA99A), .20f)
    val light = lerp(base, Color(0xFFFFE8C9), .24f)
    val shade = lerp(base, Color(0xFF423338), .29f)
    val edge = lerp(line, shade, .45f)
    val width = (lw / r).coerceIn(.023f, .040f)
    val fluffy = look.fluff
    val cheek = .80f + fluffy * .10f
    val chin = .72f + (look.muzzle - .5f) * .13f
    val brow = -.83f - .055f * fluffy
    for (side in -1..1 step 2) if (look.ear != DogEar.FLOP) {
        dogEar(look, side.toFloat(), edge, width)
    }

    val skull = Path().apply {
        moveTo(-.82f, -.19f)
        cubicTo(-.90f, -.56f, -.59f, brow, -.22f, brow)
        quadraticTo(.04f, brow - .07f, .33f, brow + .01f)
        cubicTo(.70f, brow + .07f, .88f, -.54f, .81f, -.17f)
        quadraticTo(.86f, .08f, cheek + .045f, .20f)
        quadraticTo(cheek + .012f, .23f, cheek - .015f, .23f)
        quadraticTo(cheek + .018f, .29f, cheek + .018f, .32f)
        cubicTo(.63f, .39f, .57f, chin - .05f, .21f, chin)
        quadraticTo(.01f, chin + .09f, -.26f, chin - .015f)
        cubicTo(-.58f, chin - .10f, -.60f, .46f, -cheek - .07f, .39f)
        quadraticTo(-cheek - .045f, .32f, -cheek, .29f)
        quadraticTo(-cheek - .04f, .30f, -cheek - .08f, .27f)
        quadraticTo(-.79f, .08f, -.82f, -.19f)
        close()
    }
    drawPath(skull, edge, style = Stroke(width, join = StrokeJoin.Round))
    drawPath(skull, Brush.radialGradient(listOf(light, base, shade), Offset(-.25f, -.49f), 1.28f))
    val hasBib = look.mask == DogMask.URAJIRO || look.mask == DogMask.CORGI || look.mask == DogMask.HUSKY
    if (hasBib) {
        val rise = if (look.mask == DogMask.HUSKY) -.36f else .02f
        val bib = Path().apply {
            moveTo(-.79f, .21f)
            cubicTo(-.54f, .25f, -.57f, rise, -.42f, rise)
            cubicTo(-.22f, rise, -.18f, .23f, .01f, .20f)
            cubicTo(.23f, .19f, .24f, rise - .02f, .42f, rise - .015f)
            quadraticTo(.54f, rise, .58f, rise + .13f)
            quadraticTo(.66f, .21f, .78f, .18f)
            cubicTo(.61f, .40f, .51f, chin - .01f, .14f, chin)
            cubicTo(-.43f, chin + .08f, -.46f, .43f, -.79f, .21f)
            close()
        }
        drawPath(bib, Brush.linearGradient(listOf(cream, lerp(cream, base, .2f)), Offset(0f, -.2f), Offset(.4f, chin)))
    }
    if (look.mask in dogBlazes) {
        val broad = if (look.mask == DogMask.BLAZE) .19f else .105f
        val blaze = Path().apply {
            moveTo(.01f - broad, brow + .015f)
            quadraticTo(.02f, brow, .085f, brow + .025f)
            cubicTo(.13f, -.55f, -.005f, -.44f, .10f, -.20f)
            quadraticTo(.13f, -.06f, .22f, .13f)
            quadraticTo(.035f, .29f, -.14f, .16f)
            cubicTo(.04f, -.27f, -.085f, -.35f, -.07f, -.59f)
            close()
        }
        drawPath(blaze, cream)
    }
    // Short, tapered fur strokes follow the cheekbones and the ridge between the ears.
    val fibre = lerp(base, cream, .30f)
    for (side in -1..1 step 2) {
        val s = side.toFloat()
        for (i in 0..2) {
            val y = .12f + i * .074f
            val x = .58f - i * .012f
            val stroke = Path().apply {
                moveTo(s * x, y); quadraticTo(s * (x + .09f), y + .045f, s * (x + .17f), y + .016f)
                quadraticTo(s * (x + .08f), y + .076f, s * x, y); close()
            }
            drawPath(stroke, if (hasBib) lerp(base, cream, .63f) else fibre)
        }
    }
    if (look.curly || fluffy > .7f) {
        val curl = lerp(base, shade, .65f)
        for (i in 0..4) {
            val x = (i - 2) * .18f
            val y = brow + .15f + abs(i - 2) * .04f
            val lock = Path().apply {
                moveTo(x - .075f, y + .055f)
                if (look.curly) cubicTo(x - .14f, y - .04f, x + .055f, y - .10f, x + .07f, y)
                else quadraticTo(x, y - .075f, x + .10f, y - .055f)
            }
            drawPath(lock, curl.copy(alpha = .65f), style = Stroke(.018f, cap = StrokeCap.Round))
        }
    }
    if (look.ear == DogEar.FLOP || look.ear == DogEar.FOLD) {
        for (side in -1..1 step 2) dogEarFold(look, side.toFloat(), edge, width)
    }

    val worried = face == CatFace.SAD || face == CatFace.HUNGRY
    val rested = face == CatFace.SLEEPING || face == CatFace.PURRING || prop == "pet"
    val blinkAmount = (1f - abs(blink - .72f) / .026f).coerceIn(0f, 1f)
    val openness = if (rested) 0f else (1f - blinkAmount) * (if (face == CatFace.HAPPY) .80f else 1f)
    val gaze = when (prop) {
        "ball", "frisbee" -> Offset(.044f, -.026f)
        "can", "jerky", "kibble" -> Offset(.009f, .031f)
        else -> if (worried) Offset(-.009f, -.019f) else Offset(.014f, -.004f)
    }
    val faceInk = Color(0xFF34282A)
    for (side in -1..1 step 2) {
        val s = side.toFloat()
        val x = s * (.333f + (1f - look.muzzle) * .029f)
        val y = -.12f + s * .014f
        if (look.mask == DogMask.BEARD || look.mask == DogMask.URAJIRO || worried) {
            val innerY = y - if (worried) .27f else .21f
            val eyebrow = Path().apply {
                moveTo(x - s * .14f, innerY)
                quadraticTo(x + s * .02f, innerY - .105f, x + s * .18f, y - .18f)
                quadraticTo(x + s * .13f, y - .16f, x + s * .09f, y - .17f)
                quadraticTo(x, innerY - .012f, x - s * .14f, innerY + .027f)
                close()
            }
            val color = if (look.mask == DogMask.BEARD || look.mask == DogMask.URAJIRO) cream else shade
            drawPath(eyebrow, color)
        }
        dogEye(Offset(x, y), openness, gaze, look, faceInk)
    }
    val m = look.muzzle
    val muzzleColor = when (look.mask) {
        DogMask.DARK_MUZZLE -> lerp(base, Color(0xFF45383A), .70f)
        DogMask.NONE -> lerp(base, cream, .58f)
        else -> cream
    }
    val noseAt = Offset(.055f + .038f * (m - 1f), .17f + .19f * (m - .5f))
    val mouthY = noseAt.y + .21f
    val muzzle = Path().apply {
        moveTo(noseAt.x - .32f, .25f)
        cubicTo(noseAt.x - .23f, .16f, noseAt.x - .20f, noseAt.y - .115f, noseAt.x - .02f, noseAt.y - .13f)
        cubicTo(noseAt.x + .18f, noseAt.y - .13f, noseAt.x + .17f, .18f, noseAt.x + .30f, .25f)
        cubicTo(noseAt.x + .49f, .40f, noseAt.x + .30f, mouthY + .11f, noseAt.x + .14f, mouthY + .07f)
        quadraticTo(noseAt.x + .02f, mouthY + .12f, noseAt.x - .14f, mouthY + .08f)
        cubicTo(noseAt.x - .37f, mouthY + .12f, noseAt.x - .46f, .37f, noseAt.x - .32f, .25f)
        close()
    }
    if (look.mask == DogMask.BEARD) {
        val beard = Path().apply {
            moveTo(-.35f, .22f); quadraticTo(0f, .12f, .42f, .25f)
            quadraticTo(.53f, .44f, .62f, .47f); quadraticTo(.57f, .50f, .49f, .49f)
            quadraticTo(.42f, .67f, .32f, .74f); lineTo(.29f, .65f)
            quadraticTo(.17f, .83f, .08f, .87f); lineTo(.03f, .77f)
            quadraticTo(-.05f, .83f, -.14f, .85f); quadraticTo(-.40f, .71f, -.42f, .50f)
            lineTo(-.52f, .52f); quadraticTo(-.44f, .38f, -.35f, .22f); close()
        }
        drawPath(beard, Brush.linearGradient(listOf(cream, lerp(cream, base, .38f)), Offset(0f, .26f), Offset(.15f, .87f)))
    }
    drawPath(muzzle, Brush.radialGradient(listOf(lerp(muzzleColor, Color(0xFFFFEDD3), .19f), muzzleColor,
        lerp(muzzleColor, shade, .19f)), Offset(noseAt.x - .085f, noseAt.y - .06f), .52f))
    val smile = happy && !rested && prop !in PROP_FOODS && !worried
    if (smile) {
        val mouth = Path().apply {
            moveTo(noseAt.x - .21f, mouthY - .048f)
            quadraticTo(noseAt.x, mouthY + .055f, noseAt.x + .23f, mouthY - .055f)
            cubicTo(noseAt.x + .17f, mouthY + .18f, noseAt.x - .09f, mouthY + .23f, noseAt.x - .21f, mouthY - .048f)
            close()
        }
        drawPath(mouth, Color(0xFF674040))
        val tongue = Path().apply {
            moveTo(noseAt.x - .069f, mouthY + .075f); quadraticTo(noseAt.x + .015f, mouthY + .054f, noseAt.x + .125f, mouthY + .06f)
            cubicTo(noseAt.x + .16f, mouthY + .25f, noseAt.x - .09f, mouthY + .26f, noseAt.x - .069f, mouthY + .075f); close()
        }
        drawPath(tongue, Color(0xFFDD9494))
        drawLine(Color(0xFFBC797B), Offset(noseAt.x + .035f, mouthY + .085f), Offset(noseAt.x + .026f, mouthY + .14f), .011f, StrokeCap.Round)
    }
    val mouth = Path().apply {
        moveTo(noseAt.x, noseAt.y + .065f); quadraticTo(noseAt.x + .003f, mouthY - .05f, noseAt.x, mouthY - .04f)
        quadraticTo(noseAt.x - .09f, mouthY + .035f, noseAt.x - .195f, mouthY - .052f)
        moveTo(noseAt.x, mouthY - .04f); quadraticTo(noseAt.x + .10f, mouthY + .018f, noseAt.x + .20f, mouthY - .064f)
    }
    drawPath(mouth, lerp(muzzleColor, faceInk, .72f), style = Stroke(.021f, cap = StrokeCap.Round))
    propAt(noseAt, .91f + .11f * m) {
        val nose = Path().apply {
            moveTo(-.173f, -.055f); cubicTo(-.19f, -.14f, .12f, -.145f, .173f, -.073f)
            quadraticTo(.208f, -.008f, .102f, .044f); quadraticTo(.031f, .113f, -.021f, .101f)
            quadraticTo(-.14f, .068f, -.173f, -.055f); close()
        }
        drawPath(nose, Brush.linearGradient(listOf(lerp(look.nose, Color(0xFFAA9094), .43f), look.nose),
            Offset(-.07f, -.12f), Offset(.045f, .09f)))
        drawOval(look.nose, Offset(-.14f, -.04f), Size(.065f, .032f))
        drawOval(look.nose, Offset(.085f, -.048f), Size(.058f, .029f))
        drawOval(Color(0x8CE6D5D0), Offset(-.084f, -.087f), Size(.085f, .019f))
    }
}

private val dogBlazes = setOf(DogMask.CORGI, DogMask.HUSKY, DogMask.BLAZE, DogMask.BEAGLE)

private fun DrawScope.dogEar(look: DogLook, side: Float, edge: Color, width: Float) {
    val ear = look.earColor ?: look.base
    val lift = if (look.ear == DogEar.FOLD) .44f else .56f * look.earSize
    val x = .63f + .14f * (look.earSize - .9f)
    val y = -.57f - lift
    val round = if (look.ear == DogEar.BAT) .15f else .045f
    val outer = Path().apply {
        moveTo(side * .85f, -.27f)
        cubicTo(side * (x + .22f), -.58f, side * (x + round), y + .018f, side * x, y)
        cubicTo(side * (x - round), y - .033f, side * .30f, -.81f, side * .21f, -.66f)
        quadraticTo(side * .42f, -.29f, side * .85f, -.27f); close()
    }
    drawPath(outer, edge, style = Stroke(width, join = StrokeJoin.Round))
    drawPath(outer, Brush.linearGradient(listOf(lerp(ear, Color(0xFFFFE5C6), .24f), ear,
        lerp(ear, edge, .37f)), Offset(side * x, y), Offset(side * .73f, -.37f)))
    if (look.ear == DogEar.FOLD) return
    val centre = Path().apply {
        moveTo(side * .77f, -.47f)
        cubicTo(side * .80f, -.64f, side * (x + .044f), y + .15f, side * (x - .005f), y + .13f)
        quadraticTo(side * .51f, y + .23f, side * .35f, -.64f)
        quadraticTo(side * .56f, -.68f, side * .77f, -.47f); close()
    }
    val blush = lerp(ear, Color(0xFFCB8F88), if (ear.luminanceLike() < .25f) .32f else .75f)
    drawPath(centre, Brush.linearGradient(listOf(lerp(blush, Color(0xFFF6CABA), .23f), lerp(blush, ear, .36f)),
        Offset(side * x, y + .12f), Offset(side * .53f, -.5f)))
}

private fun DrawScope.dogEarFold(look: DogLook, side: Float, edge: Color, width: Float) {
    val color = look.earColor ?: lerp(look.base, edge, .32f)
    val long = -.1f + .67f * look.earSize
    val drop = look.ear == DogEar.FLOP
    val flap = Path().apply {
        moveTo(side * .52f, -.66f)
        if (drop) {
            cubicTo(side * .74f, -.82f, side * 1.00f, -.62f, side * 1.00f, -.36f)
            cubicTo(side * 1.01f, -.05f, side * 1.18f, long - .17f, side * .99f, long)
            cubicTo(side * .85f, long + .14f, side * .71f, long - .01f, side * .73f, .22f)
            quadraticTo(side * .80f, -.38f, side * .52f, -.66f)
        } else {
            quadraticTo(side * .71f, -1.01f, side * .97f, -.70f)
            quadraticTo(side * .90f, -.66f, side * .78f, -.43f)
            quadraticTo(side * .63f, -.55f, side * .52f, -.66f)
        }
        close()
    }
    drawPath(flap, edge, style = Stroke(width * .84f, join = StrokeJoin.Round))
    drawPath(flap, Brush.linearGradient(listOf(lerp(color, Color(0xFFFFDFC2), .24f), color, lerp(color, edge, .47f)),
        Offset(side * .54f, -.68f), Offset(side * .97f, if (drop) long else -.44f)))
    if (drop) {
        val fold = Path().apply {
            moveTo(side * .72f, -.53f)
            cubicTo(side * .92f, -.41f, side * .77f, long - .32f, side * .86f, long - .13f)
        }
        drawPath(fold, lerp(color, edge, .52f), style = Stroke(.021f, cap = StrokeCap.Round))
    }
}

private fun DrawScope.dogEye(at: Offset, openness: Float, gaze: Offset, look: DogLook, ink: Color) = propAt(at, 1f) {
    val socket = lerp(look.base, ink, .43f)
    if (openness < .09f) {
        val lid = Path().apply {
            moveTo(-.14f, -.014f); quadraticTo(-.018f, .073f, .142f, -.012f)
        }
        drawPath(lid, if (look.base.luminanceLike() < .24f) lerp(ink, Color(0xFFCFB4A4), .38f) else ink,
            style = Stroke(.031f, cap = StrokeCap.Round))
        return@propAt
    }
    val iris = if (look.blueEyes) Color(0xFF92BBC6) else Color(0xFF966C50)
    val h = .155f * openness
    val eye = Path().apply {
        moveTo(-.146f, .009f); cubicTo(-.13f, -h * 1.05f, .087f, -h * 1.18f, .146f, -.008f)
        cubicTo(.12f, h * .93f, -.09f, h * 1.08f, -.146f, .009f); close()
    }
    // The same almond-shaped lid clips the iris and catchlights throughout the blink.
    drawPath(eye, if (look.base.luminanceLike() < .24f) lerp(look.base, Color(0xFFE6CDBB), .32f) else socket,
        style = Stroke(.037f, join = StrokeJoin.Round))
    drawPath(eye, lerp(iris, Color(0xFFFFE9D5), .47f))
    clipPath(eye) {
        val focus = gaze + Offset(0f, -.005f)
        drawCircle(Brush.radialGradient(listOf(ink, iris, lerp(iris, ink, .52f)), focus, .144f), .144f, focus)
        drawCircle(ink, .086f, focus)
        drawCircle(Color(0xFFFFF6E9), .032f, focus + Offset(-.034f, -.045f))
        drawCircle(Color(0xFFCBBFB6), .012f, focus + Offset(.038f, .033f))
    }
}

private fun Color.luminanceLike() = .3f * red + .59f * green + .11f * blue

/** 項圈（[below]，在頭下面）、蝴蝶結和皇冠（在頭上） */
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
