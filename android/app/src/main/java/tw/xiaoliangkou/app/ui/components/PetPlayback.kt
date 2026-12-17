package tw.xiaoliangkou.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import kotlin.math.roundToInt
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

internal interface Performance<A> {
    val action: A
    suspend fun run()
    suspend fun release()
}

/**
 * One animal is on stage throughout. Incoming taps can replace a queued request,
 * but cannot cancel a landing, re-start a wake-up, or finish an obsolete action.
 */
@Composable
internal fun <A, P : Performance<A>> rememberPerformance(
    identity: Any, request: A, create: (A, P?) -> P, onFinish: (A) -> Unit,
): P {
    val latest by rememberUpdatedState(request)
    val finish by rememberUpdatedState(onFinish)
    var playing by remember(identity) { mutableStateOf(create(request, null)) }
    LaunchedEffect(identity) {
        while (true) {
            val current = playing
            coroutineScope {
                val animation = launch {
                    current.run()
                    if (current.action == latest) finish(current.action)
                }
                snapshotFlow { latest }.first { it != current.action }
                animation.cancelAndJoin()
            }
            current.release()
            playing = create(latest, current)
        }
    }
    return playing
}

/** Speech follows actual playback, including a wake-up or landing queued in front of a new action. */
internal data class CareCue(val prompt: String, val at: Float)

private val mealCue = CareCue("聞起來好香…", .31f)
private val careCues: Map<String?, CareCue> = mapOf(
    "kibble" to mealCue, "can" to mealCue, "fish" to mealCue, "jerky" to mealCue,
    "wand" to CareCue("盯緊羽毛囉…", .36f),
    "yarn" to CareCue("看我的！", .43f),
    "laser" to CareCue("看到紅點了！", .48f),
    "ball" to CareCue("丟給我！", CATCH),
    "frisbee" to CareCue("這邊，這邊！", CATCH),
    "bath" to CareCue("好多泡泡！", .42f),
    "brush" to CareCue("這裡也幫我梳梳～", .37f),
)

internal class CareCues {
    private var reached by mutableIntStateOf(-1)
    fun prompt(prop: String?, sequence: Int): String? =
        if (sequence == reached) null else careCues[prop]?.prompt

    suspend fun follow(prop: String?, sequence: Int, progress: State<Float>) {
        val cue = careCues[prop] ?: return
        snapshotFlow { progress.value }.first { it >= cue.at }
        reached = sequence
    }
}

internal val LocalCareCues = staticCompositionLocalOf<CareCues?> { null }

@Composable
internal fun TrackReaction(prop: String?, sequence: Int, progress: State<Float>) {
    val cues = LocalCareCues.current ?: return
    LaunchedEffect(cues, progress, sequence, prop) { cues.follow(prop, sequence, progress) }
}

internal data class PetAction(val motion: CatMotion, val prop: String?, val sequence: Int, val sleeping: Boolean)

