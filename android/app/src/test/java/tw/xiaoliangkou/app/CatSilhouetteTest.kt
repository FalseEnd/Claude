package tw.xiaoliangkou.app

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
        for (coat in Pet.coats.indices) {
            for (action in CatDrawing.entries.filter { it != CatDrawing.SITTING }) {
                val facings = if (action == CatDrawing.PLAYING) listOf(false, true) else listOf(false)
                for (right in facings) {
                    for ((source, target) in listOf(CatDrawing.SITTING to action, action to CatDrawing.SITTING)) {
                        val reversed = right && source == CatDrawing.PLAYING
                        val map = PoseMorph.between(resources, coat, source, target, right)
                        val geometry = vertices(reversed)
                        map.move(geometry, vertices(right && target == CatDrawing.PLAYING), .5f)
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
}
