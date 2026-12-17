package tw.xiaoliangkou.app

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import org.junit.Assert.*
import org.junit.Test
import tw.xiaoliangkou.app.data.*
import tw.xiaoliangkou.app.ui.Derived
import tw.xiaoliangkou.app.ui.screens.LedgerFilter
import tw.xiaoliangkou.app.ui.screens.MapResult
import tw.xiaoliangkou.app.ui.screens.MapSearch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class EverydayActionsTest {
    @Test fun lateSearchCannotReplaceExplicitSelection() = runTest {
        val old = CompletableDeferred<Unit>()
        val search = MapSearch(this) { q, _ ->
            if (q == "舊地址") withContext(NonCancellable) { old.await() }
            listOf(PlaceHit(q, "", 25.0, 121.5))
        }
        var chosen: String? = null
        fun select(item: MapResult) {
            search.pick(item)
            chosen = item.hit.title
        }
        search.edit("舊地址")
        search.run(emptyList(), null, ::select)
        yield()
        assertTrue(search.busy)
        search.edit("新地址")
        search.run(emptyList(), null, ::select)
        yield()
        assertEquals("新地址", chosen)
        old.complete(Unit)
        yield()
        assertEquals("新地址", search.selected?.hit?.title)
        assertFalse(search.busy)
        search.dismiss()
        assertFalse(search.hasContent)
    }

    @Test fun coordinateAndBookmarkSearchNeverNeedANetwork() = runTest {
        var sent = false
        val search = MapSearch(this) { _, _ -> sent = true; emptyList() }
        val place = Place("home", name = "屋頂花園", lat = 24.5, lng = 120.2)
        search.edit("屋頂花園")
        search.run(listOf(place), null, search::pick)
        assertEquals(place.id, search.selected?.savedId)
        search.edit("24.3， 120.56")
        search.run(emptyList(), null, search::pick)
        assertEquals(LatLng(24.3, 120.56), search.selected?.point)
        search.edit("150.0, 20")
        search.run(emptyList(), null, search::pick)
        yield()
        assertNotNull(search.message)
        assertNull(search.selected)
        assertFalse(sent)
    }

    @Test fun aSearchedVenueCanBeOpenedFromAnInvitationWithoutNetwork() = runTest {
        var sent = false
        val search = MapSearch(this) { _, _ -> sent = true; emptyList() }
        for (title in listOf("貓咪咖啡店", "夜景".repeat(40), "座標位置")) {
            val place = MapResult(PlaceHit(title, "", 25.03321, 121.54321))
            val address = place.dateAddress()
            assertTrue(address.length <= 40)
            search.edit(address)
            search.run(emptyList(), null, search::pick)
            assertEquals(place.point, search.selected?.point)
            assertTrue(title.startsWith(search.selected!!.hit.title))
        }
        assertFalse(sent)
    }

    @Test fun selectedPlaceDistanceReflectsAccuracy() {
        val cafe = MapResult(PlaceHit("貓咪咖啡店", "", 25.0, 121.0))
        assertTrue(cafe.distanceFrom(LatLng(25.001, 121.0, 10.0))!! in 110.0..112.0)
        assertNull(cafe.distanceFrom(LatLng(25.001, 121.0, 900.0)))
        assertNull(cafe.distanceFrom(null))
    }

    @Test fun partialBookmarkNameLeavesChoiceToSearchOnline() = runTest {
        var sent = 0
        val search = MapSearch(this) { text, _ ->
            sent++
            listOf(PlaceHit(text, "其他地址", 25.0, 121.4))
        }
        val places = listOf(Place("home", name = "屋頂花園", lat = 24.5, lng = 120.2))
        search.edit("花園")
        search.run(places, null, search::pick)
        assertEquals("home", search.results.single().savedId)
        assertNull(search.selected)
        assertEquals(0, sent)
        search.run(emptyList(), null, search::pick)
        yield()
        assertEquals("其他地址", search.selected?.hit?.subtitle)
        assertEquals(1, sent)
    }

    private val today = LocalDate.of(2026, 3, 4)
    private fun expense(shop: String, days: Long = 0L, category: String = "food") =
        Expense(shop, userId = "p", amount = 110.0, merchant = shop, category = category,
            occurredAt = today.minusDays(days).atStartOfDay(ZoneId.systemDefault()).toInstant().toString())

    @Test fun ledgerFiltersUseInclusiveLocalDatesAndCombineMerchantAndCategory() {
        val rows = listOf(expense("ABC"), expense("Abc shop", 3, "drink"), expense("xyz", 6), expense("舊", 7),
            expense("月底", 29), expense("上上個月", 30), expense("未來", -1))
        assertEquals(5, LedgerFilter().filter(rows, today).size)
        assertEquals(3, LedgerFilter("7").filter(rows, today).size)
        assertEquals(2, LedgerFilter("month").filter(rows, today).size)
        assertEquals("Abc shop", LedgerFilter(text = "  abc", category = "drink").filter(rows, today).single().merchant)
        assertEquals(4, LedgerFilter(text = "餐飲").filter(rows, today).size)
    }

    @Test fun filtersCannotRevealPrivateUnreleasedOrPausedEntries() {
        val rows = listOf(expense("一般"), expense("秘密").copy(visibility = "private"),
            expense("等揭曉").copy(visibility = "surprise", revealOn = LocalDate.now().plusDays(1).toString()),
            expense("交通", category = "transport"), expense("別人").copy(userId = "not-p"),
            expense("猜猜看").copy(guessable = true, amount = null))
        val settings = Sharing("p", shareExpenses = true, hiddenCategories = listOf("transport"))
        val state = AppState(couple = Couple("us"), partner = Profile("p", "小雨"), partnerSharing = settings, partnerExpenses = rows)
        val visible = Derived.visiblePartnerExpenses(state)
        assertEquals(listOf("一般", "猜猜看"), visible.map { it.merchant })
        assertEquals(110.0, visible.sumOf { it.amount ?: 0.0 }, 0.01)
        val pause = settings.copy(pausedUntil = Instant.now().plusSeconds(300).toString())
        assertTrue(Derived.visiblePartnerExpenses(state.copy(partnerSharing = pause)).isEmpty())
        assertTrue(Derived.visiblePartnerExpenses(state.copy(couple = null)).isEmpty())
    }
}
