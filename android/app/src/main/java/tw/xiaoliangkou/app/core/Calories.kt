package tw.xiaoliangkou.app.core

import java.time.LocalDate
import kotlin.math.roundToInt

/**
 * 日曆的卡路里：常見的台灣食物、每天的飲食建議、下一餐吃什麼、依身高體重算的目標。
 * 全部在手機上算（資料庫只存記了什麼和目標，見 supabase/migrations/20261130000014_calories.sql）。
 * 熱量是一般份量的大概數字，給「心裡有個底」用，不是營養師的建議。
 */
object Calories {
    /** 一餐：[share] 是一天的目標大概分給這餐多少 */
    data class Meal(val key: String, val label: String, val emoji: String, val share: Double)

    val meals = listOf(
        Meal("breakfast", "早餐", "🍳", 0.25),
        Meal("lunch", "午餐", "🍱", 0.35),
        Meal("dinner", "晚餐", "🍲", 0.30),
        Meal("snack", "點心", "🍪", 0.10),
    )

    fun meal(key: String?) = meals.firstOrNull { it.key == key } ?: meals.last()

    const val GOAL_MIN = 800
    const val GOAL_MAX = 5000
    const val ITEM_MAX = 5000
    const val NAME_MAX = 30
    /** 還沒設定目標時先用這個算 */
    const val DEFAULT_GOAL = 2000
    val goalPresets = listOf(1200, 1500, 1800, 2000, 2200, 2500)
    /** 走一步大概消耗的熱量（成人，一般速度） */
    const val STEP_KCAL = 0.04

    enum class Tag { PROTEIN, VEG, FRUIT, STAPLE, FRIED, SUGARY, LIGHT }

    /** 一樣常見的食物：[meals] 是適合哪幾餐（快速選單用） */
    data class Food(val name: String, val kcal: Int, val emoji: String, val meals: Set<String>, val tags: Set<Tag>)

    private const val B = "breakfast"
    private const val L = "lunch"
    private const val D = "dinner"
    private const val S = "snack"
    private val MAIN = setOf(L, D)
    private fun f(name: String, kcal: Int, emoji: String, meals: Set<String>, vararg tags: Tag) = Food(name, kcal, emoji, meals, tags.toSet())

