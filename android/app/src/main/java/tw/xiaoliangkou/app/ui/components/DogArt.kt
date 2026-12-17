package tw.xiaoliangkou.app.ui.components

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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.delay
import tw.xiaoliangkou.app.core.Pet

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

/** Play a single ordered sequence, including the wind-down of an interrupted action. */
@Composable
fun PetDog(
    coat: String, coat2: String?, stage: Int, face: CatFace, modifier: Modifier = Modifier, prop: String? = null, bounce: Int = 0,
    animated: Boolean = true, autonomous: Boolean = false, onActionFinished: (Int) -> Unit = {},
) {
    val resources = LocalContext.current.resources
    val look = remember(coat, coat2) { dogLook(coat, coat2) }
    val label = Pet.breedLabel(coat, coat2)
    val standing = remember(resources, coat, coat2) { PaintedDog(resources, coat, coat2, look, DogPainting.STAND) }
    val asleep = face == CatFace.SLEEPING && prop == null
    if (!animated) {
        val sleeper = if (asleep) remember(resources, coat, coat2) {
            PaintedDog(resources, coat, coat2, look, DogPainting.SLEEP)
        } else null
        val frames = listOfNotNull(standing, sleeper)
        Canvas(modifier.semantics { contentDescription = "$label，${face.dogText()}" }) {
            drawDog(frames, stage, face, DogPose(reach = if (asleep) 1f else 0f), null,
                time = 0f, strength = 1f, breathe = .25f, wag = 0f, blink = 0f, tool = null, stroke = null)
        }
        return
    }
    LaunchedEffect(standing, autonomous) {
        if (autonomous) {
            delay(250)
            standing.warm(resources)
        }
    }
    var idle by remember(coat, coat2, prop, bounce, face, autonomous) { mutableStateOf(DogMotion.REST) }
    var nextIdle by remember(coat, coat2) { mutableStateOf(DogMotion.LISTEN) }
    LaunchedEffect(coat, coat2, prop, bounce, face, autonomous, idle) {
        if (autonomous && prop == null && !asleep && idle == DogMotion.REST) {
            delay(Random.nextLong(4800, 9000))
            idle = nextIdle
            nextIdle = when (nextIdle) {
                DogMotion.LISTEN -> DogMotion.BOW
                DogMotion.BOW -> DogMotion.SNIFF
                else -> DogMotion.LISTEN
            }
        }
    }
    val motion = if (idle != DogMotion.REST && prop == null && !asleep) idle else DogMotion.forProp(prop, face)
    val request = DogAction(motion, prop, bounce)
    val stroke = LocalFurStroke.current
    val playing = rememberPerformance<DogAction, DogPlayback>(
        identity = coat to coat2, request = request,
        create = { next, previous ->
            DogPlayback(next, previous?.pose()?.x ?: 0f, initiallyAsleep = previous == null && next.motion == DogMotion.SLEEP, stroke = stroke)
        },
    ) { finished ->
        if (finished.prop != null) onActionFinished(finished.sequence)
        else if (finished.motion != DogMotion.REST) idle = DogMotion.REST
    }
    val action = playing.action
    TrackReaction(action.prop, action.sequence, playing.progress.asState())
    val frames = remember(standing, action.motion) {
        val poses = when (action.motion) {
            DogMotion.SLEEP -> listOf(DogPainting.SLEEP)
            DogMotion.SNIFF, DogMotion.MEAL -> listOf(DogPainting.EXTEND, DogPainting.MEAL)
            DogMotion.BOW -> listOf(DogPainting.BOW)
            DogMotion.BALL, DogMotion.FRISBEE -> listOf(DogPainting.BOUND, DogPainting.LEAP)
            else -> emptyList()
        }
        listOf(standing) + poses.map { PaintedDog(resources, coat, coat2, look, it) }
    }
    val tool = rememberCareTool(action.prop)
    val transition = rememberInfiniteTransition(label = "dog")
    val breathe by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(2800, easing = LinearEasing)), label = "breath")
    val wag by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(1700, easing = LinearEasing)), label = "tail")
    val blink by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(5300, easing = LinearEasing)), label = "blink")
    val description = if (motion == DogMotion.REST) face.dogText() else motion.description
    val currentFace = when {
        action.motion == DogMotion.SLEEP -> CatFace.SLEEPING
        action.prop != null -> catFaceFor(action.prop) ?: CatFace.OK
        request != action -> CatFace.OK
        else -> face
    }
    Canvas(modifier.semantics { contentDescription = "$label，$description" }) {
        clipRect(top = -size.height * .20f, bottom = size.height * 1.10f) {
            drawDog(frames, stage, currentFace, playing.pose(), action.prop, playing.progress.value,
                playing.strength.value, breathe, wag, blink, tool, stroke)
        }
    }
}

private fun CatFace.dogText() = when (this) {
    CatFace.OK -> "站著看你"
    CatFace.PURRING -> "舒服地瞇起眼睛"
    else -> description()
}

