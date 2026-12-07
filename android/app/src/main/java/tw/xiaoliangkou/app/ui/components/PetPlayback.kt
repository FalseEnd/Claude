package tw.xiaoliangkou.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

internal data class PetAction(val motion: CatMotion, val prop: String?, val sequence: Int, val sleeping: Boolean)

/** Keep the displayed frame alive while a new request waits for the paws to land. */
internal class PetPlayback(val action: PetAction, initiallyAsleep: Boolean = false, private val startX: Float = 0f) {
    val progress = Animatable(if (initiallyAsleep) 1f else 0f)
    val strength = Animatable(1f)
    val anchorX get() = startX * action.motion.originWeight(progress.value)
    private val travels get() = action.motion == CatMotion.WAND || action.motion == CatMotion.LASER

    val plantedX get() = anchorX + if (travels) action.motion.pose(progress.value).x else 0f

    fun pose(): CatPose {
        val frame = action.motion.pose(progress.value)
        return frame.settled(strength.value, keepTravel = travels)
    }

    suspend fun run() {
        if (action.sleeping && progress.value < 1f) {
            progress.animateTo(1f, tween(650, easing = FastOutSlowInEasing))
        } else if (action.motion != CatMotion.REST) {
            progress.animateTo(1f, tween(MOTION_MS, easing = LinearEasing))
        }
    }

    suspend fun release() {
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
            strength.animateTo(0f, tween(240, easing = FastOutSlowInEasing))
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
        ears = ears * amount, drawingBlend = drawingBlend * amount,
        stride = stride * amount, kick = kick * amount, tap = tap * amount,
    )
}