    val foods = listOf(
        // 早餐
        f("蛋餅", 260, "🥞", setOf(B), Tag.STAPLE, Tag.PROTEIN),
        f("起司蛋餅", 330, "🥞", setOf(B), Tag.STAPLE, Tag.PROTEIN),
        f("煎蘿蔔糕", 280, "🍘", setOf(B), Tag.STAPLE),
        f("饅頭夾蛋", 330, "🥯", setOf(B), Tag.STAPLE, Tag.PROTEIN),
        f("燒餅油條", 480, "🥖", setOf(B), Tag.STAPLE, Tag.FRIED),
        f("飯糰", 450, "🍙", setOf(B), Tag.STAPLE, Tag.FRIED),
        f("火腿蛋三明治", 280, "🥪", setOf(B), Tag.STAPLE, Tag.PROTEIN),
        f("鐵板麵", 450, "🍝", setOf(B), Tag.STAPLE),
        f("燕麥粥", 150, "🥣", setOf(B), Tag.STAPLE, Tag.LIGHT),
        f("地瓜", 130, "🍠", setOf(B, S), Tag.STAPLE, Tag.LIGHT),
        f("茶葉蛋", 75, "🥚", setOf(B, S), Tag.PROTEIN, Tag.LIGHT),
        f("水煮蛋", 70, "🥚", setOf(B, S), Tag.PROTEIN, Tag.LIGHT),
        f("無糖豆漿", 120, "🥛", setOf(B, S), Tag.PROTEIN, Tag.LIGHT),
        f("含糖豆漿", 200, "🥛", setOf(B), Tag.PROTEIN, Tag.SUGARY),
        f("鮮奶", 150, "🥛", setOf(B, S), Tag.PROTEIN),
        f("美式咖啡", 10, "☕", setOf(B, S), Tag.LIGHT),
        f("拿鐵", 150, "☕", setOf(B, S), Tag.PROTEIN),
        f("無糖優格", 100, "🥄", setOf(B, S), Tag.PROTEIN, Tag.LIGHT),
        f("香蕉", 90, "🍌", setOf(B, S), Tag.FRUIT, Tag.LIGHT),
        // 午餐、晚餐
        f("白飯", 280, "🍚", MAIN, Tag.STAPLE),
        f("糙米飯", 260, "🍚", MAIN, Tag.STAPLE),
        f("雞腿便當", 800, "🍱", MAIN, Tag.STAPLE, Tag.PROTEIN, Tag.FRIED),
        f("排骨便當", 850, "🍱", MAIN, Tag.STAPLE, Tag.PROTEIN, Tag.FRIED),
        f("雞胸肉便當", 550, "🍱", MAIN, Tag.STAPLE, Tag.PROTEIN, Tag.VEG),
        f("滷肉飯", 350, "🍚", MAIN, Tag.STAPLE),
        f("雞肉飯", 300, "🍚", MAIN, Tag.STAPLE, Tag.PROTEIN),
        f("牛肉麵", 650, "🍜", MAIN, Tag.STAPLE, Tag.PROTEIN),
        f("陽春麵", 350, "🍜", MAIN, Tag.STAPLE),
        f("乾麵", 450, "🍜", MAIN, Tag.STAPLE),
        f("水餃 10 顆", 500, "🥟", MAIN, Tag.STAPLE, Tag.PROTEIN),
        f("鍋貼 10 顆", 600, "🥟", MAIN, Tag.STAPLE, Tag.FRIED),
        f("炒飯", 650, "🍛", MAIN, Tag.STAPLE),
        f("咖哩飯", 750, "🍛", MAIN, Tag.STAPLE),
        f("義大利麵", 650, "🍝", MAIN, Tag.STAPLE),
        f("拉麵", 700, "🍜", MAIN, Tag.STAPLE, Tag.PROTEIN),
        f("壽司 8 個", 400, "🍣", MAIN, Tag.STAPLE, Tag.PROTEIN),
        f("火鍋一人份", 900, "🍲", MAIN, Tag.PROTEIN, Tag.VEG),
        f("滷味", 450, "🍢", setOf(L, D, S), Tag.PROTEIN, Tag.VEG),
        f("漢堡", 500, "🍔", MAIN, Tag.STAPLE, Tag.PROTEIN, Tag.FRIED),
        f("披薩一片", 300, "🍕", setOf(L, D, S), Tag.STAPLE),
        f("雞排", 650, "🍗", setOf(L, D, S), Tag.PROTEIN, Tag.FRIED),
        f("鹽酥雞", 700, "🍗", setOf(D, S), Tag.PROTEIN, Tag.FRIED),
        f("烤雞腿（去皮）", 250, "🍗", MAIN, Tag.PROTEIN, Tag.LIGHT),
        f("清蒸魚", 250, "🐟", MAIN, Tag.PROTEIN, Tag.LIGHT),
        f("鮭魚", 300, "🐟", MAIN, Tag.PROTEIN),
        f("豆腐", 120, "🧈", MAIN, Tag.PROTEIN, Tag.LIGHT),
        f("燙青菜", 80, "🥬", MAIN, Tag.VEG, Tag.LIGHT),
        f("雞胸肉沙拉", 300, "🥗", setOf(L, D), Tag.PROTEIN, Tag.VEG, Tag.LIGHT),
        f("生菜沙拉", 120, "🥗", MAIN, Tag.VEG, Tag.LIGHT),
        f("蔬菜湯", 80, "🥣", MAIN, Tag.VEG, Tag.LIGHT),
        f("味噌湯", 60, "🥣", MAIN, Tag.LIGHT),
        f("茶碗蒸", 80, "🍮", setOf(L, D, S), Tag.PROTEIN, Tag.LIGHT),
        // 點心、飲料
        f("珍珠奶茶（全糖）", 650, "🧋", setOf(S), Tag.SUGARY),
        f("珍珠奶茶（微糖）", 450, "🧋", setOf(S), Tag.SUGARY),
        f("手搖飲（半糖）", 250, "🥤", setOf(S), Tag.SUGARY),
        f("無糖茶", 5, "🍵", setOf(S, B), Tag.LIGHT),
        f("可樂", 140, "🥤", setOf(S), Tag.SUGARY),
        f("蛋糕一片", 350, "🍰", setOf(S), Tag.SUGARY),
        f("冰淇淋", 200, "🍨", setOf(S), Tag.SUGARY),
        f("巧克力", 250, "🍫", setOf(S), Tag.SUGARY),
        f("洋芋片", 300, "🥔", setOf(S), Tag.FRIED),
        f("雞蛋糕", 250, "🧇", setOf(S), Tag.SUGARY),
        f("豆花", 250, "🍮", setOf(S), Tag.PROTEIN, Tag.SUGARY),
        f("堅果一小把", 170, "🥜", setOf(S), Tag.PROTEIN),
        f("芭樂", 70, "🍐", setOf(S), Tag.FRUIT, Tag.LIGHT),
        f("蘋果", 80, "🍎", setOf(S), Tag.FRUIT, Tag.LIGHT),
        f("啤酒", 150, "🍺", setOf(S, D)),
    )