private fun DrawScope.drawDog(
    frames: List<PaintedDog>, stage: Int, face: CatFace, frame: DogPose,
    prop: String?, time: Float, strength: Float, breathe: Float, wag: Float, blink: Float,
    tool: ImageBitmap?, stroke: FurStroke?,
) {
    val st = stage.coerceIn(0, 4)
    val unit = minOf(size.width, size.height) * STAGE_SCALE[st]
    val center = size.width / 2 + frame.x * unit
    val floor = size.height * .93f
    val breath = sin(breathe * 2 * PI).toFloat()
    val excited = if (face == CatFace.HAPPY) 1f else if (prop != null) sin(time * PI).toFloat() * strength else 0f
    val phase = sin(wag * 2 * PI).toFloat() * .46f + sin(wag * 8 * PI).toFloat() * excited * .91f
    val standing = frames.first()
    val sleeping = frames.last().pose == DogPainting.SLEEP
    val close = (1f - abs(blink - .72f) / .026f).coerceAtLeast(0f)

    val distance = if (frames.last().pose == DogPainting.LEAP) frame.reach + frame.extend
        else frame.reach * frames.lastIndex
    val index = distance.toInt().coerceIn(0, frames.lastIndex)
    val from = frames[index]
    val to = frames.getOrNull(index + 1)
    val fraction = distance - index
    val swap = fraction >= .5f && to != null
    val dog = if (swap) checkNotNull(to) else from
    val other = if (swap) from else to
    val contact = (1f - frame.lift * 2f).coerceIn(.55f, 1f)
    val span = unit * .74f * contact
    drawOval(Color(0x3070432A).copy(alpha = .19f * contact),
        Offset(center - span / 2, floor - unit * .033f), Size(span, unit * .055f))
    dog.draw(this, center, floor - unit * frame.lift, unit * (1f - frame.extend * .046f),
        other, if (swap) 1f - fraction else fraction, frame, breath, phase, close, face == CatFace.SAD)
    val head = dog.head()
    val hr = minOf(standing.displayWidth(unit) * .207f, standing.displayHeight(unit) * .34f)
    val visibility = 1f - distance.coerceIn(0f, 1f)
    withOpacity(visibility) {
        accessories(dog.neck(), hr, st, below = true)
        accessories(head, hr, st, below = false)
    }
    if (face == CatFace.DIRTY) {
        dirt(Offset(center, floor - standing.displayHeight(unit) * .57f), unit * .56f, unit * .31f, hr)
    }
    if (prop != null) withOpacity(minOf(time / .085f, (1f - time) / .09f, 1f) * strength) {
        when (prop) {
            "can", "kibble", "jerky" -> {
                val dish = Offset(center + frames.last().dishX(unit), floor + .026f * unit)
                serveFood(prop, tool, dish, unit * .161f, frame.jaw)
            }
            "ball", "frisbee" -> if (tool != null) fetchToy(tool, prop == "ball", dog.mouth(), unit, floor, time)
            "walk" -> {
                val collar = dog.neck()
                val hand = Offset(size.width * .01f, size.height * .04f)
                val sag = (.19f + .047f * sin(time * 8f * PI).toFloat()) * unit
                val leash = Path().apply {
                    moveTo(collar.x, collar.y)
                    quadraticTo((collar.x + hand.x) * .5f, (collar.y + hand.y) * .5f + sag, hand.x, hand.y)
                }
                drawPath(leash, Color(0xFF4B94A7), style = Stroke(unit * .021f, cap = StrokeCap.Round))
                drawPath(leash, Color(0xFF9FDEE4), style = Stroke(unit * .006f, cap = StrokeCap.Round))
                drawCircle(Color(0xFFE8BA64), unit * .016f, collar)
            }
            "pet" -> if (tool != null) {
                val sweep = stroke?.fraction(frame.stroke) ?: frame.stroke
                val touch = minOf(time / .11f, (1f - time) / .13f).coerceIn(0f, 1f)
                val tip = head + Offset(hr * (-.78f + .78f * sweep), hr * (-.44f + .17f * sweep - .65f * (1f - touch)))
                pettingHand(tool, tip, hr * 2.36f, sweep, touch)
            }
            "bath" -> bubbles(head, hr, time, floor)
            "brush" -> if (tool != null) {
                val back = Offset(center + unit * (.112f - .26f * frame.stroke), floor - standing.displayHeight(unit) * .60f)
                groomingBrush(tool, back, unit * .169f, frame.stroke)
            }
        }
    }
    if (sleeping) {
        withOpacity(frame.reach) { zzz(head + Offset(hr * .55f, -hr * .83f), hr * 1.2f, breathe) }
    } else if (face != CatFace.OK && prop == null) {
        moodIllustration(face, Offset((head.x + hr * 1.25f).coerceAtMost(size.width - unit * .09f), head.y - hr * 1.05f),
            unit * .075f, breathe)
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
