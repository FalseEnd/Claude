package tw.xiaoliangkou.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import tw.xiaoliangkou.app.core.Pet
import tw.xiaoliangkou.app.core.Pet.Species
import tw.xiaoliangkou.app.data.AppException
import tw.xiaoliangkou.app.data.AppState
import tw.xiaoliangkou.app.data.PetDto
import tw.xiaoliangkou.app.data.PetEvent
import tw.xiaoliangkou.app.data.PetResponse
import tw.xiaoliangkou.app.data.PetResult
import tw.xiaoliangkou.app.ui.AppViewModel
import tw.xiaoliangkou.app.ui.Fmt
import tw.xiaoliangkou.app.ui.components.ButtonRow
import tw.xiaoliangkou.app.ui.components.CareIllustration
import tw.xiaoliangkou.app.ui.components.CatFace
import tw.xiaoliangkou.app.ui.components.Confetti
import tw.xiaoliangkou.app.ui.components.CuteCard
import tw.xiaoliangkou.app.ui.components.EmptyState
import tw.xiaoliangkou.app.ui.components.HeartBurstOverlay
import tw.xiaoliangkou.app.ui.components.IllustratedIcon
import tw.xiaoliangkou.app.ui.components.LoadingDots
import tw.xiaoliangkou.app.ui.components.Note
import tw.xiaoliangkou.app.ui.components.PetCat
import tw.xiaoliangkou.app.ui.components.PetDog
import tw.xiaoliangkou.app.ui.components.Pill
import tw.xiaoliangkou.app.ui.components.ScreenHeader
import tw.xiaoliangkou.app.ui.components.SectionTitle
import tw.xiaoliangkou.app.ui.components.SoftButton
import tw.xiaoliangkou.app.ui.components.TidyText
import tw.xiaoliangkou.app.ui.components.bouncyClick
import tw.xiaoliangkou.app.ui.components.catFace
import tw.xiaoliangkou.app.ui.components.rememberHeartBurst
import tw.xiaoliangkou.app.ui.theme.Cute

/** 現在幾點（測試換成固定的時間，才拍得到白天和晚上的房間） */
val LocalPetClock = staticCompositionLocalOf<() -> Instant> { { Instant.now() } }

/** 現在的時間，每分鐘更新：小貓的狀態會一直往下掉，畫面跟著算 */
@Composable
private fun rememberNow(): Instant {
    val clock = LocalPetClock.current
    val now by produceState(clock(), clock) {
        while (true) {
            delay(60_000)
            value = clock()
        }
    }
    return now
}

/** 資料庫的值往下算到 [at] */
internal fun petState(p: PetDto, at: Instant): Pet.State = Pet.decay(p.state(), at)

internal fun stageIndex(xp: Int) = Pet.stageIndex(xp)

/** 貓或狗的樣子（用法和 [PetCat] 一樣；狗狗多一個 [coat2] 混種） */
@Composable
internal fun PetFigure(
    species: Species, coat: String, coat2: String?, stage: Int, face: CatFace, modifier: Modifier = Modifier, prop: String? = null,
    bounce: Int = 0, animated: Boolean = true, autonomous: Boolean = false, onActionFinished: (Int) -> Unit = {},
) {
    if (species == Species.DOG) PetDog(coat, coat2, stage, face, modifier, prop, bounce, animated, autonomous, onActionFinished)
    else PetCat(coat, stage, face, modifier, prop, bounce, animated, autonomous, onActionFinished)
}

/** 照顧之後牠說的話 */
internal fun petReaction(action: String, item: String?, r: PetResult, species: Species = Species.CAT): String = when (action) {
    "feed" -> when {
        r.xp == 0 && !r.bonus -> "肚子飽飽，吃一點點就好～"
        item == "can" -> "罐罐！！最喜歡了"
        item == "fish" -> "小魚乾～再一條嘛"
        item == "jerky" -> "肉乾！汪汪！再一塊嘛"
        else -> "喀滋喀滋～好好吃！"
    }
    "play" -> when {
        r.xp == 0 && !r.bonus -> "今天已經玩得好開心了～"
        item == "laser" -> "紅點點在哪裡？！"
        item == "yarn" -> "毛線球滾來滾去～"
        item == "ball" -> "球球！再丟一次！"
        item == "frisbee" -> "接到了！我好厲害！"
        item == "walk" -> "出去散步囉～聞聞這邊、聞聞那邊"
        else -> "抓到了！再來再來！"
    }
    "bath" -> if (species == Species.DOG) "甩甩甩～濕答答的，可是香香的" else "嗚…濕答答的，可是香香的"
    "brush" -> if (species == Species.DOG) "好舒服～毛毛變得好蓬" else "呼嚕呼嚕～好舒服"
    else -> Pet.purrsOf(species).random().removeSuffix(" 💕")
}

