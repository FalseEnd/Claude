package tw.xiaoliangkou.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import tw.xiaoliangkou.app.ui.screens.StreetBuffer
import tw.xiaoliangkou.app.ui.screens.StreetView
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StreetBufferTest {
    @Test fun largeZoomHasBoundedBuffersAndPreservesProjectedPositions() {
        for (width in listOf(720, 1440, 3840)) {
            val v = StreetView(-47000f, -30000f, 32768f, width, width * 2, 3f, true)
            val buffer = v.buffered()
            assertTrue(buffer.width <= 1536 && buffer.height <= 1536)
            val dst = RectF()
            buffer.project(v, dst)
            assertTrue(dst.contains(0f, 0f, v.width.toFloat(), v.height.toFloat()))
            val left = dst.left
            val moved = v.copy(x = v.x + 123f)
            buffer.project(moved, dst)
            assertEquals(left + 123f, dst.left, 0.1f)
            assertEquals(moved.x, dst.left + buffer.x * dst.width() / buffer.width, 0.1f)
        }
    }

    @Test fun rapidGesturesConvergeOnLastFrameAndPanningReusesTheMargin() = runBlocking<Unit> {
        val done = Channel<Unit>(Channel.UNLIMITED)
        val draws = AtomicInteger(0)
        val buffer = StreetBuffer(this, { done.trySend(Unit) }) { canvas, v ->
            draws.incrementAndGet()
            canvas.drawColor(if (v.fine) Color.BLUE else Color.RED)
        }
        val output = Bitmap.createBitmap(340, 480, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val view = StreetView(-512f, -780f, 1600f, 340, 480, 2f, true)
        repeat(15) { buffer.draw(canvas, view.copy(x = view.x + 100 * (15 - it))) }
        buffer.draw(canvas, view)
        withTimeout(5000) { done.receive(); done.receive() }
        buffer.draw(canvas, view.copy(x = view.x + 36f))
        delay(150)
        assertEquals(Color.BLUE, output.getPixel(100, 100))
        assertEquals(2, draws.get())
        buffer.draw(canvas, view.copy(x = view.x - 300f))
        withTimeout(5000) { done.receive() }
        assertEquals(3, draws.get())
        output.recycle()
    }
}
