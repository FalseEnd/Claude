package tw.xiaoliangkou.app.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import tw.xiaoliangkou.app.core.Calories
import tw.xiaoliangkou.app.data.AppState
import tw.xiaoliangkou.app.data.CalorieItem
import tw.xiaoliangkou.app.data.ProfileInfo
import tw.xiaoliangkou.app.ui.AppViewModel
import tw.xiaoliangkou.app.ui.Fmt
import tw.xiaoliangkou.app.ui.SheetSpec
import tw.xiaoliangkou.app.ui.components.ChoiceChip
import tw.xiaoliangkou.app.ui.components.CuteButton
import tw.xiaoliangkou.app.ui.components.CuteCard
import tw.xiaoliangkou.app.ui.components.CuteField
import tw.xiaoliangkou.app.ui.components.EmojiBubble
import tw.xiaoliangkou.app.ui.components.IllustratedIcon
import tw.xiaoliangkou.app.ui.components.Note
import tw.xiaoliangkou.app.ui.components.Pill
import tw.xiaoliangkou.app.ui.components.SectionTitle
import tw.xiaoliangkou.app.ui.components.SoftButton
import tw.xiaoliangkou.app.ui.components.TidyText
import tw.xiaoliangkou.app.ui.components.ToggleRow
import tw.xiaoliangkou.app.ui.components.bouncyClick
import tw.xiaoliangkou.app.ui.theme.Cute
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.Period
import java.time.YearMonth

private fun Int.kcal() = "%,d".format(this)

/** 日曆格子要畫的：自己那天吃了目標的幾成、有沒有超過（沒記是 null） */
internal fun calorieMark(s: AppState, day: LocalDate): Pair<Float, Boolean>? {
    if (!s.caloriesReady) return null
    val items = s.caloriesOn(s.myId, day)
    if (items.isEmpty()) return null
    val sum = Calories.summary(s.calorieGoal(s.myId, day), items.map { Calories.Entry(it.meal, it.name, it.kcal) })
    return sum.ratio to sum.over
}