internal data class CareFeedback(val message: String, val gain: String? = null, val sequence: Int? = null)

internal fun petGain(r: PetResult): String? = when {
    r.bonus -> "任務完成 +${r.xp}"
    r.streakBonus -> "連續照顧 +${r.xp}"
    r.xp > 0 -> "+${r.xp} 成長值"
    else -> null
}

/** 照顧紀錄的一行字 */
internal fun petEventText(e: PetEvent, who: String, petName: String, species: Species = Species.CAT): String = when (e.action) {
    "adopt" -> "$who 領養了$petName（${breedOfEvent(e, species)}）"
    "feed" -> Pet.food(e.item)?.let { "$who 餵了${it.label}" } ?: "$who 餵牠吃飯"
    "play" -> Pet.toy(e.item)?.let { "$who 用${it.label}陪牠玩" } ?: "$who 陪牠玩"
    "pet" -> "$who 摸摸牠"
    "bath" -> "$who 幫牠洗澡"
    "brush" -> "$who 幫牠梳毛"
    "bonus" -> "完成今天的任務"
    "streak" -> "連續照顧 ${e.item} 天"
    "grow" -> "長大成${e.item}了！"
    "rename" -> "$who 幫牠改名叫「${e.item}」"
    "coat" -> "$who 把牠換成${breedOfEvent(e, species)}"
    else -> "$who 照顧了牠"
}

/** 紀錄裡的品種（狗狗是 shiba+dachshund 這樣） */
private fun breedOfEvent(e: PetEvent, species: Species): String {
    if (species == Species.CAT) return Pet.coat(e.item).label
    val (a, b) = Pet.parseBreedText(e.item)
    return Pet.breedLabel(a, b)
}

/** 連續的摸摸合成一行（摸了 8 次不要佔 8 行）：(紀錄, 次數) */
internal fun groupPetEvents(events: List<PetEvent>): List<Pair<PetEvent, Int>> {
    val out = mutableListOf<Pair<PetEvent, Int>>()
    events.forEach { e ->
        val last = out.lastOrNull()
        if (last != null && e.action == "pet" && last.first.action == "pet" && last.first.userId == e.userId) {
            out[out.lastIndex] = last.first to last.second + 1
        } else {
            out += e to 1
        }
    }
    return out
}

private fun who(s: AppState, userId: String?) = when (userId) {
    null -> "有人"
    s.myId -> s.me?.displayName ?: "我"
    else -> s.partnerName
}

internal fun AppState.petRoute(): String =
    if (dogsReady && pet?.pet == null && dog?.pet != null) "pet/dog" else "pet"

// ================================================================ 首頁的寵物

/** 首頁：還沒領養是邀請卡；養了的（貓、狗）各一張卡片，看牠的心情、三個狀態和今天有沒有人餵，點牠一下摸摸 */
@Composable
fun HomePetCard(s: AppState, vm: AppViewModel, open: (String) -> Unit) {
    if (!s.paired) return
    if (!s.petReady) {
        if (s.petOutdated) CuteCard(onClick = { open("account") }) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(72.dp).clip(RoundedCornerShape(20.dp)).background(Cute.colors.butter.copy(alpha = 0.25f))) {
                    PetCat("orange", 0, CatFace.HAPPY, Modifier.fillMaxSize().padding(4.dp))
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("一起養一隻小貓", style = MaterialTheme.typography.titleMedium)
                    TidyText("再更新一次資料庫就能養了（我的 › Supabase 與帳號）", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        return
    }
    val cat = s.pet ?: return
    val pets = listOfNotNull(cat.pet?.let { cat }, s.dog?.takeIf { it.pet != null })
    if (pets.isEmpty()) {
        CuteCard(onClick = { open("pet") }) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(92.dp).clip(RoundedCornerShape(24.dp)).background(Cute.colors.butter.copy(alpha = 0.25f))) {
                    PetCat("orange", 0, CatFace.HAPPY, Modifier.fillMaxSize().padding(6.dp))
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(if (s.dogsReady) "領養一隻貓咪或狗狗吧" else "領養一隻小貓吧", style = MaterialTheme.typography.titleMedium)
                    TidyText(
                        if (s.dogsReady) "兩個人每天一起餵牠、陪牠玩，看牠慢慢長大；貓和狗可以各養一隻"
                        else "兩個人每天一起餵牠、陪牠玩，看牠從小奶貓長成大胖貓",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    SoftButton("去領養", small = true) { open("pet") }
                }
            }
        }
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        pets.forEach { bundle -> key(bundle.species) { HomeOnePet(bundle, vm, open) } }
    }
}

