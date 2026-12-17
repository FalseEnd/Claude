package tw.xiaoliangkou.app.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import tw.xiaoliangkou.app.R
import tw.xiaoliangkou.app.core.Catalog
import tw.xiaoliangkou.app.ui.theme.Cute

@DrawableRes
internal fun homeCatPortrait(key: String?, partner: Boolean): Int = when (key) {
    "happy" -> if (partner) R.drawable.home_tabby_happy else R.drawable.home_cream_happy
    "sweet" -> if (partner) R.drawable.home_tabby_sweet else R.drawable.home_cream_sweet
    "excited" -> if (partner) R.drawable.home_tabby_excited else R.drawable.home_cream_excited
    "laugh" -> if (partner) R.drawable.home_tabby_laugh else R.drawable.home_cream_laugh
    "calm" -> if (partner) R.drawable.home_tabby_calm else R.drawable.home_cream_calm
    "relaxed" -> if (partner) R.drawable.home_tabby_relaxed else R.drawable.home_cream_relaxed
    "missyou" -> if (partner) R.drawable.home_tabby_missyou else R.drawable.home_cream_missyou
    "shy" -> if (partner) R.drawable.home_tabby_shy else R.drawable.home_cream_shy
    "sleepy" -> if (partner) R.drawable.home_tabby_sleepy else R.drawable.home_cream_sleepy
    "hungry" -> if (partner) R.drawable.home_tabby_hungry else R.drawable.home_cream_hungry
    "bored" -> if (partner) R.drawable.home_tabby_bored else R.drawable.home_cream_bored
    "busy" -> if (partner) R.drawable.home_tabby_busy else R.drawable.home_cream_busy
    "tired" -> if (partner) R.drawable.home_tabby_tired else R.drawable.home_cream_tired
    "anxious" -> if (partner) R.drawable.home_tabby_anxious else R.drawable.home_cream_anxious
    "stressed" -> if (partner) R.drawable.home_tabby_stressed else R.drawable.home_cream_stressed
    "wronged" -> if (partner) R.drawable.home_tabby_wronged else R.drawable.home_cream_wronged
    "sad" -> if (partner) R.drawable.home_tabby_sad else R.drawable.home_cream_sad
    "angry" -> if (partner) R.drawable.home_tabby_angry else R.drawable.home_cream_angry
    "jealous" -> if (partner) R.drawable.home_tabby_jealous else R.drawable.home_cream_jealous
    "lonely" -> if (partner) R.drawable.home_tabby_lonely else R.drawable.home_cream_lonely
    "sick" -> if (partner) R.drawable.home_tabby_sick else R.drawable.home_cream_sick
    else -> if (partner) R.drawable.home_tabby_neutral else R.drawable.home_cream_neutral
}

@Composable
internal fun HomeMoodCats(
    myName: String, myMood: Catalog.Mood?, partnerName: String, partnerMood: Catalog.Mood?,
    setMood: () -> Unit = {}, comfort: () -> Unit = {},
) {
    Row(Modifier.widthIn(max = 288.dp).fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        HomeMoodCat(myName, myMood, partner = false, modifier = Modifier.weight(1f), onClick = setMood)
        HomeMoodCat(partnerName, partnerMood, partner = true, modifier = Modifier.weight(1f), onClick = comfort)
    }
}

@Composable
private fun HomeMoodCat(name: String, mood: Catalog.Mood?, partner: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val transition = rememberInfiniteTransition(label = "catBreathing")
    val breath by transition.animateFloat(
        initialValue = 1f, targetValue = 1.015f,
        animationSpec = infiniteRepeatable(tween(if (partner) 1750 else 1500), RepeatMode.Reverse),
        label = "breath",
    )
    val description = if (mood == null) "${name}的小貓" else "${name}的小貓，${mood.label}"
    val action = if (partner) "安撫$name" else "設定心情"
    Column(
        modifier.clip(RoundedCornerShape(24.dp))
            .clickable(onClickLabel = action, role = Role.Button, onClick = onClick)
            .clearAndSetSemantics { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth().height(108.dp), contentAlignment = Alignment.BottomCenter) {
            Box(Modifier.size(84.dp, 9.dp).clip(RoundedCornerShape(50)).background(Color(0x20603C25)))
            Image(
                painterResource(homeCatPortrait(mood?.key, partner)), null,
                Modifier.fillMaxSize().graphicsLayer {
                    transformOrigin = TransformOrigin(.5f, .97f)
                    scaleY = breath
                },
            )
        }
        Row(
            Modifier.padding(start = 3.dp, end = 3.dp, top = 5.dp)
                .clip(RoundedCornerShape(16.dp)).background(Cute.colors.card.copy(.93f))
                .padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                if (mood == null) name else "$name · ${mood.label}", Modifier.weight(1f, fill = false),
                style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Icon(if (partner) Icons.Rounded.Favorite else Icons.Rounded.Edit, null, Modifier.size(13.dp),
                tint = MaterialTheme.colorScheme.primary)
        }
    }
}
