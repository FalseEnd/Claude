package tw.xiaoliangkou.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.time.Instant
import tw.xiaoliangkou.app.R
import tw.xiaoliangkou.app.core.Pet
import tw.xiaoliangkou.app.data.PetDto
import tw.xiaoliangkou.app.ui.components.CareCues
import tw.xiaoliangkou.app.ui.components.HeartBurstOverlay
import tw.xiaoliangkou.app.ui.components.HeartBurstState
import tw.xiaoliangkou.app.ui.components.LocalCareCues
import tw.xiaoliangkou.app.ui.components.LocalFurStroke
import tw.xiaoliangkou.app.ui.components.Pill
import tw.xiaoliangkou.app.ui.components.TidyText
import tw.xiaoliangkou.app.ui.components.catFace
import tw.xiaoliangkou.app.ui.components.catFaceFor
import tw.xiaoliangkou.app.ui.components.rememberFurStroke

@Composable
internal fun PetRoom(
    pet: PetDto, state: Pet.State, now: Instant, roomHeight: Dp, prop: String?, feedback: CareFeedback?, bounce: Int,
    hearts: HeartBurstState, busy: Boolean, waiting: Boolean, onActionFinished: (Int) -> Unit, onPet: () -> Unit,
) {
    val mood = Pet.mood(state, now)
    val face = catFaceFor(prop) ?: catFace(mood)
    val topInset = if (pet.kind == Pet.Species.DOG) .06f else .11f
    val stroke = rememberFurStroke()
    val cues = remember { CareCues() }
    val prompt = if (feedback?.sequence == bounce) cues.prompt(prop, bounce) else null
    val startStroke by rememberUpdatedState(onPet)
    val canTouch by rememberUpdatedState(!busy)
    // Leaving the viewport cancels the current show, never replay a saved action on return.
    val dismissToy by rememberUpdatedState { if (prop != null) onActionFinished(bounce) }
    DisposableEffect(Unit) { onDispose { dismissToy() } }
    Box(Modifier.fillMaxWidth().height(roomHeight).clip(RoundedCornerShape(24.dp))) {
        RoomBackdrop(now)
        Box(
            Modifier.fillMaxSize()
                .pointerInput(stroke) {
                    // Horizontal touch slop leaves ordinary vertical scrolling to the parent.
                    detectHorizontalDragGestures(
                        onDragStart = { at ->
                            if (canTouch) {
                                stroke.start(at.x / size.width)
                                startStroke()
                            }
                        },
                        onDragEnd = stroke::end, onDragCancel = stroke::end,
                    ) { change, _ -> stroke.move(change.position.x / size.width) }
                }
                .clickable(remember { MutableInteractionSource() }, null, enabled = !busy,
                    role = Role.Button, onClickLabel = "摸摸", onClick = onPet)
                .semantics { contentDescription = "摸摸${pet.name}" },
        ) {
            CompositionLocalProvider(LocalFurStroke provides stroke, LocalCareCues provides cues) {
                PetFigure(pet.kind, pet.coat, pet.coat2, stageIndex(state.xp), face,
                    Modifier.fillMaxSize().padding(top = roomHeight * topInset, bottom = roomHeight * .09f),
                    prop = prop, bounce = bounce, autonomous = true, onActionFinished = onActionFinished)
            }
            HeartBurstOverlay(hearts)
        }
        val ink = Color(0xFF533729)
        val paper = Color(0xFFFFFCF4).copy(.96f)
        Column(
            Modifier.align(Alignment.TopCenter).padding(top = 10.dp, start = 24.dp, end = 24.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            TidyText(prompt ?: feedback?.message ?: Pet.moodText(mood, pet.kind),
                Modifier.clip(RoundedCornerShape(18.dp)).background(paper).padding(horizontal = 14.dp, vertical = 6.dp),
                style = MaterialTheme.typography.titleSmall, color = ink, textAlign = TextAlign.Center,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            Canvas(Modifier.size(14.dp, 7.dp)) {
                drawPath(Path().apply {
                    lineTo(size.width, 0f)
                    quadraticTo(size.width * .42f, size.height * 1.9f, 0f, 0f)
                    close()
                }, paper)
            }
        }
        if (waiting) {
            LinearProgressIndicator(Modifier.align(Alignment.BottomCenter).fillMaxWidth())
        }
        if (feedback?.gain != null && prompt == null) {
            Pill(feedback.gain, paper, ink, modifier = Modifier.align(Alignment.BottomStart).padding(10.dp)
                .semantics { liveRegion = LiveRegionMode.Polite })
        } else if (prop == null && feedback == null) Pill("輕滑摸摸", paper.copy(.88f), ink,
            modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp).clearAndSetSemantics { })
    }
}

@Composable
internal fun RoomBackdrop(now: Instant) {
    val hour = now.atZone(Pet.TAIPEI).hour
    val night = hour >= 19 || hour < 6
    Image(painterResource(if (night) R.drawable.pet_room_night else R.drawable.pet_room_day),
        null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
}