/** 換月時載入那個月（含前後幾天）兩個人記的卡路里 */
@Composable
internal fun LoadCalories(s: AppState, vm: AppViewModel, month: YearMonth) {
    val repo by vm.repo.collectAsState()
    val ready = s.caloriesReady && s.me != null
    LaunchedEffect(repo, month, ready) {
        val r = repo ?: return@LaunchedEffect
        if (!ready) return@LaunchedEffect
        val first = month.atDay(1)
        val from = first.minusDays((first.dayOfWeek.value % 7).toLong())
        val to = from.plusDays(41)
        delay(300)
        try {
            withContext(Dispatchers.IO) { r.loadCalories(from, to) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // 載入失敗：畫面上就是還沒記，下次換月再試
        }
    }
}

/**
 * 日曆的「卡路里」：這天吃了多少、還能吃多少、每一餐記了什麼、另一半吃了多少、飲食建議、下一餐吃什麼。
 * [now] 是現在（測試換成固定的時間）
 */
@Composable
internal fun CalorieCard(s: AppState, vm: AppViewModel, day: LocalDate, sheet: (SheetSpec) -> Unit, now: LocalDateTime = LocalDateTime.now()) {
    if (s.newFeaturesOutdated) {
        CuteCard {
            CalorieHeader(null) {}
            TidyText("再更新一次資料庫就能記每天吃了多少、看飲食建議（我的 › Supabase 與帳號）",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    if (!s.caloriesReady || s.me == null) return
    val me = s.myId
    val items = s.caloriesOn(me, day)
    val goal = s.calorieGoal(me, day)
    val entries = items.map { Calories.Entry(it.meal, it.name, it.kcal) }
    val sum = Calories.summary(goal, entries)
    val w = Calories.whenOf(day, now.toLocalDate())
    CuteCard {
        CalorieHeader(goal) { sheet(SheetSpec.CalorieGoalEdit(day)) }
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(sum.eaten.kcal(), style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold))
            Text("／${sum.goal.kcal()} 大卡", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f).padding(bottom = 4.dp))
            Text(Calories.leftText(sum), style = MaterialTheme.typography.labelLarge, color = if (sum.over) Cute.colors.bad else MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(bottom = 4.dp))
        }
        CalorieBar(sum.ratio, sum.over, 12)
        Calories.meals.forEach { m ->
            MealRow(m, items.filter { it.meal == m.key }, sum.byMeal[m.key] ?: 0, { sheet(SheetSpec.CalorieAdd(day, m.key)) }) { item ->
                vm.act("刪掉了${item.name}") { it.deleteCalorie(item.id) }
            }
        }
        if (s.paired) PartnerCalories(s, day)
        val advice = Calories.advice(goal, entries, w, now.hour)
        if (advice.isNotEmpty()) {
            SectionTitle("飲食建議")
            advice.forEach { a ->
                Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    EmojiBubble(a.emoji, MaterialTheme.colorScheme.surfaceVariant, 36.dp)
                    Column(Modifier.weight(1f)) {
                        TidyText(a.title, style = MaterialTheme.typography.titleSmall)
                        TidyText(a.body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        if (w != Calories.When.PAST) {
            Calories.next(goal, entries, w, now.hour, day.toEpochDay().toInt())?.let { n -> NextMeal(vm, day, n) }
        }
        TidyText("熱量是一般份量的大概數字，給你心裡有個底，不是醫療建議。", style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun CalorieHeader(goal: Int?, editGoal: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        IllustratedIcon("🔥", Modifier.size(26.dp))
        Text("卡路里", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        Pill(
            if (goal != null) "目標 ${goal.kcal()}" else "設定目標", MaterialTheme.colorScheme.primaryContainer, icon = Icons.Rounded.Edit,
            modifier = Modifier.clip(RoundedCornerShape(50)).bouncyClick(onClick = editGoal)
                .semantics { contentDescription = if (goal != null) "每天的目標 ${goal.kcal()} 大卡，點一下修改" else "設定每天的目標" },
        )
    }
}

/** 吃了目標的幾成：超過變紅色 */
@Composable
internal fun CalorieBar(ratio: Float, over: Boolean, heightDp: Int) {
    val v by animateFloatAsState(ratio.coerceIn(0f, 1f), tween(600), label = "kcal")
    Box(Modifier.fillMaxWidth().height(heightDp.dp).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceVariant)) {
        Box(
            Modifier.fillMaxWidth(v).height(heightDp.dp).clip(RoundedCornerShape(50))
                .background(if (over) Brush.horizontalGradient(listOf(Cute.colors.peach, Cute.colors.bad)) else Brush.horizontalGradient(listOf(Cute.colors.mint, Cute.colors.butter))),
        )
    }
}

/** 一餐：標題、這餐多少大卡、加一筆；下面是記了的（點 × 刪掉） */
@Composable
private fun MealRow(m: Calories.Meal, items: List<CalorieItem>, total: Int, add: () -> Unit, delete: (CalorieItem) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IllustratedIcon(m.emoji, Modifier.size(24.dp))
            Text(m.label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            if (total > 0) Text("${total.kcal()} 大卡", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            IconButton(add, Modifier.size(36.dp)) { Icon(Icons.Rounded.Add, "記${m.label}") }
        }
        items.forEach { item ->
            Row(Modifier.padding(start = 32.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TidyText(item.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 1)
                Text(item.kcal.kcal(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                IconButton({ delete(item) }, Modifier.size(32.dp)) { Icon(Icons.Rounded.Close, "刪掉${item.name}", Modifier.size(16.dp)) }
            }
        }
    }
}

/** 另一半那天吃了多少（互相加油） */
@Composable
private fun PartnerCalories(s: AppState, day: LocalDate) {
    val pid = s.partner?.id ?: return
    val items = s.caloriesOn(pid, day)
    val goal = s.calorieGoal(pid, day)
    if (items.isEmpty() && goal == null) return
    val sum = Calories.summary(goal, items.map { Calories.Entry(it.meal, it.name, it.kcal) })
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Cute.colors.partnerSoft.copy(alpha = .5f)).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(s.partnerName, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text(if (items.isEmpty()) "這天還沒記" else "${sum.eaten.kcal()}／${sum.goal.kcal()} 大卡", style = MaterialTheme.typography.labelLarge)
        }
        if (items.isNotEmpty()) {
            CalorieBar(sum.ratio, sum.over, 6)
            TidyText(items.joinToString("、") { it.name }, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
        }
    }
}

/** 下一餐吃什麼：推薦的搭配，點「記下」整組記進那一餐 */
@Composable
private fun NextMeal(vm: AppViewModel, day: LocalDate, n: Calories.Next) {
    SectionTitle(
        "${if (n.late) "宵夜" else n.meal.label}可以吃",
        trailing = if (n.late || n.budget <= 0) "清淡一點" else "大約 ${n.budget.kcal()} 大卡",
    )
    n.plans.forEach { plan ->
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .6f)).padding(10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            EmojiBubble(plan.emoji, Cute.colors.card, 36.dp)
            Column(Modifier.weight(1f)) {
                TidyText(plan.name, style = MaterialTheme.typography.titleSmall)
                Text("${plan.kcal.kcal()} 大卡", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            SoftButton("記下", small = true) {
                vm.act("記下了，${n.meal.label}吃${plan.name}") { r -> plan.foods.forEach { f -> r.addCalorie(day, n.meal.key, f.name, f.kcal) } }
            }
        }
    }
}

// ---------------------------------------------------------------- 記一筆

/** 記吃了什麼：常吃的點一下就記，沒有的自己打名字和大卡 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CalorieAddSheet(vm: AppViewModel, day: LocalDate, meal: String, close: () -> Unit) {
    var m by remember { mutableStateOf(meal) }
    var name by remember { mutableStateOf("") }
    var kcal by remember { mutableStateOf("") }
    var more by remember { mutableStateOf(false) }
    val n = kcal.toIntOrNull()
    val nameOk = name.isNotBlank() && Calories.nameLength(name) <= Calories.NAME_MAX
    val kcalOk = n != null && n in 1..Calories.ITEM_MAX
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("記下 ${Fmt.dayLabel(day)} 吃的", style = MaterialTheme.typography.titleLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Calories.meals.forEach { x -> ChoiceChip(x.label, m == x.key, x.emoji) { m = x.key } }
        }
        Text("常吃的（點一下就記下來）", style = MaterialTheme.typography.labelLarge)
        val quick = Calories.quick(m)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            (if (more) quick else quick.take(12)).forEach { f ->
                ChoiceChip("${f.name} ${f.kcal}", false, f.emoji) {
                    vm.act("記下了 ${f.name}") { it.addCalorie(day, m, f.name, f.kcal) }
                }
            }
            if (!more && quick.size > 12) ChoiceChip("更多…", false) { more = true }
        }
        CuteField(name, { v ->
            name = v
            // 打的剛好是清單上的：熱量幫你填
            if (kcal.isEmpty()) Calories.food(v)?.let { kcal = it.kcal.toString() }
        }, "吃了什麼", placeholder = "例如：媽媽煮的咖哩", isError = name.isNotBlank() && !nameOk,
            supporting = if (name.isNotBlank() && !nameOk) "最多 ${Calories.NAME_MAX} 個字" else null)
        CuteField(kcal, { v -> kcal = v.filter { it.isDigit() }.take(4) }, "大卡", keyboard = KeyboardType.Number,
            isError = kcal.isNotEmpty() && !kcalOk, supporting = "不知道的話估一個大概就好（1～${Calories.ITEM_MAX.kcal()}）")
        CuteButton("記下來", Modifier.fillMaxWidth(), enabled = nameOk && kcalOk && !vm.busy) {
            val text = name.trim()
            vm.act("記下了 $text", onDone = { name = ""; kcal = "" }) { it.addCalorie(day, m, text, n!!) }
        }
        SoftButton("好了", Modifier.fillMaxWidth()) { close() }
    }
}

// ---------------------------------------------------------------- 每天的目標

/** 設定每天的目標：常用的幾個、自己打，或依身高體重算（生日、身高、體重先用「我的資料」填的） */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CalorieGoalSheet(s: AppState, vm: AppViewModel, day: LocalDate, close: () -> Unit) {
    val me = s.myId
    val cur = s.calorieGoal(me, day)
    val setHere = s.calorieGoals.any { it.userId == me && it.fromDay == day.toString() }
    val info = s.me?.info
    var text by remember { mutableStateOf(cur?.toString() ?: "") }
    var calc by remember { mutableStateOf(false) }
    var male by remember { mutableStateOf(false) }
    var age by remember {
        mutableStateOf(s.me?.birthday?.let { b -> runCatching { Period.between(LocalDate.parse(b), LocalDate.now()).years.toString() }.getOrNull() } ?: "")
    }
    var height by remember { mutableStateOf(info?.let { ProfileInfo.text(it, ProfileInfo.HEIGHT) } ?: "") }
    var weight by remember { mutableStateOf(info?.let { ProfileInfo.text(it, ProfileInfo.WEIGHT) } ?: "") }
    var activity by remember { mutableStateOf(Calories.Activity.LIGHT) }
    var aim by remember { mutableStateOf(Calories.Aim.KEEP) }
    val n = text.toIntOrNull()
    val ok = n != null && n in Calories.GOAL_MIN..Calories.GOAL_MAX
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("每天的目標", style = MaterialTheme.typography.titleLarge)
        TidyText("從 ${day.monthValue}/${day.dayOfMonth} 開始，到下次改之前每天都是這個目標。${s.partnerName} 也看得到。",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Calories.goalPresets.forEach { g -> ChoiceChip(g.kcal(), text == "$g") { text = "$g" } }
        }
        CuteField(text, { v -> text = v.filter { it.isDigit() }.take(4) }, "每天幾大卡", keyboard = KeyboardType.Number, isError = text.isNotEmpty() && !ok,
            supporting = "${Calories.GOAL_MIN}～${Calories.GOAL_MAX.kcal()}；一般成年女性大約 1,600～2,000、男性 2,000～2,600")
        ToggleRow("依身高體重幫我算", calc, emoji = "⚖️") { calc = it }
        if (calc) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ChoiceChip("女生", !male) { male = false }
                ChoiceChip("男生", male) { male = true }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CuteField(age, { v -> age = v.filter { it.isDigit() }.take(3) }, "年齡", Modifier.weight(1f), keyboard = KeyboardType.Number)
                CuteField(height, { v -> height = v.filter { it.isDigit() || it == '.' }.take(5) }, "身高 cm", Modifier.weight(1f), keyboard = KeyboardType.Decimal)
                CuteField(weight, { v -> weight = v.filter { it.isDigit() || it == '.' }.take(5) }, "體重 kg", Modifier.weight(1f), keyboard = KeyboardType.Decimal)
            }
            Text("平常的活動量", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Calories.Activity.entries.forEach { a -> ChoiceChip(a.label, activity == a) { activity = a } }
            }
            Text("想要", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Calories.Aim.entries.forEach { a -> ChoiceChip(a.label, aim == a) { aim = a } }
            }
            val h = height.toDoubleOrNull()
            val kg = weight.toDoubleOrNull()
            val rec = if (h != null && kg != null) age.toIntOrNull()?.let { Calories.recommend(male, it, h, kg, activity, aim) } else null
            if (rec != null) {
                val bmi = Calories.bmi(h!!, kg!!)
                Note("建議每天 ${rec.kcal()} 大卡（BMI ${"%.1f".format(bmi)}，${Calories.bmiText(bmi)}）", "💡", Cute.colors.mint.copy(alpha = .25f))
                SoftButton("用 ${rec.kcal()} 大卡", Modifier.fillMaxWidth()) { text = "$rec" }
            } else {
                TidyText("填好年齡、身高、體重就會算給你", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        CuteButton("儲存", Modifier.fillMaxWidth(), enabled = ok && !vm.busy) {
            vm.act("目標設好了", onDone = close) { it.setCalorieGoal(day, n!!) }
        }
        if (setHere) SoftButton("拿掉這天設的目標", Modifier.fillMaxWidth(), icon = Icons.Rounded.Delete) {
            vm.act("拿掉了", onDone = close) { it.setCalorieGoal(day, null) }
        }
    }
}
