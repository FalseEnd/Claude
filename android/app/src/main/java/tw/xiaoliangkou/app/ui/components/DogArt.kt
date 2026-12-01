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

    // 影子
    val shadowW = (bodyW + hr) * 1.05f * (1f - lift / u)
    drawOval(Color(0x167C5A49), Offset(bx + hr * .2f - shadowW / 2, floor - u * .03f), Size(shadowW, u * .06f))

    // 尾巴（在身體後面，搖來搖去）
    val tailBase = Offset(bx - bodyW * .46f, by - bodyH * .2f)
    val wagAngle = sin(wag * 2 * PI).toFloat() * (if (sleeping) 4f else if (happy) 24f else 10f)
    rotate(wagAngle, tailBase) { tail(look, tailBase, u, line, lw) }

    // 後面的兩隻腳（比較暗）
    val legW = u * .075f
    val backX = bx - bodyW * .33f
    val frontX = bx + bodyW * .27f
    val farColor = lerp(look.base, Color.Black, .14f)
    val paw = look.light ?: lerp(look.base, Color.White, .2f)
    val raise = if (prop == "ball") legH * .45f * ease else 0f
    if (!sleeping) {
        leg(Offset(backX + legW * .55f - step * legW * .4f, by), legW, legH + bodyH * .3f - u * .012f, farColor, paw, line, lw, floor - lift - u * .012f)
        leg(Offset(frontX + legW * .55f + step * legW * .4f, by), legW, legH + bodyH * .3f - u * .012f, farColor, paw, line, lw, floor - lift - u * .012f - raise)
    }

    // 身體
    fur(Offset(bx, by), bodyW / 2, bodyH / 2, look.base, look.fluff, look.curly, line, lw)
    look.dark?.let { saddle -> drawArc(saddle, 190f, 160f, true, Offset(bx - bodyW * .42f, by - bodyH * .5f), Size(bodyW * .8f, bodyH * .75f)) }
    if (look.mask == DogMask.HUSKY) drawArc(lerp(look.base, Color.Black, .25f), 190f, 160f, true, Offset(bx - bodyW * .45f, by - bodyH * .5f), Size(bodyW * .85f, bodyH * .6f))
    look.light?.let { belly ->
        drawOval(belly, Offset(bx - bodyW * .1f, by - bodyH * .02f), Size(bodyW * .55f, bodyH * .5f))
    }
    if (face == CatFace.DIRTY) dirt(Offset(bx, by - bodyH * .4f), bodyW * .9f, bodyH, hr)

    // 前面的兩隻腳
    if (!sleeping) {
        leg(Offset(backX + step * legW * .4f, by + u * .005f), legW, legH + bodyH * .3f, look.base, paw, line, lw, floor - lift)
        leg(Offset(frontX - step * legW * .4f, by + u * .005f), legW, legH + bodyH * .3f, look.base, paw, line, lw, floor - lift - raise * 1.4f)
    } else {
        // 趴著：前腳伸在頭前面
        drawOval(look.base, Offset(hx - hr * .4f, floor - u * .055f), Size(hr * 1.2f, u * .05f))
        drawOval(paw, Offset(hx + hr * .55f, floor - u * .055f), Size(hr * .3f, u * .05f))
    }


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