/** Keep the displayed frame alive while a new request waits for the paws to land. */
internal class PetPlayback(
    override val action: PetAction, initiallyAsleep: Boolean = false, private val startX: Float = 0f,
    private val stroke: FurStroke? = null,
) : Performance<PetAction> {
    val progress = Animatable(if (initiallyAsleep) 1f else 0f)
    val strength = Animatable(1f)
    val anchorX get() = startX * action.motion.originWeight(progress.value)
    private val travels get() = action.motion == CatMotion.WAND || action.motion == CatMotion.LASER

    val plantedX get() = anchorX + if (travels) action.motion.pose(progress.value).x else 0f

    fun pose(): CatPose {
        val frame = action.motion.pose(progress.value)
        val lean = if (action.prop == "pet") stroke?.lean ?: 0f else 0f
        val response = if (lean == 0f) frame else frame.copy(
            headX = frame.headX + lean * .069f, headRoll = frame.headRoll + lean * .21f)
        return response.settled(strength.value, keepTravel = travels)
    }

    override suspend fun run() {
        if (action.sleeping && progress.value < 1f) {
            progress.animateTo(1f, tween(650, easing = FastOutSlowInEasing))
        } else if (action.motion != CatMotion.REST) {
            progress.playMotion(if (action.prop == "pet") stroke else null)
        }
    }

    override suspend fun release() {
        val time = progress.value
        if (time <= 0f || (!action.sleeping && time >= 1f)) return
        if (action.sleeping) {
            strength.animateTo(0f, tween((480 * time).roundToInt(), easing = FastOutSlowInEasing))
            return
        }

        // Keep the original flight speed and direction until the feet touch the ground.
        val landing = action.motion.releaseTime(time, coast = 0f)
        if (landing > time) {
            progress.animateTo(landing, tween(((landing - time) * MOTION_MS).roundToInt(), easing = LinearEasing))
        }
        // Follow through briefly while the shoulders and paws relax. Holding the old frame
        // here would make a moving cat visibly stop before the next gesture starts.
        val coastMs = 176
        val stop = action.motion.releaseTime(landing, coastMs / (2f * MOTION_MS))
        coroutineScope {
            if (stop > landing) launch {
                progress.animateTo(stop, tween(((stop - landing) * 2 * MOTION_MS).roundToInt(),
                    easing = Easing { t -> t * (2f - t) }))
            }
            val settleMs = 240 + (170 * pose().drawingBlend).roundToInt()
            strength.animateTo(0f, tween(settleMs, easing = FastOutSlowInEasing))
        }
    }
}

private fun CatPose.settled(amount: Float, keepTravel: Boolean): CatPose {
    if (amount >= 1f) return this
    return copy(
        x = if (keepTravel) x else x * amount, lift = lift * amount, squash = squash * amount, tilt = tilt * amount,
        headX = headX * amount, headY = headY * amount, headRoll = headRoll * amount,
        tail = tail * amount, tailY = tailY * amount, paw = paw * amount, pawX = pawX * amount,
        lick = lick * amount, eyesClosed = eyesClosed * amount, jaw = jaw * amount,
        ears = ears * amount, drawingBlend = drawingBlend * amount, extension = extension * amount,
        stride = stride * amount, kick = kick * amount, tap = tap * amount,
    )
}

internal class DogPlayback(
    override val action: DogAction,
    private val startX: Float = 0f,
    initiallyAsleep: Boolean = false,
    private val stroke: FurStroke? = null,
) : Performance<DogAction> {
    private val motion get() = action.motion
    val progress = Animatable(if (initiallyAsleep) 1f else 0f)
    val strength = Animatable(1f)
    fun pose(): DogPose {
        val frame = motion.pose(progress.value, strength.value, startX)
        val lean = if (action.prop == "pet") stroke?.lean ?: 0f else 0f
        return if (lean == 0f) frame else frame.copy(headAngle = frame.headAngle + lean * .27f * strength.value)
    }

    override suspend fun run() {
        when (motion) {
            DogMotion.REST -> Unit
            DogMotion.SLEEP -> if (progress.value < 1f) progress.animateTo(1f, tween(860, easing = FastOutSlowInEasing))
            else -> progress.playMotion(if (action.prop == "pet") stroke else null)
        }
    }

    override suspend fun release() {
        val time = progress.value
        if (time <= 0f || (time >= 1f && motion != DogMotion.SLEEP)) return
        if (motion.fetch && time in PUSH_OFF..LAND) {
            val planted = LAND + .055f
            progress.animateTo(planted, tween(((planted - time) * MOTION_MS).roundToInt(), easing = LinearEasing))
        }
        val duration = when {
            motion == DogMotion.SLEEP -> (660 * time).roundToInt()
            pose().reach > .25f -> 420
            else -> 225
        }
        strength.animateTo(0f, tween(duration, easing = FastOutSlowInEasing))
    }
}