    fun food(name: String?) = foods.firstOrNull { it.name == name?.trim() }

    /** 快速選單：這餐常吃的 */
    fun quick(meal: String): List<Food> = foods.filter { meal in it.meals }

    /** 沒在清單上的，從名字猜是什麼（含糖飲料、炸的、蔬菜、蛋白質、水果） */
    fun tagsOf(name: String): Set<Tag> {
        food(name)?.let { return it.tags }
        val n = name.trim()
        val out = mutableSetOf<Tag>()
        fun has(vararg words: String) = words.any { n.contains(it) }
        if (has("無糖", "零卡")) out += Tag.LIGHT
        else if (has("奶茶", "珍奶", "珍珠", "可樂", "汽水", "全糖", "半糖", "少糖", "果汁", "手搖", "蛋糕", "甜點", "冰淇淋", "巧克力", "餅乾", "甜甜圈", "布丁")) {
            out += Tag.SUGARY
        }
        if (has("炸", "酥", "雞排", "薯條", "油條", "鍋貼", "天婦羅")) out += Tag.FRIED
        if (has("菜", "沙拉", "蔬", "菇", "花椰", "瓜", "筍")) out += Tag.VEG
        if (has("蛋", "雞", "豬", "牛", "魚", "蝦", "豆腐", "豆漿", "肉", "鮭", "鮪", "鮮奶", "優格", "起司", "羊")) out += Tag.PROTEIN
        if (has("香蕉", "蘋果", "芭樂", "橘", "莓", "西瓜", "葡萄", "奇異果", "水果")) out += Tag.FRUIT
        if (has("飯", "麵", "粥", "吐司", "麵包", "饅頭", "餅", "地瓜", "飯糰")) out += Tag.STAPLE
        return out
    }

    /** 記的一筆（和資料庫的 calorie_items 一樣，只留算建議要的） */
    data class Entry(val meal: String, val name: String, val kcal: Int)

    /** 一天的總結：[goalSet] 是有沒有設定目標（沒有就用 [DEFAULT_GOAL] 算） */
    data class Summary(val goal: Int, val goalSet: Boolean, val eaten: Int, val byMeal: Map<String, Int>) {
        val left get() = goal - eaten
        val over get() = eaten > goal
        val ratio get() = if (goal <= 0) 0f else eaten.toFloat() / goal
    }

    fun summary(goal: Int?, entries: List<Entry>) = Summary(
        goal = goal ?: DEFAULT_GOAL,
        goalSet = goal != null,
        eaten = entries.sumOf { it.kcal },
        byMeal = meals.associate { m -> m.key to entries.filter { it.meal == m.key }.sumOf { it.kcal } },
    )

    /** 一則飲食建議 */
    data class Advice(val emoji: String, val title: String, val body: String)

    /** 哪一天：[hour] 是今天現在幾點（不是今天是 null） */
    enum class When { PAST, TODAY, FUTURE }

    fun whenOf(day: LocalDate, today: LocalDate) = when {
        day.isBefore(today) -> When.PAST
        day.isAfter(today) -> When.FUTURE
        else -> When.TODAY
    }

