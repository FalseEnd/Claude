package tw.xiaoliangkou.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import tw.xiaoliangkou.app.core.Pet
import tw.xiaoliangkou.app.ui.components.CatBitmaps
import tw.xiaoliangkou.app.ui.components.CatDrawing
import tw.xiaoliangkou.app.ui.components.DogPainting
import tw.xiaoliangkou.app.ui.components.DogPose
import tw.xiaoliangkou.app.ui.components.PaintedDog
import tw.xiaoliangkou.app.ui.components.dogLook

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class PetIllustrationTest {
    private val resources get() = RuntimeEnvironment.getApplication().resources

    @Test fun decodingTheNextPoseKeepsExistingCatsIntact() {
        val first = CatBitmaps.get(resources, CatDrawing.SITTING, 0)
        val copy = first.copy(Bitmap.Config.ARGB_8888, false)
        for (pose in CatDrawing.entries) {
            for (coat in Pet.coats.indices) {
                val bitmap = CatBitmaps.get(resources, pose, coat)
                assertEquals(320, bitmap.width)
                assertEquals(320, bitmap.height)
                assertPainted(bitmap, "$pose coat $coat")
            }
        }
        assertTrue("A cached cell must not alias the shared atlas", copy.sameAs(first))
        assertTrue(copy.sameAs(CatBitmaps.get(resources, CatDrawing.SITTING, 0)))
    }

    @Test fun everyDogPoseKeepsTheBreedOrderIncludingTheDoodle() {
        val names = Pet.dogBreeds.map { it.key } + "doodle"
        for (pose in DogPainting.entries) {
            val ids = resources.obtainTypedArray(pose.sprites)
            try {
                assertEquals(names.size, ids.length())
                for ((index, breed) in names.withIndex()) {
                    val id = ids.getResourceId(index, 0)
                    assertEquals("dog_${pose.name.lowercase()}_$breed", resources.getResourceEntryName(id))
                    val bitmap = BitmapFactory.decodeResource(resources, id)
                    assertPainted(bitmap, "$pose $breed")
                    bitmap.recycle()
                }
            } finally {
                ids.recycle()
            }
        }
    }

    @Test fun dogRemainsVisibleAfterApplyingTheCoatAndThePose() {
        // Test the actual mesh and its paint. A valid source bitmap alone cannot
        // catch a color filter that makes the dog invisible at draw time.
        val bitmap = Bitmap.createBitmap(160, 160, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap.asImageBitmap())
        val scope = CanvasDrawScope()
        val breeds = Pet.dogBreeds.map { it.key }
        for ((index, breed) in breeds.withIndex()) {
            val mixes = listOf(null, breeds[(index + 1) % breeds.size], "poodle")
            for (second in mixes.distinct()) for (pose in DogPainting.entries) {
                val dog = PaintedDog(resources, breed, second, dogLook(breed, second), pose)
                bitmap.eraseColor(0)
                scope.draw(Density(1f), LayoutDirection.Ltr, canvas, Size(160f, 160f)) {
                    dog.draw(this, 80f, 148f, 138f, null, 0f, DogPose(), 0f, 0f, 0f, false)
                }
                assertPainted(bitmap, "$breed, $second, $pose")
            }
        }
        bitmap.recycle()
    }

    private fun assertPainted(image: Bitmap, description: String) {
        val pixels = IntArray(image.width * image.height)
        image.getPixels(pixels, 0, image.width, 0, 0, image.width, image.height)
        val painted = pixels.count { it ushr 24 > 100 }
        assertTrue("Empty image or missing transparency in $description ($painted / ${pixels.size})", painted in pixels.size / 14..pixels.size * 9 / 10)
    }
}
