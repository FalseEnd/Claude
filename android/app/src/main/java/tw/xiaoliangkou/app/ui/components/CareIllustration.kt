package tw.xiaoliangkou.app.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import tw.xiaoliangkou.app.R

/** Same object in the controls and in the room. Keys are the repository's item identifiers. */
@DrawableRes
internal fun careDrawable(key: String) = when (key) {
    "feed", "kibble" -> R.drawable.pet_item_kibble
    "can" -> R.drawable.pet_item_can
    "fish" -> R.drawable.pet_item_fish
    "jerky" -> R.drawable.pet_item_jerky
    "wand" -> R.drawable.pet_item_wand
    "laser" -> R.drawable.pet_item_laser
    "yarn" -> R.drawable.pet_item_yarn
    "ball" -> R.drawable.pet_item_ball
    "frisbee" -> R.drawable.pet_item_frisbee
    "walk" -> R.drawable.pet_item_walk
    "bath" -> R.drawable.pet_item_bath
    "brush" -> R.drawable.pet_item_brush
    "pet" -> R.drawable.pet_item_pet
    "heart" -> R.drawable.pet_item_heart
    "water" -> R.drawable.pet_item_water
    else -> R.drawable.pet_item_paw
}

@Composable
internal fun CareIllustration(key: String, modifier: Modifier = Modifier) {
    Image(painterResource(careDrawable(key)), contentDescription = null, modifier = modifier)
}