    /** 多吃的熱量要走幾步（四捨五入到 500 步） */
    fun stepsFor(kcal: Int): Int = ((kcal / STEP_KCAL) / 500.0).roundToInt() * 500

    private fun Int.fmt() = "%,d".format(this)

    /**
     * 這天的飲食建議（最重要的在前，最多 [max] 則）：吃太多、吃太少、含糖飲料、炸物、蔬菜、蛋白質、早餐、宵夜…
     * [hour] 是今天現在幾點（看別天時沒用）
     */
    fun advice(goal: Int?, entries: List<Entry>, w: When, hour: Int, max: Int = 4): List<Advice> {
        val s = summary(goal, entries)
        val out = mutableListOf<Advice>()
        val tags = entries.map { it to tagsOf(it.name) }
        fun any(t: Tag) = tags.any { t in it.second }
        val late = w == When.PAST || (w == When.TODAY && hour >= 20)
        val logged = { m: String -> entries.any { it.meal == m } }

        if (entries.isEmpty()) {
            out += when (w) {
                When.PAST -> Advice("📝", "這天沒有記錄", "補記一下吃了什麼，就能看到這天吃得怎麼樣")
                When.FUTURE -> Advice("🗓️", "先想想這天要吃什麼", "可以先記下打算吃的，到時候就知道還能吃多少")
                When.TODAY -> Advice("📝", "還沒記今天吃了什麼", "記下每一餐，就能算出還能吃多少、下一餐吃什麼剛剛好")
            }
            if (!s.goalSet) out += noGoal()
            return out.take(max)
        }

        if (s.over) {
            val extra = s.eaten - s.goal
            out += Advice(
                "⚖️", "比目標多了 ${extra.fmt()} 大卡",
                "偶爾一天吃多沒關係。${if (w == When.PAST) "隔天" else "明天"}多走大約 ${stepsFor(extra).fmt()} 步，或少喝一杯含糖飲料就能補回來",
            )
        } else if (s.left <= 150 && s.ratio >= 0.85f && w != When.PAST) {
            out += Advice("🎯", "差不多吃到目標了", "還餓的話選燙青菜、無糖茶、茶葉蛋這些低熱量的")
        } else if (late && s.ratio < 0.6f) {
            out += Advice("🥺", if (w == When.PAST) "這天吃得有點少" else "今天吃得有點少",
                "只吃了目標的 ${(s.ratio * 100).roundToInt()}%。吃太少容易累、隔天更想吃，三餐都要有一點蛋白質")
        }

        val sugary = tags.filter { Tag.SUGARY in it.second }.sumOf { it.first.kcal }
        if (sugary >= 200) {
            out += Advice("🧋", "甜的吃了 ${sugary.fmt()} 大卡", "手搖飲改成微糖或無糖，一杯就能少 100～300 大卡；甜點和另一半分著吃也很好")
        }
        val fried = tags.filter { Tag.FRIED in it.second }
        if (fried.size >= 2 || (fried.isNotEmpty() && fried.sumOf { it.first.kcal } >= s.eaten * 0.35)) {
            out += Advice("🍗", "炸的吃得比較多", "炸物的熱量和油都高，下一餐換成滷的、烤的或清蒸的")
        }
        val dinnerTime = w == When.PAST || logged(D) || (w == When.TODAY && hour >= 17)
        if (!any(Tag.VEG) && dinnerTime) {
            out += Advice("🥬", if (w == When.PAST) "這天好像沒吃到蔬菜" else "今天還沒吃到蔬菜",
                "加一份燙青菜（大約 80 大卡）或蔬菜湯，飽足感好很多")
        }
        if (!any(Tag.PROTEIN) && entries.size >= 2) {
            out += Advice("🥚", "蛋白質少了一點", "加一顆茶葉蛋、一杯無糖豆漿或一塊豆腐，比較不容易餓")
        }
        if (w == When.TODAY && hour >= 11 && !logged(B)) {
            out += Advice("🍳", "早餐沒有記", "沒吃早餐中午容易吃多。明天可以試試茶葉蛋配無糖豆漿（大約 200 大卡）")
        }
        if (w == When.TODAY && hour >= 21 && !s.over) {
            out += Advice("🌙", "晚上了", "睡前三小時盡量別吃東西；真的餓就喝杯溫鮮奶或無糖豆漿")
        }
        if (late && !s.over && s.ratio >= 0.8f && any(Tag.VEG) && any(Tag.PROTEIN) && sugary < 200 && fried.isEmpty()) {
            out.add(0, Advice("👏", "吃得剛剛好", "熱量剛好，蔬菜和蛋白質都有，繼續保持！"))
        }
        // 沒有要注意的：鼓勵一下
        if (out.isEmpty()) {
            out += if (w == When.PAST) Advice("👍", "這天吃得還不錯", "熱量在目標內，沒有太多甜的、炸的")
            else Advice("👍", "目前吃得不錯", "${leftText(s)}，看看下面推薦的下一餐")
        }
        if (!s.goalSet) out += noGoal()
        return out.take(max)
    }

