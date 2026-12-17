package tw.xiaoliangkou.app.ui.components

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Motion is expressed in units of the animal's drawing area, independent of screen size. */
internal enum class DogMotion(val description: String) {
    REST("站著看你"), SLEEP("睡著了"), MEAL("低頭吃飯"), PET("靠過來蹭蹭"), BATH("甩甩身上的水"),
    BRUSH("順著梳子抬頭"), BALL("追著球跑"), FRISBEE("跳起來接飛盤"), WALK("開心地散步"),
    LISTEN("歪著頭看你"), BOW("伸前腳邀你一起玩"), SNIFF("好奇地聞一聞");

    val fetch get() = this == BALL || this == FRISBEE

    companion object {
        fun forProp(prop: String?, face: CatFace) = when (prop) {
            "kibble", "can", "jerky" -> MEAL
            "ball" -> BALL
            "frisbee" -> FRISBEE
            "walk" -> WALK
            "bath" -> BATH
            "pet" -> PET
            "brush" -> BRUSH
            else -> if (face == CatFace.SLEEPING) SLEEP else REST
        }
    }
}

internal data class DogAction(val motion: DogMotion, val prop: String?, val sequence: Int)

/**
 * From rest the forepaws lift first, then the back feet leave the ground.
 * The horizontal displacement and height use the same clock as the toy.
 */
internal const val PUSH_OFF = .32f
internal const val CATCH = .435f
internal const val LAND = 2f * CATCH - PUSH_OFF

internal data class DogPose(
    val x: Float = 0f,
    val lift: Float = 0f,
    val crouch: Float = 0f,
    val reach: Float = 0f,
    val extend: Float = 0f,
    val headAngle: Float = 0f,
    val headDip: Float = 0f,
    val ears: Float = 0f,
    val squint: Float = 0f,
    val shake: Float = 0f,
    val gait: Float = 0f,
    val stride: Float = 0f,
    val stroke: Float = 0f,
    val jaw: Float = 0f,
)

private const val TAU = 2f * PI.toFloat()
private fun Float.ease(start: Float, end: Float): Float {
    val x = ((this - start) / (end - start)).coerceIn(0f, 1f)
    return x * x * (3f - 2f * x)
}
private fun Float.during(a: Float, b: Float, c: Float, d: Float) = ease(a, b) * (1f - ease(c, d))

internal fun DogMotion.pose(time: Float, amount: Float = 1f, startX: Float = 0f): DogPose {
    val t = time.coerceIn(0f, 1f)
    val contact = t.during(.05f, .17f, .81f, .98f) * amount
    return when (this) {
        DogMotion.REST -> DogPose(x = startX)
        DogMotion.SLEEP -> DogPose(x = startX, reach = t * amount, squint = t * amount)
        DogMotion.BALL, DogMotion.FRISBEE -> {
            val flight = ((t - PUSH_OFF) / (LAND - PUSH_OFF)).coerceIn(0f, 1f)
            val height = 4f * flight * (1f - flight)
            val prepare = t.during(.10f, .205f, .22f, PUSH_OFF)
            val impact = t.during(LAND - .015f, LAND + .05f, LAND + .055f, LAND + .16f)
            val reach = t.during(.22f, PUSH_OFF, LAND, .64f)
            val drive = t.during(.025f, .105f, .18f, .235f)
            // One shuffle back before launch gives even repeated throws a fixed landing area.
            val start = startX - (.105f + startX) * t.ease(.015f, .225f)
            val travel = start + (.104f - start) * t.ease(.225f, LAND + .06f)
            DogPose(
                x = travel, lift = height * (if (this == DogMotion.BALL) .112f else .162f) * amount,
                reach = reach * amount, extend = t.during(.30f, .39f, .47f, .565f) * amount,
                crouch = (.085f * prepare + .074f * impact) * amount,
                headAngle = (-.18f * t.during(.04f, .24f, CATCH, LAND) + .14f * t.during(.55f, .68f, .81f, .97f)) * amount,
                headDip = (.021f * impact + .033f * t.during(.69f, .765f, .79f, .89f)) * amount,
                ears = (-.11f * height + .08f * impact) * amount,
                gait = t * 5, stride = drive * amount, jaw = t.during(.28f, .39f, CATCH, .485f) * amount,
            )
        }
        DogMotion.WALK -> {
            val steps = t.during(.02f, .16f, .84f, .98f) * amount
            val pace = t * 4f
            DogPose(x = startX + steps * (.065f * sin(TAU * (t - .4f))),
                gait = pace, stride = steps, crouch = .016f * (1f - cos(2 * TAU * pace)) * steps,
                headAngle = .066f * sin(TAU * pace) * steps, headDip = .025f * steps * sin(2 * TAU * pace),
                ears = -.022f * steps * cos(TAU * pace))
        }
        DogMotion.MEAL -> {
            val dipping = t.during(.01f, .305f, .73f, .988f) * amount
            val eating = t.during(.254f, .30f, .73f, .77f) * amount
            val chew = (1f - cos((t - .24f) * TAU * 6.6f)) * .5f * eating
            DogPose(x = startX, reach = dipping, jaw = chew,
                headDip = .024f * chew + .015f * eating,
                headAngle = .074f * chew, ears = .015f * chew, squint = .45f * eating)
        }
        DogMotion.PET -> {
            val stroke = (1f - cos(t * TAU * 2)) * .5f
            DogPose(x = startX, stroke = stroke, squint = .82f * contact,
                ears = .046f * stroke * contact, headAngle = (.19f * stroke - .07f) * contact,
                headDip = (-.048f + .026f * stroke) * contact)
        }
        DogMotion.BATH -> {
            val burst = (t.during(.16f,.22f,.38f,.47f) + t.during(.56f,.63f,.76f,.87f)) * amount
            DogPose(x = startX, shake = sin(12 * TAU * t) * burst,
                headAngle = .19f * sin(12 * TAU * t) * burst,
                crouch = .037f * burst, ears = .11f * sin(12 * TAU * t - 1.6f) * burst,
                squint = .88f * burst)
        }
        DogMotion.BRUSH -> {
            val sweep = .5f - .5f * cos(t * 3 * TAU)
            DogPose(x = startX, stroke = sweep, headDip = -.032f * sweep * contact,
                headAngle = -.13f * sweep * contact, squint = .64f * contact, ears = .022f * sweep * contact)
        }
        DogMotion.SNIFF -> {
            val smell = t.during(.29f, .38f, .62f, .71f) * amount
            val sniff = sin(5 * TAU * t) * smell
            DogPose(x = startX, reach = t.during(.04f, .34f, .65f, .965f) * amount,
                headAngle = -.14f * smell + .069f * sniff, headDip = -.038f * smell + .025f * sniff,
                ears = -.018f * sniff)
        }
        DogMotion.LISTEN -> DogPose(x = startX, headAngle = contact * (.17f - .28f * t.ease(.43f, .57f)),
            ears = -.055f * contact, headDip = -.026f * contact)
        DogMotion.BOW -> DogPose(x = startX, reach = t.during(.03f,.28f,.705f,.97f) * amount,
            headAngle = .08f * sin(2 * TAU * t) * contact, ears = -.045f * contact,
            headDip = .024f * contact * sin(2 * TAU * t))
    }
}