/** 一塊毛：蓬鬆的狗邊緣是一圈小圓（捲毛再多一點） */
private fun DrawScope.fur(c: Offset, rx: Float, ry: Float, color: Color, fluff: Float, curly: Boolean, line: Color, lw: Float) {
    if (fluff < .3f) {
        drawOval(line, Offset(c.x - rx - lw, c.y - ry - lw), Size(2 * (rx + lw), 2 * (ry + lw)))
        drawOval(color, Offset(c.x - rx, c.y - ry), Size(2 * rx, 2 * ry))
        return
    }
    val n = if (curly) 18 else 13
    val r = minOf(rx, ry) * (.14f + .16f * fluff)
    val pts = (0 until n).map { i ->
        val a = i * 2 * PI / n
        Offset(c.x + cos(a).toFloat() * (rx - r * .55f), c.y + sin(a).toFloat() * (ry - r * .55f))
    }
    pts.forEach { drawCircle(line, r + lw, it) }
    drawOval(line, Offset(c.x - rx + r * .4f - lw, c.y - ry + r * .4f - lw), Size(2 * (rx - r * .4f + lw), 2 * (ry - r * .4f + lw)))
    pts.forEach { drawCircle(color, r, it) }
    drawOval(color, Offset(c.x - rx + r * .4f, c.y - ry + r * .4f), Size(2 * (rx - r * .4f), 2 * (ry - r * .4f)))
    if (curly) {
        val curl = lerp(color, Color.Black, .12f)
        pts.forEachIndexed { i, p ->
            if (i % 2 == 0) drawArc(curl, 200f, 140f, false, Offset(p.x - r * .5f, p.y - r * .5f), Size(r, r), style = Stroke(lw * .8f, cap = StrokeCap.Round))
        }
    }
}

/** 一隻腳：從身體下面到地上，腳掌顏色淺一點 */
private fun DrawScope.leg(top: Offset, w: Float, minH: Float, color: Color, paw: Color, line: Color, lw: Float, ground: Float) {
    val h = maxOf(minH * .6f, ground - top.y)
    drawRoundRect(line, Offset(top.x - w / 2 - lw, top.y - lw), Size(w + 2 * lw, h + 2 * lw), CornerRadius(w / 2 + lw))
    drawRoundRect(color, Offset(top.x - w / 2, top.y), Size(w, h), CornerRadius(w / 2))
    drawOval(paw, Offset(top.x - w * .55f, top.y + h - w * .5f), Size(w * 1.1f, w * .55f))
}