@Composable
private fun HomeOnePet(bundle: PetResponse, vm: AppViewModel, open: (String) -> Unit) {
    val pet = bundle.pet ?: return
    val sp = pet.kind
    val route = if (sp == Species.DOG) "pet/dog" else "pet"
    val now = rememberNow()
    val state = petState(pet, now)
    var bounce by remember { mutableIntStateOf(0) }
    var petting by remember { mutableStateOf(false) }
    val hearts = rememberHeartBurst()
    val today = bundle.today
    val hungry = today.feeds == 0 || state.fullness < 40
    CuteCard(padding = PaddingValues(12.dp), onClick = { open(route) }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier.size(96.dp).clip(RoundedCornerShape(20.dp))
                    .clickable(remember { MutableInteractionSource() }, null, enabled = !vm.busy, role = Role.Button) {
                        if (!vm.busy) {
                            petting = true
                            bounce++
                            hearts.burst(.5f, .5f, 6)
                            vm.act { it.petAction("pet", null, sp) }
                        }
                    }
                    .semantics { contentDescription = "摸摸${pet.name}" },
            ) {
                RoomBackdrop(now)
                PetFigure(sp, pet.coat, pet.coat2, stageIndex(state.xp),
                    if (petting) CatFace.PURRING else catFace(Pet.mood(state, now)),
                    Modifier.fillMaxSize().padding(top = 2.dp, bottom = 6.dp),
                    prop = if (petting) "pet" else null, bounce = bounce, autonomous = true,
                    onActionFinished = { if (it == bounce) petting = false })
                HeartBurstOverlay(hearts)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TidyText(pet.name, style = MaterialTheme.typography.titleMedium, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    Pill(state.stage.label, Cute.colors.butter.copy(alpha = .28f))
                }
                TidyText(Pet.moodText(Pet.mood(state, now), sp), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                PetMeters(state, compact = true)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TidyText(
                if (today.feeds == 0) "今天還沒有人餵${pet.name}" else "今天 ✓ 餵飯 ${tick(today.plays > 0)} 陪玩 ${tick(today.pets >= Pet.TASK_PETS)} 摸摸 ${today.pets.coerceAtMost(Pet.TASK_PETS)}/${Pet.TASK_PETS}",
                style = MaterialTheme.typography.labelMedium,
                color = if (today.feeds == 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            SoftButton(if (hungry) "去餵牠" else "照顧牠", small = true) { open(route) }
        }
    }
}

private fun tick(done: Boolean) = if (done) "✓" else "·"

/** [initial]：從狗狗的卡片、通知進來時先看狗狗 */
@Composable
fun PetScreen(s: AppState, vm: AppViewModel, back: () -> Unit, open: (String) -> Unit, initial: Species = Species.CAT) {
    var species by rememberSaveable(initial) { mutableStateOf(initial) }
    val sp = if (s.dogsReady) species else Species.CAT
    val bundle = s.petOf(sp)
    val pet = bundle?.pet
    val drafts = rememberSaveableStateHolder()
    // Each animal owns its own playback, messages, scroll position and edit session.
    // A late response from the repository must never put a dog toy in the cat's room.
    key(sp, pet != null) {
        var editing by rememberSaveable { mutableStateOf(false) }
        var picker by rememberSaveable { mutableStateOf<String?>(null) }
        fun goBack() {
            when {
                editing -> editing = false
                picker != null -> picker = null
                else -> back()
            }
        }
        BackHandler(enabled = editing || picker != null) { goBack() }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 568.dp).fillMaxSize()) {
                ScreenHeader(if (editing) "編輯寵物" else if (s.dogsReady) "我們的寵物" else "我們的貓咪", onBack = ::goBack) {
                    if (s.paired && s.petReady && pet != null && !editing) {
                        IconButton({ picker = null; editing = true }) { Icon(Icons.Rounded.Edit, "改名字、換品種") }
                    }
                }
                if (s.paired && s.petReady && s.dogsReady && !editing) {
                    Box(Modifier.padding(horizontal = 16.dp).padding(bottom = 10.dp)) {
                        SpeciesTabs(s, sp) { species = it }
                    }
                }
                if (s.paired && s.petReady && bundle != null && pet != null && !editing) {
                    PetDashboard(s, vm, pet, bundle, picker, { picker = it }) { species = sp.other() }
                } else {
                    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                        .padding(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
                        when {
                            !s.paired -> EmptyState("配對之後就能一起養寵物", "🐾")
                            !s.petReady -> CuteCard {
                                Text("一起養一隻小貓", style = MaterialTheme.typography.titleMedium)
                                TidyText("資料庫還沒有小貓。到「我的 › Supabase 與帳號」再執行一次 upgrade-v2.sql 就能養了。兩個人其中一個做就好。")
                                SoftButton("怎麼更新", small = true) { open("account") }
                            }
                            bundle == null -> Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { LoadingDots() }
                            pet == null -> drafts.SaveableStateProvider(sp.name) {
                                PetEditor(s, vm, sp, null) {}
                            }
                            else -> PetEditor(s, vm, sp, pet) { editing = false }
                        }
                    }
                }
            }
        }
    }
}

