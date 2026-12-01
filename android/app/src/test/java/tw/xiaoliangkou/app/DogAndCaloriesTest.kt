package tw.xiaoliangkou.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import tw.xiaoliangkou.app.core.Calories
import tw.xiaoliangkou.app.core.Calories.Entry
import tw.xiaoliangkou.app.core.Calories.When
import tw.xiaoliangkou.app.core.Pet
import tw.xiaoliangkou.app.core.Pet.Species
import tw.xiaoliangkou.app.ui.components.DogEar
import tw.xiaoliangkou.app.ui.components.dogLook
import tw.xiaoliangkou.app.ui.components.dogLooks
import java.time.Instant
import java.time.LocalDate

/**
 * 狗狗的規則（和資料庫 supabase/migrations/20261130000013_dogs.sql 一樣）、混種的樣子；
 * 卡路里的飲食建議、下一餐、依身高體重算的目標
 */
class DogAndCaloriesTest {
    private val sql by lazy { java.io.File("../../supabase/setup.sql").readText() }
    private val t0 = Instant.parse("2026-11-30T04:00:00Z")

    // ================================================================ 狗狗

    /** 品種和資料庫的 dog_breeds() 一樣，每一種都畫得出來 */
    @Test fun breedsMatchTheDatabase() {
        val body = sql.substringAfterLast("create or replace function public.dog_breeds()").substringAfter("array[").substringBefore("]")
        val keys = Regex("'([^']*)'").findAll(body).map { it.groupValues[1] }.toList()
        assertEquals(Pet.dogBreeds.map { it.key }, keys)
        assertEquals(15, Pet.dogBreeds.size)
        assertEquals(Pet.dogBreeds.size, Pet.dogBreeds.map { it.label }.toSet().size)
        assertEquals(Pet.dogBreeds.map { it.key }.toSet(), dogLooks.keys)
    }

    /** 食物、玩具的數字和資料庫的 VALUES 一樣（狗狗的和小貓的一一對應） */
    @Test fun itemsMatchTheDatabase() {
        val action = sql.substringAfterLast("create or replace function public.app_pet_action(")
        fun values(key: String): List<Int> {
            val m = Regex("""\('$key', (-?\d+), (-?\d+)(?:, (-?\d+))?, (-?\d+)\)""").find(action) ?: error("SQL 沒有 $key")
            return m.groupValues.drop(1).filter { it.isNotEmpty() }.map { it.toInt() }
        }
        Pet.dogFoods.forEach { f -> assertEquals(f.key, listOf(f.fullness, f.happiness, f.xp), values(f.key)) }
        Pet.dogToys.forEach { t -> assertEquals(t.key, listOf(t.fullness, t.happiness, t.cleanliness, t.xp), values(t.key)) }
        Pet.dogFoods.zip(Pet.foods).forEach { (d, c) -> assertEquals(listOf(c.fullness, c.happiness, c.xp), listOf(d.fullness, d.happiness, d.xp)) }
        assertTrue(sql.contains("'大胖狗'") && sql.contains("'幼犬'") && sql.contains("'小奶狗'"))
    }

    @Test fun dogRules() {
        var s = Pet.newborn(t0, Species.DOG).copy(fullness = 50.0, happiness = 20.0)
        assertEquals("小奶狗", s.stage.label)
        var today = Pet.Today()
        repeat(3) {
            val o = Pet.act(s, today, "feed", "jerky")
            s = o.state; today = o.today
        }
        assertEquals(3, today.treats)
        val e = try { Pet.act(s, today, "feed", "jerky"); null } catch (x: Pet.Refused) { x }
        assertEquals("pet_treats", e?.code)
        assertEquals("肉乾今天給太多了，明天再給", e?.message)
        assertEquals("狗狗不吃小魚乾", "invalid_input", runCatching { Pet.act(s, today, "feed", "fish") }.exceptionOrNull()?.let { (it as Pet.Refused).code })
        assertEquals("狗狗不玩雷射筆", "invalid_input", runCatching { Pet.act(s, today, "play", "laser") }.exceptionOrNull()?.let { (it as Pet.Refused).code })
        assertEquals("小貓不散步", "invalid_input", runCatching { Pet.act(Pet.newborn(t0), today, "play", "walk") }.exceptionOrNull()?.let { (it as Pet.Refused).code })
        val walked = Pet.act(s, today, "play", "walk")
        assertEquals(8, walked.xp)
        val grown = Pet.act(s.copy(xp = 99), today, "pet", null)
        assertEquals("幼犬", grown.grewTo?.label)
        assertEquals("尾巴搖不停！最喜歡你們了", Pet.moodText(Pet.Mood.HAPPY, Species.DOG))
        assertEquals("好開心！最喜歡你們了", Pet.moodText(Pet.Mood.HAPPY, Species.CAT))
        assertEquals(Species.DOG, Species.of("dog"))
        assertEquals(Species.CAT, Species.of(null))
    }

