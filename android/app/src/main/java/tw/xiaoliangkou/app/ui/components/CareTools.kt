package tw.xiaoliangkou.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import tw.xiaoliangkou.app.R
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
internal fun rememberCareTool(prop: String?): ImageBitmap? = when (prop) {
    "pet" -> ImageBitmap.imageResource(R.drawable.petting_hand)
    "brush", "ball", "frisbee", "yarn", "kibble", "fish", "jerky" -> ImageBitmap.imageResource(careDrawable(prop))
    else -> null
}

private fun DrawScope.illustration(image: ImageBitmap, at: Offset, width: Float, angle: Float = 0f, opacity: Float = 1f) {
    val height = width * image.height / image.width
    rotate(angle, at) {
        drawImage(image, dstOffset = IntOffset((at.x - width / 2).roundToInt(), (at.y - height / 2).roundToInt()),
            dstSize = IntSize(width.roundToInt().coerceAtLeast(1), height.roundToInt().coerceAtLeast(1)),
            filterQuality = FilterQuality.High, alpha = opacity.coerceIn(0f, 1f))
    }
}

internal fun DrawScope.pettingHand(image: ImageBitmap, tip: Offset, width: Float, stroke: Float, touch: Float) {
    val height = width * image.height / image.width
    rotate(-5f + stroke * 9f, tip) {
        illustration(image, tip + Offset(.44f * width, -.44f * height), width, opacity = touch)
    }
}

internal fun DrawScope.groomingBrush(image: ImageBitmap, at: Offset, width: Float, stroke: Float) {
    illustration(image, at + Offset(width * .03f, -width * .26f), width, angle = 151f + 17f * stroke)
}

internal fun DrawScope.serveFood(prop: String, tool: ImageBitmap?, at: Offset, radius: Float, jaw: Float) {
    if (tool == null) {
        bowl(prop, at, radius, jaw)
        return
    }
    val width = radius * when (prop) {
        "kibble" -> 1.18f
        "jerky" -> .9f
        else -> 1.06f
    }
    val height = width * tool.height / tool.width
    drawOval(Color(0x24603C23), at - Offset(width * .56f, .053f * width), Size(width * 1.12f, .112f * width))
    illustration(tool, at - Offset(0f, .46f * height), width)
}

internal fun DrawScope.rollingYarn(image: ImageBitmap, at: Offset, radius: Float, turns: Float) {
    illustration(image, at, radius * 2f, angle = turns * 360f)
}

/** A tennis ball rebounds off the floor. A disc glides in from the side.
 * Both are held by the jaw from the apex until the dog has landed. */
internal fun fetchPosition(ball: Boolean, mouth: Offset, unit: Float, floor: Float, t: Float): Offset {
    val grip = mouth + if (ball) Offset(.024f, .015f) * unit else Offset(.079f, .014f) * unit
    if (t < CATCH) {
        val arriving = (t / CATCH).coerceIn(0f, 1f)
        val x = grip.x + (1f - arriving * arriving) * unit * .50f
        if (!ball) {
            val height = (floor - grip.y) * arriving + unit * (.51f * (1f - arriving) + .12f * sin(PI * arriving).toFloat())
            return Offset(x, floor - height)
        }
        val bounce = .188f
        val height = if (t < bounce) {
            .066f * unit + .46f * unit * (1 - (t/bounce) * (t/bounce))
        } else {
            val progress = ((t - bounce) / (CATCH - bounce)).coerceIn(0f, 1f)
            val remaining = (1f - progress) * (1f - progress)
            .066f * unit * remaining + (floor - grip.y) * (1f - remaining)
        }
        return Offset(x, floor - height)
    }
    if (t < .76f) return grip
    val drop = ((t - .76f) / .127f).coerceIn(0f, 1f)
    val rest = floor - unit * (if (ball) .064f else .026f)
    val rebound = if (ball) (.067f * unit * sin(((t - .887f) / .09f).coerceIn(0f, 1f) * PI).toFloat()) else 0f
    return Offset(grip.x + (t - .76f) * .38f * unit, grip.y + drop * drop * (rest - grip.y) - rebound)
}

internal fun DrawScope.fetchToy(tool: ImageBitmap, ball: Boolean, mouth: Offset, unit: Float, floor: Float, time: Float) {
    val pos = fetchPosition(ball, mouth, unit, floor, time)
    val width = unit * if (ball) .131f else .224f
    val shadow = (1f - (floor - pos.y) / unit).coerceIn(.18f, 1f)
    drawOval(Color(0xFF674632).copy(alpha = .17f * shadow), Offset(pos.x - width * .48f, floor - width * .05f),
        Size(width * .96f, width * .13f))
    val turns = if (time < CATCH) time * -850f else (time - .76f).coerceAtLeast(0f) * 510f - CATCH * 850f
    val angle = if (ball) turns else 23f + 8f * sin(time * 5 * PI).toFloat()
    illustration(tool, pos, width, angle)
}