    private fun noGoal() = Advice("🎯", "還沒設定每天的目標", "先用 ${DEFAULT_GOAL.fmt()} 大卡算。按「目標」可以依身高體重算出適合你的")

    /** 一個搭配：例如茶葉蛋＋無糖豆漿＋地瓜 */
    data class Plan(val foods: List<Food>) {
        val kcal get() = foods.sumOf { it.kcal }
        val name get() = foods.joinToString(" ＋ ") { it.name }
        val emoji get() = foods.first().emoji
    }

    private fun plan(vararg names: String) = Plan(names.map { n -> food(n) ?: error("沒有 $n") })

    /** 各餐推薦的搭配（偏均衡：有蛋白質、有菜） */
    val plans: Map<String, List<Plan>> by lazy {
        mapOf(
            B to listOf(
                plan("茶葉蛋", "無糖豆漿", "地瓜"),
                plan("蛋餅", "無糖豆漿"),
                plan("燕麥粥", "水煮蛋", "香蕉"),
                plan("火腿蛋三明治", "鮮奶"),
                plan("無糖優格", "香蕉", "堅果一小把"),
                plan("饅頭夾蛋", "美式咖啡"),
                plan("水煮蛋", "美式咖啡", "香蕉"),
            ),
            L to listOf(
                plan("雞胸肉便當"),
                plan("雞肉飯", "燙青菜", "味噌湯"),
                plan("滷味"),
                plan("水餃 10 顆", "蔬菜湯"),
                plan("鮭魚", "糙米飯", "燙青菜"),
                plan("牛肉麵", "燙青菜"),
                plan("雞胸肉沙拉", "地瓜"),
                plan("清蒸魚", "白飯", "燙青菜"),
                plan("陽春麵", "茶葉蛋", "燙青菜"),
                plan("壽司 8 個", "味噌湯"),
                plan("豆腐", "燙青菜", "糙米飯"),
            ),
            S to listOf(
                plan("無糖優格"),
                plan("芭樂"),
                plan("茶葉蛋"),
                plan("堅果一小把"),
                plan("無糖豆漿"),
                plan("地瓜"),
                plan("蘋果", "無糖茶"),
            ),
        ).let { it + (D to it.getValue(L)) }
    }

    /** 宵夜：很晚了，只推薦輕的 */
    private val latePlans by lazy { listOf(plan("鮮奶"), plan("無糖豆漿"), plan("茶碗蒸"), plan("燙青菜")) }

    /** 下一餐的建議：哪一餐、這餐大概吃多少、推薦的搭配；[late] 是宵夜（只推薦輕的） */
    data class Next(val meal: Meal, val budget: Int, val plans: List<Plan>, val late: Boolean = false)

