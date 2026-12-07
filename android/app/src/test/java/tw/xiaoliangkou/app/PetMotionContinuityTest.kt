package tw.xiaoliangkou.app

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import tw.xiaoliangkou.app.ui.components.CatFace
import tw.xiaoliangkou.app.ui.components.CatMotion
import tw.xiaoliangkou.app.ui.components.PetAction
import tw.xiaoliangkou.app.ui.components.PetCat
import tw.xiaoliangkou.app.ui.components.PetPlayback
import tw.xiaoliangkou.app.ui.components.catFaceFor

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PetMotionContinuityTest {
    @get:Rule val compose = createComposeRule()

    @Test fun interruptionDuringAscentFinishesTheJumpAndPlantsThePaws() {
        val playback = PetPlayback(PetAction(CatMotion.WAND, "wand", 1, false))
        val interrupted = mutableStateOf(false)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            LaunchedEffect(interrupted.value) {
                if (interrupted.value) playback.release() else playback.run()
            }
        }
        compose.mainClock.advanceTimeBy(992)
        val before = compose.runOnIdle { playback.pose().also { interrupted.value = true } }
        assertTrue(before.lift > 0f)
        compose.mainClock.advanceTimeBy(80)
        val after = compose.runOnIdle { playback.pose() }
        assertTrue("The cat keeps moving up and forward before the apex", after.lift > before.lift && after.x > before.x)
        compose.mainClock.advanceTimeBy(960)
        compose.runOnIdle {
            assertEquals(0f, playback.pose().lift, .0001f)
            assertEquals(.095f, playback.pose().x, .0001f)
            val meal = PetPlayback(PetAction(CatMotion.EAT, "can", 2, false), startX = playback.plantedX)
            assertEquals(playback.pose().x, meal.anchorX, .0001f)
        }
    }

    @Test fun repeatedJumpsUseTheSameLandingArea() = runBlocking {
        var position = -.12f
        repeat(8) { sequence ->
            val jump = PetPlayback(PetAction(CatMotion.WAND, "wand", sequence, false), startX = position)
            assertEquals(position, jump.anchorX + jump.pose().x, .0001f)
            jump.progress.snapTo(.36f)
            assertTrue(jump.plantedX >= position - .0001f && jump.plantedX <= .0951f)
            jump.progress.snapTo(1f)
            position = jump.plantedX
            assertEquals(.095f, position, .0001f)
        }
    }

    @Test fun wakeUpFinishesOnceAndOnlyTheLatestRequestedCareCompletes() {
        val prop = mutableStateOf<String?>(null)
        val sequence = mutableIntStateOf(0)
        val completed = mutableListOf<Int>()
        compose.mainClock.autoAdvance = false
        compose.setContent {
            PetCat("orange", 1, catFaceFor(prop.value) ?: CatFace.SLEEPING, Modifier.size(100.dp),
                prop = prop.value, bounce = sequence.intValue, onActionFinished = { completed.add(it) })
        }
        compose.mainClock.advanceTimeByFrame()
        for (item in listOf("wand", "brush", "brush", "can")) {
            compose.runOnIdle { prop.value = item; sequence.intValue++ }
            compose.mainClock.advanceTimeBy(48)
        }
        compose.mainClock.advanceTimeBy(3190)
        compose.runOnIdle { assertTrue("Waiting for wake-up must not shorten the meal", completed.isEmpty()) }
        compose.mainClock.advanceTimeBy(480)
        compose.runOnIdle { assertEquals(listOf(4), completed) }
    }
}
