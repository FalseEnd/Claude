package tw.xiaoliangkou.app

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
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
import tw.xiaoliangkou.app.ui.components.CATCH
import tw.xiaoliangkou.app.ui.components.CareCues
import tw.xiaoliangkou.app.ui.components.CatFace
import tw.xiaoliangkou.app.ui.components.CatMotion
import tw.xiaoliangkou.app.ui.components.DogMotion
import tw.xiaoliangkou.app.ui.components.LAND
import tw.xiaoliangkou.app.ui.components.LocalCareCues
import tw.xiaoliangkou.app.ui.components.PUSH_OFF
import tw.xiaoliangkou.app.ui.components.PetAction
import tw.xiaoliangkou.app.ui.components.PetCat
import tw.xiaoliangkou.app.ui.components.PetDog
import tw.xiaoliangkou.app.ui.components.PetPlayback
import tw.xiaoliangkou.app.ui.components.catFaceFor
import tw.xiaoliangkou.app.ui.components.fetchPosition
import tw.xiaoliangkou.app.ui.components.pose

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

    @Test fun crouchPrecedesPushOffAndTheCatTurnsOnItsPaws() {
        val crouch = CatMotion.WAND.pose(.21f)
        assertEquals(0f, crouch.lift, .0001f)
        assertEquals(1f, crouch.drawingBlend, .0001f)
        assertEquals(0f, crouch.extension, .0001f)
        val airborne = CatMotion.WAND.pose(.36f)
        assertEquals(1f, airborne.extension, .0001f)
        assertTrue(airborne.lift > .12f)
        val landing = CatMotion.WAND.pose(.51f)
        assertEquals(0f, landing.lift, .0001f)
        assertEquals(0f, landing.extension, .0001f)
        assertEquals(1f, landing.drawingBlend, .0001f)
        val turn = CatMotion.LASER.pose(.48f)
        assertEquals(.5f, turn.drawingBlend, .0001f)
        assertEquals(0f, turn.lift, .0001f)
        assertTrue(CatMotion.LASER.pose(.479f).faceRight != CatMotion.LASER.pose(.481f).faceRight)
        assertTrue(CatMotion.YARN.pose(.45f).pawX < -.10f)
    }

    @Test fun aNewThrowOnlyReactsAtItsOwnCatch() {
        val cues = CareCues()
        val request = mutableIntStateOf(1)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            CompositionLocalProvider(LocalCareCues provides cues) {
                PetDog("corgi", null, 2, CatFace.PLAYING, Modifier.size(160.dp), prop = "frisbee", bounce = request.intValue)
            }
        }
        compose.mainClock.advanceTimeBy(1200)
        compose.runOnIdle {
            assertEquals("這邊，這邊！", cues.prompt("frisbee", 1))
            request.intValue++
        }
        // The first flight lands and may reach its catch while the second throw is waiting.
        compose.mainClock.advanceTimeBy(1280)
        compose.runOnIdle { assertEquals("這邊，這邊！", cues.prompt("frisbee", 2)) }
        compose.mainClock.advanceTimeBy(1700)
        compose.runOnIdle { assertEquals(null, cues.prompt("frisbee", 2)) }
    }

    @Test fun fetchCatchesAtTheApexAndHoldsThroughLanding() {
        val jaw = Offset(144f, 65f)
        for (motion in listOf(DogMotion.BALL, DogMotion.FRISBEE)) {
            val ball = motion == DogMotion.BALL
            assertEquals(0f, motion.pose(PUSH_OFF).lift, .0001f)
            assertEquals(0f, motion.pose(LAND).lift, .0001f)
            val top = motion.pose(CATCH)
            assertTrue(top.lift > .1f)
            assertEquals(1f, top.extend, .0001f)
            assertTrue(top.x > motion.pose(PUSH_OFF).x && top.x < motion.pose(LAND).x)
            val caught = fetchPosition(ball, jaw, 100f, 170f, CATCH)
            assertTrue((caught - jaw).getDistance() < 9f)
            assertEquals(caught, fetchPosition(ball, jaw, 100f, 170f, LAND))
            val atRest = motion.pose(1f)
            assertEquals(0f, atRest.reach, .0f)
            assertEquals(0f, atRest.crouch, .0f)
            assertEquals(atRest.x, DogMotion.REST.pose(0f, startX = atRest.x).x, .0f)
        }
    }

    @Test fun interruptedDogLandsBeforeTheNextActionAndOnlyCompletesTheLatestRequest() {
        val prop = mutableStateOf<String?>("frisbee")
        val sequence = mutableIntStateOf(1)
        val completed = mutableListOf<Int>()
        compose.mainClock.autoAdvance = false
        compose.setContent {
            PetDog("shiba", "dachshund", 2, catFaceFor(prop.value) ?: CatFace.OK, Modifier.size(180.dp),
                prop = prop.value, bounce = sequence.intValue, onActionFinished = { completed.add(it) })
        }
        compose.mainClock.advanceTimeBy(1220)
        for (item in listOf("walk", "pet", "brush")) {
            compose.runOnIdle { prop.value = item; sequence.intValue++ }
            compose.mainClock.advanceTimeBy(64)
        }
        // A new tool must keep its full running time, even when requested mid-air.
        compose.mainClock.advanceTimeBy(3250)
        compose.runOnIdle { assertTrue(completed.isEmpty()) }
        compose.mainClock.advanceTimeBy(1200)
        compose.runOnIdle { assertEquals(listOf(4), completed) }
    }
}
