package tw.xiaoliangkou.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import tw.xiaoliangkou.app.core.Pet
import tw.xiaoliangkou.app.core.Pet.Species
import tw.xiaoliangkou.app.data.AppState
import tw.xiaoliangkou.app.data.PetDto
import tw.xiaoliangkou.app.ui.AppViewModel
import tw.xiaoliangkou.app.ui.components.ButtonRow
import tw.xiaoliangkou.app.ui.components.CatFace
import tw.xiaoliangkou.app.ui.components.CuteButton
import tw.xiaoliangkou.app.ui.components.CuteCard
import tw.xiaoliangkou.app.ui.components.CuteField
import tw.xiaoliangkou.app.ui.components.SoftButton
import tw.xiaoliangkou.app.ui.components.TidyText
import tw.xiaoliangkou.app.ui.components.ToggleRow

/** The live preview and the selection controls share one draft. Only the final button writes it. */
@Composable
internal fun PetEditor(s: AppState, vm: AppViewModel, species: Species, pet: PetDto?, close: () -> Unit) {
    val dog = species == Species.DOG
    val stage = stageIndex(pet?.xp ?: 0)
    var name by rememberSaveable { mutableStateOf(pet?.name.orEmpty()) }
    var coat by rememberSaveable {
        mutableStateOf(pet?.coat ?: if (dog) Pet.dogBreeds.first().key else Pet.coats.first().key)
    }
    var coat2 by rememberSaveable { mutableStateOf(pet?.coat2) }
    val finalName = Pet.cleanName(if (pet == null) name.ifBlank { species.defaultName } else name)
    val primary = if (dog) Pet.dogBreeds.map { it.key } else Pet.coats.map { it.key }
    val mixed = coat2
    val mix = Pet.mixNickname(coat, mixed)
    val valid = finalName != null && !vm.busy
    val title = if (pet == null) "領養一隻${species.baby}" else "幫${pet.name}改名字、換品種"

    CuteCard(padding = PaddingValues(14.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        key(coat, mixed) { PlayPreview(species, coat, mixed, stage) }
        if (pet == null) {
            TidyText("和 ${s.partnerName} 一起餵牠、陪牠玩，看著牠慢慢長大。" +
                if (s.petOf(if (dog) Species.CAT else Species.DOG)?.pet != null) "原本的寵物也會留在家裡。" else "",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        BreedChoices(
            title = when {
                !dog -> "牠是哪一種貓"
                mixed == null -> "牠是哪一種狗"
                else -> "主要的品種"
            },
            s = s, species = species, choices = primary, selected = coat,
            onLocked = { vm.toast("再更新一次資料庫就能選${it}了（我的 › Supabase 與帳號）") },
        ) {
            // Swap the parents when the second breed becomes the primary one.
            if (mixed == it) coat2 = coat
            coat = it
        }
        if (!dog && Pet.coats.any { !s.canPickCoat(it) }) {
            TidyText("尚未開放的品種要再執行一次 upgrade-v2.sql 才能選", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (dog) {
            ToggleRow("混種", mixed != null, subtitle = if (mix == null) "再選一種，混合身形和耳朵" else
                "${Pet.breedLabel(coat, mixed)}（$mix）", emoji = "🐾") { on ->
                coat2 = if (on) primary.first { it != coat } else null
            }
            if (mixed != null) {
                BreedChoices("混到的品種", s, species, primary - coat, mixed) { coat2 = it }
            }
        }
        val hint = when {
            finalName == null && name.isBlank() -> "請幫牠取個名字"
            finalName == null -> "名字太長了，最多 ${Pet.NAME_MAX} 個字"
            pet == null -> "留白會叫${species.defaultName}，之後可以改名"
            else -> "最多 ${Pet.NAME_MAX} 個字"
        }
        CuteField(name, { name = it }, if (pet == null) "幫牠取名字" else "名字",
            placeholder = if (dog) "例如豆豆、旺財" else "例如麻糬、湯圓", supporting = hint, isError = finalName == null)
        if (pet == null) {
            val label = if (mix == null) Pet.kindLabel(species, coat) else "${mix}混種"
            CuteButton("領養$label", Modifier.fillMaxWidth(), enabled = valid) {
                vm.act("歡迎回家！", hearts = true) { it.adoptPet(checkNotNull(finalName), coat, species, mixed) }
            }
        } else {
            ButtonRow {
                SoftButton("取消", small = true) { close() }
                CuteButton("好了", small = true, enabled = valid) {
                    vm.act("改好了", onDone = close) { it.editPet(checkNotNull(finalName), coat, species, mixed) }
                }
            }
        }
    }
}

@Composable
private fun PlayPreview(species: Species, coat: String, coat2: String?, stage: Int) {
    var playing by remember { mutableStateOf(false) }
    val toy = if (species == Species.DOG) "ball" else "wand"
    Box(Modifier.fillMaxWidth().height(172.dp).clip(RoundedCornerShape(20.dp))
        .clickable(enabled = !playing, role = Role.Button, onClickLabel = "預覽陪玩動作") { playing = true }) {
        RoomBackdrop(LocalPetClock.current())
        PetFigure(species, coat, coat2, stage, if (playing) CatFace.PLAYING else CatFace.HAPPY,
            Modifier.fillMaxSize().padding(vertical = 8.dp), prop = toy.takeIf { playing }, onActionFinished = { playing = false })
        if (!playing) {
            Row(Modifier.align(Alignment.BottomEnd).padding(8.dp).clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.surface.copy(alpha = .94f)).padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.PlayArrow, null, Modifier.size(17.dp), tint = MaterialTheme.colorScheme.primary)
                Text("試玩", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

/** A single row keeps the preview nearby. Expand to compare all of the coats at once. */
@Composable
private fun BreedChoices(
    title: String, s: AppState, species: Species, choices: List<String>, selected: String,
    onLocked: (String) -> Unit = {}, onSelect: (String) -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val scroll = rememberScrollState()
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            TextButton({ expanded = !expanded }, Modifier.semantics { stateDescription = if (expanded) "已展開" else "已收合" }) {
                Text(if (expanded) "收起" else "全部 ${choices.size} 種")
                Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, Modifier.size(18.dp))
            }
        }
        @Composable fun Choice(id: String, modifier: Modifier) {
            val label = Pet.kindLabel(species, id)
            val locked = species == Species.CAT && !s.canPickCoat(Pet.coat(id))
            val on = selected == id
            val shape = RoundedCornerShape(18.dp)
            val colors = MaterialTheme.colorScheme
            Box(modifier.clip(shape).background(if (on) colors.primaryContainer else colors.surfaceVariant.copy(.5f))
                .then(if (on) Modifier.border(2.dp, colors.primary, shape) else Modifier)
                .selectable(on, role = Role.RadioButton) { if (locked) onLocked(label) else onSelect(id) }
                .padding(5.dp).alpha(if (locked) .55f else 1f)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    PetFigure(species, id, null, 3, CatFace.OK, Modifier.fillMaxWidth().height(61.dp), animated = false)
                    Text(if (locked) "$label（未開放）" else label, textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelMedium)
                }
                if (on) Icon(Icons.Rounded.CheckCircle, null, Modifier.size(16.dp).align(Alignment.TopEnd), tint = colors.primary)
            }
        }
        if (expanded) {
            ButtonRow(Modifier.selectableGroup(), maxPerRow = 3) { choices.forEach { Choice(it, Modifier) } }
        } else {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val density = LocalDensity.current
                val minWidth = 91.dp * density.fontScale.coerceIn(1f, 1.6f)
                val cardWidth = (maxWidth / 3.45f).coerceIn(minWidth, 160.dp)
                val step = with(density) { cardWidth.roundToPx() + 8.dp.roundToPx() }
                val index = choices.indexOf(selected).coerceAtLeast(0)
                val center = with(density) { ((maxWidth - cardWidth) / 2).roundToPx() }
                LaunchedEffect(index, center, step) {
                    scroll.animateScrollTo((index * step - center).coerceAtLeast(0))
                }
                Row(Modifier.horizontalScroll(scroll).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    choices.forEach { Choice(it, Modifier.width(cardWidth)) }
                }
            }
        }
    }
}