private fun Species.other() = if (this == Species.DOG) Species.CAT else Species.DOG

@Composable
private fun PetDashboard(
    s: AppState, vm: AppViewModel, pet: PetDto, bundle: PetResponse, picker: String?,
    pick: (String?) -> Unit, adoptOther: () -> Unit,
) {
    val sp = pet.kind
    val now = rememberNow()
    val state = petState(pet, now)
    val scope = rememberCoroutineScope()
    val list = rememberLazyListState()
    val hearts = rememberHeartBurst()
    var prop by remember { mutableStateOf<String?>(null) }
    var active by remember { mutableStateOf<String?>(null) }
    var feedback by remember { mutableStateOf<CareFeedback?>(null) }
    var pending by remember { mutableStateOf<String?>(null) }
    var waiting by remember { mutableStateOf(false) }
    var bounce by remember { mutableIntStateOf(0) }
    var confetti by remember { mutableIntStateOf(0) }
    var grown by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(feedback, prop, bounce) {
        val response = feedback ?: return@LaunchedEffect
        if (response.sequence != null && prop != null) return@LaunchedEffect
        delay(if (response.sequence != null) 950 else 3600)
        feedback = null
    }
    LaunchedEffect(pending) {
        waiting = false
        if (pending != null) { delay(350); waiting = true }
    }
    fun returnToPet() {
        if (list.firstVisibleItemIndex != 0 || list.firstVisibleItemScrollOffset > 0) list.requestScrollToItem(0)
    }
    fun toggle(action: String) {
        returnToPet()
        pick(if (picker == action) null else action)
    }
    fun care(action: String, item: String?) {
        if (vm.busy || pending != null) return
        pick(null)
        feedback = null
        returnToPet()
        fun showAction() {
            prop = item ?: action
            active = action
            bounce++
        }
        if (action == "pet") {
            showAction()
            hearts.burst(.5f, .55f, 9)
        }
        vm.act { repo ->
            pending = action
            val result = try {
                repo.petAction(action, item, sp)
            } catch (error: AppException) {
                // Keep expected care refusals with the animal that made them. Network
                // and account failures still follow the app-wide error handling.
                val line = when (error.code) {
                    "pet_full" -> "我吃飽了，晚點再餵我吧"
                    "pet_hungry" -> "肚子好餓，先餵我吃一點吧"
                    "pet_clean" -> "我還很乾淨，摸摸我吧"
                    "pet_treats" -> "今天的零食吃完了，明天再給我吧"
                    else -> throw error
                }
                if (scope.isActive) feedback = CareFeedback(line)
                return@act
            } finally {
                pending = null
            }
            if (!scope.isActive) return@act
            if (action != "pet" && list.firstVisibleItemIndex == 0) showAction()
            feedback = CareFeedback(petReaction(action, item, result, sp), petGain(result),
                sequence = bounce.takeIf { prop != null && active == action })
            if (result.grewTo != null) {
                confetti++
                grown = result.grewTo
            }
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Reserve space even with the tray closed, so the room and speech bubble stay put
        // when switching tools. In compact mode the meters and food tray have five text lines.
        val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
        val compactSpace = 248.dp + 94.dp * (fontScale - 1f)
        val roomHeight = minOf((maxWidth - 32.dp) * .715f, maxHeight * .47f, maxHeight - compactSpace)
            .coerceIn(166.dp, 350.dp)
        val compactTray = picker != null && maxHeight - roomHeight < 350.dp * fontScale
        LazyColumn(
            state = list, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "room") {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Cute.colors.card)) {
                    PetRoom(pet, state, now, roomHeight, prop, feedback, bounce, hearts, vm.busy, waiting,
                        onActionFinished = { if (it == bounce) { prop = null; active = null } },
                        onPet = { care("pet", null) })
                    Box(Modifier.padding(horizontal = 16.dp, vertical = if (compactTray) 8.dp else 14.dp)) {
                        PetMeters(state, compact = compactTray)
                    }
                    if (!compactTray) {
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                        CareControls(sp, picker, pending ?: active, vm.busy, ::toggle, ::care)
                    }
                }
                if (picker != null) {
                    Box(Modifier.padding(top = 10.dp)) {
                        ItemTray(bundle, picker, vm.busy, compactTray, ::toggle, { pick(null) }, ::care)
                    }
                }
            }
            item(key = "tasks") {
                TasksCard(pet, bundle) { action ->
                    if (action == "pet") care("pet", null)
                    else { returnToPet(); pick(action) }
                }
            }
            item(key = "growth") { PetStatusCard(pet, s, now, state) }
            if (bundle.events.isNotEmpty()) item(key = "history") { PetHistoryCard(s, pet, bundle) }
            item(key = "streak") {
                Note("晚上 8 點還沒有人餵、牠又餓了，會提醒你們兩個。連續每天餵，每滿 ${Pet.STREAK_EVERY} 天多 ${Pet.STREAK_BONUS} 成長值。", "🐾")
            }
            if (s.dogsReady && s.petOf(sp.other())?.pet == null) item {
                SoftButton("也領養一隻${sp.other().label}", Modifier.fillMaxWidth(), onClick = adoptOther)
            }
        }
        Confetti(confetti)
    }
    grown?.takeIf { prop == null }?.let { stage ->
        AlertDialog(
            onDismissRequest = { grown = null },
            confirmButton = { TextButton({ grown = null }) { Text("好棒！") } },
            title = { Text("${pet.name} 長大了！") },
            text = {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PetFigure(sp, pet.coat, pet.coat2, Pet.stagesOf(sp).indexOfFirst { it.label == stage }, CatFace.HAPPY, Modifier.size(140.dp))
                    TidyText("現在是${stage}，謝謝你們的照顧", textAlign = TextAlign.Center)
                }
            },
        )
    }
}

