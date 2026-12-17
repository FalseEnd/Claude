package tw.xiaoliangkou.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.first

/** One horizontal gesture, however many input samples, is one care request. */
internal class FurStroke {
    private var position by mutableFloatStateOf(.5f)
    var pressed by mutableStateOf(false)
        private set
    val pressure = Animatable(0f)

    fun start(x: Float) {
        pressed = true
        move(x)
    }

    fun move(x: Float) {
        if (pressed) position = ((x - .27f) / .46f).coerceIn(0f, 1f)
    }

    fun end() { pressed = false }

    fun fraction(automatic: Float) = automatic + (position - automatic) * pressure.value
    val lean get() = (position - .5f) * pressure.value
}

@Composable
internal fun rememberFurStroke(): FurStroke {
    val stroke = remember { FurStroke() }
    LaunchedEffect(stroke.pressed) {
        if (stroke.pressed) stroke.pressure.animateTo(1f, tween(90))
        else stroke.pressure.animateTo(0f, tween(370))
    }
    return stroke
}

internal val LocalFurStroke = staticCompositionLocalOf<FurStroke?> { null }

/** Reach for a moving finger immediately, hold contact, then ease back into the animation. */
internal suspend fun Animatable<Float, AnimationVector1D>.playMotion(stroke: FurStroke?) {
    if (stroke != null && stroke.pressed) {
        animateTo(.26f, tween(230))
        snapshotFlow { stroke.pressed }.first { !it }
        animateTo(1f, tween(1850, easing = LinearEasing))
    } else {
        animateTo(1f, tween(MOTION_MS, easing = LinearEasing))
    }
}