    /**
     * 下一餐吃什麼：今天看現在幾點（還沒記的那餐），別天看還沒記的第一餐；這天都記了是 null。
     * 這餐的份量＝剩下的熱量照比例分給還沒吃的幾餐。[seed] 讓每天推薦的不一樣（同一天都一樣）
     */
    fun next(goal: Int?, entries: List<Entry>, w: When, hour: Int, seed: Int): Next? {
        val s = summary(goal, entries)
        val logged = entries.map { it.meal }.toSet()
        val order = listOf(B, L, S, D)
        val late = w == When.TODAY && hour >= 21
        val key = when {
            late -> S
            w == When.TODAY -> {
                val now = when { hour < 10 -> B; hour < 14 -> L; hour < 17 -> S; else -> D }
                order.drop(order.indexOf(now)).firstOrNull { it !in logged || it == S && now == S } ?: return null
            }
            else -> listOf(B, L, D).firstOrNull { it !in logged } ?: return null
        }
        val m = meal(key)
        val rest = meals.filter { it.key == key || (it.key !in logged && order.indexOf(it.key) > order.indexOf(key)) }
        val shareLeft = rest.sumOf { it.share }.coerceAtLeast(m.share)
        val budget = if (s.left <= 0) 0 else (s.left * m.share / shareLeft).roundToInt()
        val pool = if (late || budget < 150) latePlans else plans.getValue(key)
        // 放得下的搭配裡，挑最接近這餐份量的五個，再依日子輪流推薦三個
        val target = maxOf(budget, 150) * .85
        val fit = pool.filter { it.kcal <= maxOf(budget, 150) * 1.1 }.sortedBy { kotlin.math.abs(it.kcal - target) }.take(5)
        val picked = if (fit.isEmpty()) pool.sortedBy { it.kcal }.take(2) else {
            val start = Math.floorMod(seed, fit.size)
            (fit.drop(start) + fit.take(start)).take(3)
        }
        return Next(m, budget, picked.sortedByDescending { it.kcal }, late || budget < 150)
    }

    // ---------------------------------------------------------------- 依身高體重算目標

    /** 平常的活動量 */
    enum class Activity(val label: String, val factor: Double) {
        SITTING("幾乎都坐著", 1.2), LIGHT("每週運動 1～3 天", 1.375), MODERATE("每週運動 3～5 天", 1.55), ACTIVE("每天運動", 1.725)
    }

    /** 想要：瘦一點、維持、增重 */
    enum class Aim(val label: String, val delta: Int) { LOSE("瘦一點", -500), KEEP("維持", 0), GAIN("增重", 300) }

    /** 基礎代謝（Mifflin-St Jeor） */
    fun bmr(male: Boolean, age: Int, heightCm: Double, weightKg: Double): Double =
        10 * weightKg + 6.25 * heightCm - 5 * age + if (male) 5 else -161

    /** 一天消耗的熱量 */
    fun tdee(male: Boolean, age: Int, heightCm: Double, weightKg: Double, activity: Activity) =
        bmr(male, age, heightCm, weightKg) * activity.factor

    /**
     * 建議的目標：消耗的熱量 ± 想要的；瘦一點時不低於基礎代謝和 1,200（女）／1,500（男）大卡。
     * 四捨五入到 50，範圍 [GOAL_MIN]～[GOAL_MAX]。資料不合理是 null
     */
    fun recommend(male: Boolean, age: Int, heightCm: Double, weightKg: Double, activity: Activity, aim: Aim): Int? {
        if (age !in 12..100 || heightCm !in 120.0..230.0 || weightKg !in 30.0..250.0) return null
        val base = bmr(male, age, heightCm, weightKg)
        var kcal = tdee(male, age, heightCm, weightKg, activity) + aim.delta
        if (aim == Aim.LOSE) kcal = maxOf(kcal, base, if (male) 1500.0 else 1200.0)
        return ((kcal / 50).roundToInt() * 50).coerceIn(GOAL_MIN, GOAL_MAX)
    }

    /** BMI 和說明 */
    fun bmi(heightCm: Double, weightKg: Double): Double = weightKg / ((heightCm / 100) * (heightCm / 100))

    fun bmiText(bmi: Double) = when {
        bmi < 18.5 -> "體重過輕"
        bmi < 24 -> "健康體重"
        bmi < 27 -> "過重"
        else -> "肥胖"
    }

    /** 名字的長度（和資料庫的 char_length 一樣算字，emoji 算一個） */
    fun nameLength(name: String) = name.trim().let { it.codePointCount(0, it.length) }

    /** 差多少：「還能吃 650 大卡」「多了 120 大卡」 */
    fun leftText(s: Summary) = if (s.over) "多了 ${(s.eaten - s.goal).fmt()} 大卡" else "還能吃 ${s.left.fmt()} 大卡"

    fun kcalText(n: Int) = "${n.fmt()} 大卡"
}