/** 名字、品種、成長階段和連續照顧天數 */
@Composable
private fun PetStatusCard(pet: PetDto, s: AppState, now: Instant, st: Pet.State) {
    val stage = st.stage
    val sp = pet.kind
    val next = Pet.nextStage(st.xp, sp)
    val days = pet.adopted?.let { ChronoUnit.DAYS.between(Pet.localDay(it), Pet.localDay(now)) + 1 } ?: 1
    val streak = Pet.streakNow(st, Pet.localDay(now))
    CuteCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                TidyText(pet.name, style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                TidyText(
                    "${pet.kindLabel}${Pet.mixNickname(pet.coat, pet.coat2)?.let { "（$it）" } ?: ""} · ${who(s, pet.adoptedBy)} 領養的 · 第 $days 天",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        ButtonRow(spacing = 6.dp) {
            Pill(stage.label, Cute.colors.butter.copy(alpha = 0.35f))
            Pill(if (streak > 0) "連續照顧 $streak 天" else "今天開始連續照顧", Cute.colors.peach.copy(alpha = 0.3f))
        }
        // 成長值：從這個階段到下一個階段
        val from = stage.xp
        val progress = if (next == null) 1f else ((st.xp - from).toFloat() / (next.xp - from)).coerceIn(0f, 1f)
        val p by animateFloatAsState(progress, tween(800), label = "grow")
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row {
                Text("成長值 ${st.xp}", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                TidyText(
                    if (next == null) "已經是最大隻的${Pet.stagesOf(sp).last().label}了" else "再 ${next.xp - st.xp} 長成${next.label}",
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Box(Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceVariant)) {
                Box(Modifier.fillMaxWidth(p).height(14.dp).clip(RoundedCornerShape(50)).background(Brush.horizontalGradient(listOf(Cute.colors.butter, Cute.colors.partner))))
            }
            // 長大的路線：小奶貓 → … → 大胖貓
            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Pet.stagesOf(sp).forEach { x ->
                    IllustratedIcon(x.emoji, Modifier.size(26.dp).alpha(if (st.xp >= x.xp) 1f else 0.3f), x.label)
                }
            }
        }
    }
}

/** 任務可直接打開正確的食物、玩具選單或摸摸。 */
@Composable
private fun TasksCard(pet: PetDto, bundle: PetResponse, onTask: (String) -> Unit) {
    val t = bundle.today
    val fed = t.feeds > 0
    val played = t.plays > 0
    val stroked = t.pets >= Pet.TASK_PETS
    val count = listOf(fed, played, stroked).count { it }
    CuteCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("今天的任務", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Pill("完成 $count / 3", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
        }
        Column {
            TaskRow("kibble", "有人餵${pet.name}吃飯", fed, if (fed) "${t.feeds} 次" else "去餵食") { onTask("feed") }
            TaskRow(if (pet.kind == Species.DOG) "ball" else "yarn", "陪牠玩", played,
                if (played) "${t.plays} 次" else "去陪玩") { onTask("play") }
            TaskRow("pet", "摸摸牠 ${Pet.TASK_PETS} 次", stroked, "${t.pets.coerceAtMost(Pet.TASK_PETS)}/${Pet.TASK_PETS}") { onTask("pet") }
        }
        TidyText(if (t.core().tasksDone) "今天的任務完成了！多了 ${Pet.TASK_BONUS} 成長值"
            else "兩人一起完成三項任務，可獲得 ${Pet.TASK_BONUS} 成長值。",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun TaskRow(icon: String, text: String, done: Boolean, count: String, onClick: () -> Unit) {
    val accent = if (done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
        .then(if (done) Modifier else Modifier.bouncyClick(onClick = onClick))
        .heightIn(min = 48.dp).padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CareIllustration(icon, Modifier.size(28.dp))
        TidyText(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(count, style = MaterialTheme.typography.labelMedium, color = accent)
        if (done) Icon(Icons.Rounded.CheckCircle, "已完成", Modifier.size(20.dp), tint = Cute.colors.good)
        else Icon(Icons.Rounded.ChevronRight, "待完成", Modifier.size(20.dp), tint = accent)
    }
}

/** 最近誰做了什麼 */
@Composable
private fun PetHistoryCard(s: AppState, pet: PetDto, bundle: PetResponse) {
    val rows = groupPetEvents(bundle.events).take(12)
    val now = rememberNow()
    CuteCard {
        SectionTitle("最近的照顧")
        rows.forEach { (e, n) ->
            val mine = e.userId == s.myId
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(10.dp).clip(RoundedCornerShape(50)).background(if (e.userId == null) Cute.colors.butter else if (mine) Cute.colors.me else Cute.colors.partner))
                Column(Modifier.weight(1f)) {
                    TidyText(petEventText(e, who(s, e.userId), pet.name, pet.kind) + if (n > 1) " ×$n" else "", style = MaterialTheme.typography.bodyMedium)
                    Text(Fmt.rel(e.time, now), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                val xp = if (n > 1) null else e.xp.takeIf { it > 0 }
                if (xp != null) Pill("+$xp", Cute.colors.butter.copy(alpha = 0.35f))
            }
        }
    }
}