    @Test fun mixedBreeds() {
        assertEquals("柴犬 × 臘腸犬", Pet.breedLabel("shiba", "dachshund"))
        assertEquals("柴臘", Pet.mixNickname("shiba", "dachshund"))
        assertEquals("柴犬", Pet.breedLabel("shiba", null))
        assertNull(Pet.mixNickname("shiba", null))
        assertNull("兩種一樣不算混種", Pet.mixNickname("shiba", "shiba"))
        assertTrue(Pet.validBreed("shiba", "dachshund"))
        assertFalse(Pet.validBreed("shiba", "shiba"))
        assertFalse(Pet.validBreed("shiba", "calico"))
        assertFalse(Pet.validBreed("orange", null))
        assertEquals("shiba+dachshund", Pet.breedText("shiba", "dachshund"))
        assertEquals("shiba" to "dachshund", Pet.parseBreedText("shiba+dachshund"))
        assertEquals("shiba" to null, Pet.parseBreedText("shiba"))
        assertEquals("柴犬 × 臘腸犬", Pet.kindLabel(Species.DOG, "shiba", "dachshund"))
        assertEquals("橘貓", Pet.kindLabel(Species.CAT, "orange"))

        // 混種的樣子：身形取一半（腿比柴犬短、身體比柴犬長），毛色以主要的品種為主，耳朵不一樣變成半立
        val shiba = dogLook("shiba", null)
        val dachs = dogLook("dachshund", null)
        val mix = dogLook("shiba", "dachshund")
        assertTrue(mix.legs < shiba.legs && mix.legs > dachs.legs)
        assertTrue(mix.body > shiba.body && mix.body < dachs.body)
        assertEquals(DogEar.FOLD, mix.ear)
        assertEquals(shiba.mask, mix.mask)
        assertEquals(shiba.tail, mix.tail)
        assertNotEquals("反過來混的毛色不一樣", mix.base, dogLook("dachshund", "shiba").base)
        assertEquals("不認得的混種就是純種", shiba, dogLook("shiba", "unicorn"))
    }

    // ================================================================ 卡路里

    @Test fun catalogIsSane() {
        assertEquals(1.0, Calories.meals.sumOf { it.share }, 1e-9)
        assertEquals(Calories.foods.size, Calories.foods.map { it.name }.toSet().size)
        Calories.foods.forEach {
            assertTrue(it.name, it.kcal in 1..Calories.ITEM_MAX)
            assertTrue(it.name, Calories.nameLength(it.name) <= Calories.NAME_MAX)
            assertTrue(it.name, it.meals.isNotEmpty())
        }
        // 每一餐都有快速選單，推薦的搭配都在清單上（plans 建立時會檢查）
        Calories.meals.forEach { m -> assertTrue(m.key, Calories.quick(m.key).size >= 5) }
        assertEquals(setOf("breakfast", "lunch", "dinner", "snack"), Calories.plans.keys)
        Calories.goalPresets.forEach { assertTrue(it in Calories.GOAL_MIN..Calories.GOAL_MAX) }
    }

    @Test fun guessesWhatFoodIs() {
        assertTrue(Calories.Tag.SUGARY in Calories.tagsOf("珍珠奶茶（全糖）"))
        assertTrue(Calories.Tag.SUGARY in Calories.tagsOf("50嵐四季春半糖"))
        assertFalse("無糖的不算", Calories.Tag.SUGARY in Calories.tagsOf("無糖綠茶"))
        assertTrue(Calories.Tag.FRIED in Calories.tagsOf("炸雞翅"))
        assertTrue(Calories.Tag.VEG in Calories.tagsOf("炒高麗菜"))
        assertTrue(Calories.Tag.PROTEIN in Calories.tagsOf("滷雞腿"))
        assertTrue(Calories.tagsOf("可頌").isEmpty())
    }

