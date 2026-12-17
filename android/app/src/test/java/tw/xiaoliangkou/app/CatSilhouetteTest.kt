package tw.xiaoliangkou.app

import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import tw.xiaoliangkou.app.core.Pet
import tw.xiaoliangkou.app.ui.components.CatDrawing
import tw.xiaoliangkou.app.ui.components.PoseMorph

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CatSilhouetteTest {
    private val grid = PoseMorph.GRID
    private val stride = PoseMorph.STRIDE

    private fun vertices(mirrored: Boolean) = FloatArray((grid + 1) * stride) { index ->
        val row = index / stride
        val col = (index % stride) / 2
        when {
            index % 2 == 1 -> row.toFloat() / grid
            mirrored -> 1f - col.toFloat() / grid
            else -> col.toFloat() / grid
        }
    }

    @Test fun coatMeshStaysOrderedOnBothSidesOfEachPoseChange() {
        val resources = RuntimeEnvironment.getApplication().resources
        val transitions = CatDrawing.entries.drop(1).map { CatDrawing.SITTING to it } + listOf(
            CatDrawing.LEANING to CatDrawing.LOW,
            CatDrawing.LOW to CatDrawing.EATING,
            CatDrawing.LOW to CatDrawing.CROUCHING,
            CatDrawing.CROUCHING to CatDrawing.PLAYING,
        )
        for (coat in Pet.coats.indices) {
            for ((from, to) in transitions) {
                val facings = if (from.directional || to.directional) listOf(false, true) else listOf(false)
                for (right in facings) {
                    for ((source, target) in listOf(Pair(from, to), Pair(to, from))) {
                        val reversed = right && source.directional
                        val map = PoseMorph.between(resources, coat, source, target, right)
                        val geometry = vertices(reversed)
                        map.move(geometry, vertices(right && target.directional), .5f)
                        // Every vertex row must stay ordered, so the face and body cannot fold
                        // over themselves halfway between two very different silhouettes.
                        for (row in 0..grid) for (col in 0..grid) {
                            val i = row * stride + col * 2
                            if (col < grid) {
                                val dx = geometry[i + 2] - geometry[i]
                                assertTrue("coat=$coat $source/$target x at ($col,$row)", if (reversed) dx < 0f else dx > 0f)
                            }
                            if (row < grid) assertTrue(geometry[i + stride + 1] > geometry[i + 1])
                        }
                    }
                }
            }
        }
    }

    @Test fun eyeLineDoesNotJumpOrShearWhenThePaintingChanges() {
        val resources = RuntimeEnvironment.getApplication().resources
        // Normalized landmarks on each master drawing. Other coats have slightly
        // different brow heights, but follow the same joint tracks.
        val eyes = mapOf(
            CatDrawing.LEANING to (.459f to .556f),
            CatDrawing.SITTING to (.453f to .363f), CatDrawing.LOW to (.471f to .741f),
            CatDrawing.CROUCHING to (.284f to .636f), CatDrawing.PLAYING to (.231f to .422f),
            CatDrawing.EATING to (.316f to .792f), CatDrawing.GROOMING to (.492f to .435f),
            CatDrawing.SLEEPING to (.351f to .713f),
        )
        val swaps = listOf(
            CatDrawing.SITTING to CatDrawing.LEANING, CatDrawing.LEANING to CatDrawing.LOW,
            CatDrawing.LOW to CatDrawing.CROUCHING,
            CatDrawing.CROUCHING to CatDrawing.PLAYING, CatDrawing.LOW to CatDrawing.EATING,
            CatDrawing.SITTING to CatDrawing.GROOMING, CatDrawing.SITTING to CatDrawing.SLEEPING,
        )
        for (coat in Pet.coats.indices) for ((from, to) in swaps) for (right in listOf(false, true)) {
            fun halfway(a: CatDrawing, b: CatDrawing): Pair<Float, Float> {
                val points = vertices(right && a.directional)
                PoseMorph.between(resources, coat, a, b, right)
                    .move(points, vertices(right && b.directional), .5f)
                val (x, y) = eyes.getValue(a)
                val col = (x * grid).toInt()
                val dx = x * grid - col
                fun at(axis: Int, v: Float): Float {
                    val row = (v * grid).toInt()
                    val dy = v * grid - row
                    fun value(i: Int) = points[i] * (1 - dx) + points[i + 2] * dx
                    val i = row * stride + col * 2 + axis
                    return value(i) * (1 - dy) + value(i + stride) * dy
                }
                val skew = abs(at(0, y - .04f) - at(0, y + .04f))
                assertTrue("coat=$coat $a/$b face shear $skew", skew < .016f)
                return at(0, y) to at(1, y)
            }
            val (x1, y1) = halfway(from, to)
            val (x2, y2) = halfway(to, from)
            assertTrue("coat=$coat $from/$to face position", abs(x1 - x2) < .035f && abs(y1 - y2) < .035f)
        }
    }
}
