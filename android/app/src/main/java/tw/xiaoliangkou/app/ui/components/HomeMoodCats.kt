package tw.xiaoliangkou.app.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import tw.xiaoliangkou.app.R
import tw.xiaoliangkou.app.core.Catalog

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
    myName: String,
    myMood: Catalog.Mood?,
    partnerName: String,
    partnerMood: Catalog.Mood?,
    modifier: Modifier = Modifier,
) {
    Row(modifier.widthIn(max = 296.dp).fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        HomeMoodCat(myName, myMood, partner = false, modifier = Modifier.weight(1f))
        HomeMoodCat(partnerName, partnerMood, partner = true, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun HomeMoodCat(name: String, mood: Catalog.Mood?, partner: Boolean, modifier: Modifier) {
    val transition = rememberInfiniteTransition(label = "catBreathing")
    val breath by transition.animateFloat(
        initialValue = 1f,
        targetValue = 1.012f,
        animationSpec = infiniteRepeatable(tween(if (partner) 1750 else 1500), RepeatMode.Reverse),
        label = "breath",
    )
    val description = if (mood == null) "${name}的小貓" else "${name}的小貓，${mood.label}"
    Column(
        modifier.clearAndSetSemantics { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(
            painterResource(homeCatPortrait(mood?.key, partner)), null,
            Modifier.fillMaxWidth().height(118.dp).graphicsLayer { scaleY = breath },
        )
        Text(
            if (mood == null) name else "$name · ${mood.label}",
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