private fun DrawScope.tail(look: DogLook, base: Offset, u: Float, line: Color, lw: Float) {
    val c = look.base
    val under = look.light ?: lerp(c, Color.White, .15f)
    fun curve(tip: Offset, c1: Offset, c2: Offset, width: Float, color: Color = c) {
        val p = Path().apply { moveTo(base.x, base.y); cubicTo(c1.x, c1.y, c2.x, c2.y, tip.x, tip.y) }
        drawPath(p, line, style = Stroke(width + 2 * lw, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(p, color, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
    when (look.tail) {
        DogTail.THIN -> {
            curve(base + Offset(-u * .1f, -u * .17f), base + Offset(-u * .1f, 0f), base + Offset(-u * .12f, -u * .1f), u * .03f)
            if (look.mask == DogMask.BEAGLE) drawCircle(Color.White, u * .02f, base + Offset(-u * .1f, -u * .17f))
        }
        DogTail.OTTER -> curve(base + Offset(-u * .17f, -u * .05f), base + Offset(-u * .06f, 0f), base + Offset(-u * .12f, -u * .02f), u * .06f)
        DogTail.SICKLE -> {
            curve(base + Offset(-u * .01f, -u * .2f), base + Offset(-u * .15f, -u * .04f), base + Offset(-u * .14f, -u * .2f), u * .05f)
            if (look.light != null) curve(base + Offset(-u * .03f, -u * .18f), base + Offset(-u * .13f, -u * .03f), base + Offset(-u * .12f, -u * .17f), u * .018f, under)
        }
        DogTail.PLUME -> {
            curve(base + Offset(-u * .04f, -u * .19f), base + Offset(-u * .16f, -u * .02f), base + Offset(-u * .15f, -u * .19f), u * .05f)
            for (i in 0..4) {
                val k = i / 4f
                val p = Offset(base.x - u * (.06f + .08f * sin(k * PI).toFloat()), base.y - u * .19f * k)
                drawCircle(lerp(c, under, .5f), u * .026f * (1f - k * .3f), p + Offset(-u * .025f, u * .01f))
            }
        }
        DogTail.CURL -> {
            val center = base + Offset(u * .03f, -u * .1f)
            drawCircle(line, u * .062f + lw, center, style = Stroke(u * .055f + 2 * lw))
            drawCircle(c, u * .062f, center, style = Stroke(u * .055f))
            drawArc(under, 120f, 160f, false, Offset(center.x - u * .062f, center.y - u * .062f), Size(u * .124f, u * .124f), style = Stroke(u * .02f, cap = StrokeCap.Round))
        }
        DogTail.STUB -> {
            drawCircle(line, u * .034f + lw, base)
            drawCircle(c, u * .034f, base)
        }
    }
}

/** 頭：耳朵、臉上的花紋、眼睛、嘴巴（[c] 是頭的中心，[r] 是半徑） */
private fun DrawScope.head(look: DogLook, c: Offset, r: Float, face: CatFace, prop: String?, happy: Boolean, blink: Float, line: Color, lw: Float) {
    val base = look.base
    val earC = look.earColor ?: lerp(base, Color.Black, .1f)
    val inner = Color(0xFFF2B9AE)
    val es = look.earSize
    // 立起來的耳朵在頭的後面
    when (look.ear) {
        DogEar.PRICK, DogEar.BAT, DogEar.FOLD -> for (side in listOf(-1f, 1f)) {
            val h = if (look.ear == DogEar.FOLD) .55f * es else es
            val spread = r * .25f * (es - 1f).coerceAtLeast(0f)
            val apex = Offset(c.x + side * (r * .56f + spread), c.y - r * (.48f + .62f * h))
            val outer = Offset(c.x + side * r * .92f, c.y - r * .22f)
            val innerP = Offset(c.x + side * r * .14f, c.y - r * .76f)
            val ear = Path().apply {
                moveTo(outer.x, outer.y)
                if (look.ear == DogEar.BAT) {
                    quadraticTo(apex.x + side * r * .35f, apex.y - r * .1f, apex.x, apex.y)
                    quadraticTo(apex.x - side * r * .3f, apex.y, innerP.x, innerP.y)
                } else {
                    lineTo(apex.x, apex.y)
                    lineTo(innerP.x, innerP.y)
                }
                close()
            }
            drawPath(ear, line, style = Stroke(lw * 2, join = StrokeJoin.Round))
            drawPath(ear, earC)
            val pink = Path().apply {
                moveTo(lerp(outer, innerP, .25f).x, lerp(outer, innerP, .25f).y + r * .05f)
                lineTo(lerp(apex, c, .18f).x, lerp(apex, c, .18f).y)
                lineTo(lerp(outer, innerP, .78f).x, lerp(outer, innerP, .78f).y + r * .05f)
                close()
            }
            if (look.ear != DogEar.FOLD) drawPath(pink, if (look.base.luminanceLike() < .25f) Color(0xFF8E6A6A) else inner)
        }
        DogEar.FLOP -> Unit
    }
    // 頭
    fur(c, r, r * .92f, base, look.fluff * .8f, look.curly, line, lw)
    if (look.curly) fur(Offset(c.x, c.y - r * .78f), r * .45f, r * .32f, base, .9f, true, line, lw)

    val muzzleLen = look.muzzle
    val mCy = c.y + r * (.34f + .1f * (muzzleLen - 1f))
    val mRx = r * .4f * (.82f + .18f * muzzleLen)
    val mRy = r * .27f * (.72f + .4f * muzzleLen)
    val white = look.light ?: lerp(base, Color.White, .14f)
    var muzzleColor = if (look.mask == DogMask.NONE && look.light == null) lerp(base, Color.White, .12f) else white
    if (look.mask == DogMask.NONE && look.light != null) muzzleColor = lerp(base, look.light, .7f)

    // 花紋
    when (look.mask) {
        DogMask.URAJIRO, DogMask.CORGI -> {
            for (side in listOf(-1f, 1f)) drawOval(white, Offset(c.x + side * r * .4f - r * .36f, c.y + r * .02f), Size(r * .72f, r * .6f))
            for (side in listOf(-1f, 1f)) drawCircle(white, r * .075f, Offset(c.x + side * r * .3f, c.y - r * .32f))
            if (look.mask == DogMask.CORGI) drawRoundRect(white, Offset(c.x - r * .09f, c.y - r * .75f), Size(r * .18f, r * .9f), CornerRadius(r * .09f))
        }
        DogMask.HUSKY -> {
            drawOval(white, Offset(c.x - r * .8f, c.y - r * .1f), Size(r * 1.6f, r * 1f))
            drawRoundRect(white, Offset(c.x - r * .07f, c.y - r * .7f), Size(r * .14f, r * .8f), CornerRadius(r * .07f))
            for (side in listOf(-1f, 1f)) drawOval(white, Offset(c.x + side * r * .34f - r * .12f, c.y - r * .38f), Size(r * .24f, r * .14f))
        }
        DogMask.BLAZE, DogMask.BEAGLE -> {
            val stripe = Path().apply {
                moveTo(c.x - r * .07f, c.y - r * .9f)
                lineTo(c.x + r * .07f, c.y - r * .9f)
                lineTo(c.x + r * .22f, c.y + r * .1f)
                lineTo(c.x - r * .22f, c.y + r * .1f)
                close()
            }
            drawPath(stripe, white)
        }
        DogMask.DARK_MUZZLE -> muzzleColor = lerp(base, Color(0xFF3A2A24), .55f)
        DogMask.BEARD, DogMask.NONE -> Unit
    }
    // 嘴巴那一塊
    drawOval(muzzleColor, Offset(c.x - mRx, mCy - mRy), Size(2 * mRx, 2 * mRy))
    if (look.mask == DogMask.BEARD) {
        drawOval(white, Offset(c.x - mRx * 1.05f, mCy - mRy * .2f), Size(mRx * 2.1f, mRy * 1.9f))
    }
    // 臉頰
    for (side in listOf(-1f, 1f)) drawOval(Color(0x55FF8FA3), Offset(c.x + side * r * .58f - r * .14f, c.y + r * .2f), Size(r * .28f, r * .16f))

    // 眼睛
    val ink = Color(0xFF2B1E1C)
    val ey = c.y - r * .06f
    val closure = (1f - abs(blink - .72f) / .025f).coerceIn(0f, 1f)
    val eyeR = r * .11f
    for (side in listOf(-1f, 1f)) {
        val e = Offset(c.x + side * r * .34f, ey)
        when {
            face == CatFace.SLEEPING || face == CatFace.PURRING || prop == "pet" ->
                drawArc(ink, 20f, 140f, false, Offset(e.x - eyeR, e.y - eyeR * .9f), Size(eyeR * 2, eyeR * 1.4f), style = Stroke(lw * 1.6f, cap = StrokeCap.Round))
            face == CatFace.HAPPY || face == CatFace.PLAYING ->
                drawArc(ink, 200f, 140f, false, Offset(e.x - eyeR, e.y - eyeR * .3f), Size(eyeR * 2, eyeR * 1.4f), style = Stroke(lw * 1.6f, cap = StrokeCap.Round))
            closure > .5f ->
                drawLine(ink, Offset(e.x - eyeR, e.y), Offset(e.x + eyeR, e.y), lw * 1.5f, StrokeCap.Round)
            else -> {
                if (base.luminanceLike() < .25f) drawCircle(lerp(base, Color.White, .3f), eyeR * 1.4f, e)
                if (look.blueEyes) {
                    drawCircle(Color(0xFF7DBDEB), eyeR, e)
                    drawCircle(ink, eyeR * .55f, e)
                } else {
                    drawCircle(ink, eyeR, e)
                }
                drawCircle(Color.White, eyeR * .36f, Offset(e.x - eyeR * .32f, e.y - eyeR * .35f))
                if (face == CatFace.SAD || face == CatFace.HUNGRY) drawCircle(Color.White.copy(alpha = .8f), eyeR * .2f, Offset(e.x + eyeR * .3f, e.y + eyeR * .3f))
            }
        }
        // 眉毛：難過、餓的時候八字眉；雪納瑞是濃眉
        if (look.mask == DogMask.BEARD) {
            drawLine(white, Offset(e.x - side * eyeR * 1.2f, e.y - eyeR * 1.9f), Offset(e.x + side * eyeR * 1.1f, e.y - eyeR * 1.5f), lw * 3.2f, StrokeCap.Round)
        } else if (face == CatFace.SAD || face == CatFace.HUNGRY) {
            drawLine(lerp(base, ink, .6f), Offset(e.x - side * eyeR * 1.1f, e.y - eyeR * 2.1f), Offset(e.x + side * eyeR * .9f, e.y - eyeR * 1.5f), lw * 1.2f, StrokeCap.Round)
        }
    }

    // 鼻子、嘴巴、舌頭
    val nose = Offset(c.x, mCy - mRy * .45f)
    val nw = r * .26f * (.85f + .15f * muzzleLen)
    val nosePath = Path().apply {
        moveTo(nose.x - nw / 2, nose.y - nw * .25f)
        quadraticTo(nose.x, nose.y - nw * .45f, nose.x + nw / 2, nose.y - nw * .25f)
        quadraticTo(nose.x + nw * .3f, nose.y + nw * .4f, nose.x, nose.y + nw * .42f)
        quadraticTo(nose.x - nw * .3f, nose.y + nw * .4f, nose.x - nw / 2, nose.y - nw * .25f)
        close()
    }
    drawPath(nosePath, look.nose)
    drawOval(Color.White.copy(alpha = .6f), Offset(nose.x - nw * .25f, nose.y - nw * .28f), Size(nw * .24f, nw * .12f))
    val mouthY = nose.y + nw * .42f
    drawLine(ink, Offset(nose.x, nose.y + nw * .4f), Offset(nose.x, mouthY + r * .05f), lw, StrokeCap.Round)
    val mw = r * .16f
    val eating = prop in PROP_FOODS
    if (happy || eating) {
        // 開心：張嘴吐舌頭
        drawArc(Color(0xFF7A3B3B), 0f, 180f, true, Offset(nose.x - mw, mouthY - mw * .3f), Size(mw * 2, mw * 1.6f))
        drawOval(Color(0xFFF58FA0), Offset(nose.x - mw * .55f, mouthY + mw * .2f), Size(mw * 1.1f, mw * (if (eating) .9f else 1.3f)))
    } else {
        for (side in listOf(-1f, 1f)) {
            drawArc(ink, 0f, 180f, false, Offset(nose.x + (if (side < 0) -mw else 0f), mouthY - mw * .5f), Size(mw, mw), style = Stroke(lw, cap = StrokeCap.Round))
        }
    }

    // 垂下來的耳朵在臉的兩邊（在頭的前面）
    if (look.ear == DogEar.FLOP) for (side in listOf(-1f, 1f)) {
        val ec = Offset(c.x + side * r * .86f, c.y + r * (.05f + .12f * (es - 1f)))
        rotate(side * -14f, Offset(ec.x, ec.y - r * .45f)) {
            fur(ec, r * .26f * (.9f + .1f * es), r * .52f * es, earC, look.fluff, look.curly, line, lw)
        }
    }
    if (look.ear == DogEar.FOLD) for (side in listOf(-1f, 1f)) {
        // 半立的耳朵：耳尖往前折
        val top = Offset(c.x + side * r * .58f, c.y - r * .86f)
        val flap = Path().apply {
            moveTo(top.x - side * r * .22f, top.y + r * .02f)
            lineTo(top.x + side * r * .3f, top.y + r * .1f)
            lineTo(top.x + side * r * .06f, top.y + r * .4f)
            close()
        }
        drawPath(flap, line, style = Stroke(lw * 2, join = StrokeJoin.Round))
        drawPath(flap, lerp(earC, Color.Black, .08f))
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
