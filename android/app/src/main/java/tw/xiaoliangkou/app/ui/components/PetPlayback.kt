package tw.xiaoliangkou.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import kotlin.math.roundToInt

internal data class PetAction(val motion: CatMotion, val prop: String?, val sequence: Int, val sleeping: Boolean)

/** Keep the displayed frame alive while a new request waits for the paws to land. */
internal class PetPlayback(val action: PetAction, initiallyAsleep: Boolean = false) {
    val progress = Animatable(if (initiallyAsleep) 1f else 0f)
    val strength = Animatable(1f)

    suspend fun run() {
        if (action.sleeping && progress.value < 1f) {
            progress.animateTo(1f, tween(650, easing = FastOutSlowInEasing))
        } else if (action.motion != CatMotion.REST) {
            progress.animateTo(1f, tween(MOTION_MS, easing = LinearEasing))
        }
    }

    suspend fun release() {
        if (progress.value <= 0f || (!action.sleeping && progress.value >= 1f)) return
        val duration = if (action.sleeping) 520 else 300
        strength.animateTo(0f, tween((duration * strength.value).roundToInt(), easing = FastOutSlowInEasing))
    }
}

internal fun CatPose.settled(amount: Float): CatPose {
    if (amount >= 1f) return this
    return copy(
        x = x * amount, lift = lift * amount, squash = squash * amount, tilt = tilt * amount,
        headX = headX * amount, headY = headY * amount, headRoll = headRoll * amount,
        tail = tail * amount, tailY = tailY * amount, paw = paw * amount, pawX = pawX * amount,
        lick = lick * amount, eyesClosed = eyesClosed * amount, jaw = jaw * amount,
        ears = ears * amount, drawingBlend = drawingBlend * amount,
        stride = stride * amount, kick = kick * amount, tap = tap * amount,
    )
}