    @Test fun summaryAndGoal() {
        val e = listOf(Entry("breakfast", "蛋餅", 260), Entry("lunch", "雞腿便當", 800))
        val s = Calories.summary(1800, e)
        assertEquals(1060, s.eaten)
        assertEquals(740, s.left)
        assertFalse(s.over)
        assertEquals(800, s.byMeal["lunch"])
        assertEquals(0, s.byMeal["dinner"])
        assertEquals("還能吃 740 大卡", Calories.leftText(s))
        val none = Calories.summary(null, e)
        assertEquals(Calories.DEFAULT_GOAL, none.goal)
        assertFalse(none.goalSet)
        assertEquals("多了 260 大卡", Calories.leftText(Calories.summary(800, e)))
        assertEquals(7500, Calories.stepsFor(300))
        assertEquals(When.PAST, Calories.whenOf(LocalDate.of(2026, 11, 29), LocalDate.of(2026, 11, 30)))
        assertEquals(When.TODAY, Calories.whenOf(LocalDate.of(2026, 11, 30), LocalDate.of(2026, 11, 30)))
        assertEquals(When.FUTURE, Calories.whenOf(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 11, 30)))
    }

    private fun titles(goal: Int?, e: List<Entry>, w: When, hour: Int) = Calories.advice(goal, e, w, hour, max = 10).map { it.title }

    @Test fun advice() {
        assertEquals(listOf("還沒記今天吃了什麼"), titles(1800, emptyList(), When.TODAY, 9))
        assertEquals(listOf("還沒記今天吃了什麼", "還沒設定每天的目標"), titles(null, emptyList(), When.TODAY, 9))
        assertEquals(listOf("這天沒有記錄"), titles(1800, emptyList(), When.PAST, 9))

        // 吃太多：多走幾步就好；甜的、炸的
        val heavy = listOf(Entry("breakfast", "燒餅油條", 480), Entry("lunch", "排骨便當", 850), Entry("snack", "珍珠奶茶（全糖）", 650),
            Entry("dinner", "鹽酥雞", 700))
        val a = Calories.advice(1800, heavy, When.TODAY, 21, max = 10)
        assertEquals("比目標多了 880 大卡", a[0].title)
        assertTrue(a[0].body, a[0].body.contains("22,000 步"))
        assertTrue(a.any { it.title == "甜的吃了 650 大卡" })
        assertTrue(a.any { it.title == "炸的吃得比較多" })
        assertTrue(a.any { it.title == "今天還沒吃到蔬菜" })
        assertFalse("超過了不說晚上別吃", a.any { it.title == "晚上了" })

        // 吃太少（晚上 9 點只吃了一點）
        val light = listOf(Entry("breakfast", "美式咖啡", 10), Entry("lunch", "生菜沙拉", 120))
        val l = titles(1800, light, When.TODAY, 21)
        assertTrue(l.toString(), l.contains("今天吃得有點少"))
        assertTrue(l.contains("蛋白質少了一點"))
        assertTrue(l.contains("晚上了"))

        // 吃得剛好：放在最前面
        val good = listOf(Entry("breakfast", "茶葉蛋", 75), Entry("breakfast", "無糖豆漿", 120), Entry("lunch", "雞胸肉便當", 550),
            Entry("dinner", "清蒸魚", 250), Entry("dinner", "白飯", 280), Entry("dinner", "燙青菜", 80))
        assertEquals("吃得剛剛好", titles(1500, good, When.PAST, 0).first())
        // 中午就差不多吃到目標
        assertEquals("差不多吃到目標了", titles(1450, good, When.TODAY, 13).first())
        // 沒吃早餐
        assertTrue(titles(1800, listOf(Entry("lunch", "牛肉麵", 650)), When.TODAY, 13).contains("早餐沒有記"))
        assertEquals("最多四則", 4, Calories.advice(1800, heavy, When.TODAY, 21).size)
    }

    @Test fun nextMeal() {
        // 早上 8 點、還沒吃：早餐，目標的四分之一
        val b = Calories.next(2000, emptyList(), When.TODAY, 8, 0)!!
        assertEquals("breakfast", b.meal.key)
        assertEquals(500, b.budget)
        assertTrue(b.plans.isNotEmpty() && b.plans.all { it.kcal <= 550 })
        assertEquals("同一天推薦的一樣", b.plans, Calories.next(2000, emptyList(), When.TODAY, 8, 0)!!.plans)
        // 中午 12 點吃過早餐：午餐，剩下的照比例分
        val e = listOf(Entry("breakfast", "蛋餅", 300))
        val l = Calories.next(2000, e, When.TODAY, 12, 3)!!
        assertEquals("lunch", l.meal.key)
        assertEquals((1700 * .35 / .75).toInt(), l.budget)
        // 晚上 7 點午餐也吃了：晚餐
        val d = Calories.next(2000, e + Entry("lunch", "牛肉麵", 650), When.TODAY, 19, 3)!!
        assertEquals("dinner", d.meal.key)
        assertEquals(1050, d.budget)
        // 晚上 10 點：宵夜只推薦輕的
        val late = Calories.next(2000, e, When.TODAY, 22, 3)!!
        assertTrue(late.late)
        assertTrue(late.plans.all { it.kcal <= 150 })
        // 已經超過目標：推薦輕的
        val over = Calories.next(1200, listOf(Entry("breakfast", "飯糰", 450), Entry("lunch", "雞腿便當", 800)), When.TODAY, 18, 1)!!
        assertEquals(0, over.budget)
        assertTrue(over.late)
        // 明天：從早餐開始；三餐都記了的別天就不用推薦
        assertEquals("breakfast", Calories.next(2000, emptyList(), When.FUTURE, 23, 0)!!.meal.key)
        assertNull(Calories.next(2000, listOf(Entry("breakfast", "a", 1), Entry("lunch", "b", 1), Entry("dinner", "c", 1)), When.FUTURE, 8, 0))
    }

    @Test fun recommendedGoal() {
        // 30 歲、160 cm、55 kg 的女生，每週運動 1～3 天：基礎代謝 1,239，消耗 1,704
        assertEquals(1239.0, Calories.bmr(false, 30, 160.0, 55.0), .5)
        assertEquals(1700, Calories.recommend(false, 30, 160.0, 55.0, Calories.Activity.LIGHT, Calories.Aim.KEEP))
        assertEquals("瘦一點：不低於 1,200 和基礎代謝", 1250, Calories.recommend(false, 30, 160.0, 55.0, Calories.Activity.LIGHT, Calories.Aim.LOSE))
        assertEquals(2000, Calories.recommend(false, 30, 160.0, 55.0, Calories.Activity.LIGHT, Calories.Aim.GAIN))
        // 男生 175 cm、70 kg、25 歲、每週 3～5 天
        assertEquals(2600, Calories.recommend(true, 25, 175.0, 70.0, Calories.Activity.MODERATE, Calories.Aim.KEEP))
        assertNull("資料不合理", Calories.recommend(true, 5, 175.0, 70.0, Calories.Activity.MODERATE, Calories.Aim.KEEP))
        assertNull(Calories.recommend(true, 25, 17.5, 70.0, Calories.Activity.MODERATE, Calories.Aim.KEEP))
        assertEquals(21.5, Calories.bmi(160.0, 55.0), .05)
        assertEquals("健康體重", Calories.bmiText(21.5))
        assertEquals("過重", Calories.bmiText(25.0))
        assertNotNull(Calories.recommend(false, 99, 229.0, 249.0, Calories.Activity.ACTIVE, Calories.Aim.GAIN))
    }

    @Test fun limits() {
        fun fails(block: () -> Unit) = try { block(); fail("應該要擋下來") } catch (e: tw.xiaoliangkou.app.data.AppException) { assertEquals("invalid_input", e.code) }
        tw.xiaoliangkou.app.data.Limits.calorie("lunch", "雞腿便當", 800)
        fails { tw.xiaoliangkou.app.data.Limits.calorie("brunch", "鬆餅", 400) }
        fails { tw.xiaoliangkou.app.data.Limits.calorie("lunch", " ", 400) }
        fails { tw.xiaoliangkou.app.data.Limits.calorie("lunch", "飯".repeat(31), 400) }
        tw.xiaoliangkou.app.data.Limits.calorie("lunch", "🍕".repeat(30), 400)
        fails { tw.xiaoliangkou.app.data.Limits.calorie("lunch", "水", 0) }
        fails { tw.xiaoliangkou.app.data.Limits.calorie("lunch", "大胃王", 5001) }
        tw.xiaoliangkou.app.data.Limits.calorieGoal(null)
        tw.xiaoliangkou.app.data.Limits.calorieGoal(1800)
        fails { tw.xiaoliangkou.app.data.Limits.calorieGoal(500) }
    }
}
