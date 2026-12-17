package tw.xiaoliangkou.app

import org.junit.Assert.*
import org.junit.Test
import tw.xiaoliangkou.app.core.Geo
import tw.xiaoliangkou.app.data.*
import tw.xiaoliangkou.app.service.Locator
import tw.xiaoliangkou.app.service.ServiceNotice
import tw.xiaoliangkou.app.service.sharingPair
import tw.xiaoliangkou.app.ui.Derived
import tw.xiaoliangkou.app.ui.Fmt
import tw.xiaoliangkou.app.ui.StatusText
import tw.xiaoliangkou.app.ui.screens.MapViewport
import tw.xiaoliangkou.app.ui.screens.partnerSpot
import java.time.Instant

class MapPositionTest {
    private val now = Instant.now()
    private val mine = LatLng(25.0, 121.0, 10.0, now)
    private val partner = LocationDto("rain", 25.0, 121.02, 20.0, recordedAt = now.toString())
    private val state = AppState(
        me = Profile("me", "小晴"), partner = Profile("rain", "小雨"), couple = Couple("together"),
        myLocation = mine, partnerStatus = PartnerStatus(location = partner),
        partnerSharing = Sharing("rain", shareLocation = true), mySharing = Sharing("me", shareLocation = true),
        places = listOf(Place("food", name = "早餐店", lat = partner.lat, lng = partner.lng, radiusM = 100)),
    )

    @Test fun sharingAndPairingGateEveryLocationRead() {
        assertEquals("together", state.sharingPair)
        assertEquals("在 早餐店", Derived.partnerWhere(state))
        assertNotNull(Derived.distanceToPartner(state))
        assertNotNull(partnerSpot(state).first)
        val paused = state.partnerSharing!!.copy(pausedUntil = now.plusSeconds(300).toString())
        for (s in listOf(
            state.copy(partnerSharing = paused), state.copy(partnerSharing = Sharing("rain")),
            state.copy(partnerSharing = Sharing("old-user", shareLocation = true)),
            state.copy(couple = null), state.copy(partner = null), state.copy(partner = Profile("new", "小海")),
            state.copy(partnerStatus = PartnerStatus(location = partner.copy(userId = "old-user"))),
            state.copy(partnerStatus = PartnerStatus(location = partner.copy(lat = Double.NaN))),
        )) {
            assertNull(s.sharedLocation)
            assertNull(Derived.distanceToPartner(s))
            assertTrue(s.partnerInside.isEmpty())
            assertNull(partnerSpot(s).first)
            assertNull(StatusText.of(s).item(StatusText.PLACE))
            assertNull(s.withPartnerStatus(s.partnerStatus).partnerStatus.location)
        }
        assertNull(state.copy(partner = null).sharingPair)
        assertNull(state.copy(mySharing = state.mySharing!!.copy(pausedUntil = paused.pausedUntil)).sharingPair)
        assertNull(state.copy(mySharing = null).sharingPair)
    }

    @Test fun phoneInformationCannotDiscloseAPlaceWhenLocationIsOff() {
        val device = DeviceStatus("rain", network = "wifi", networkLabel = "早餐店", batteryLevel = 61)
        val shared = state.copy(partnerSharing = Sharing("rain", shareDevice = true))
        val oldResponse = PartnerStatus(device = device, location = partner)
        val limited = shared.withPartnerStatus(oldResponse)
        assertNull(limited.partnerStatus.location)
        assertNull(limited.partnerStatus.device?.networkLabel)
        assertEquals(61, limited.partnerStatus.device?.batteryLevel)
        assertEquals("Wi-Fi", StatusText.of(limited).item(StatusText.NETWORK)?.text)
        assertEquals("Wi-Fi", StatusText.of(shared.copy(partnerStatus = oldResponse)).item(StatusText.NETWORK)?.text)
        for (speed in listOf("約 30 Mbps", "約 875 Kbps")) {
            val current = shared.withPartnerStatus(PartnerStatus(device.copy(networkLabel = speed)))
            assertEquals("Wi-Fi（$speed）", StatusText.of(current).item(StatusText.NETWORK)?.text)
        }
        assertNull(StatusText.of(limited.copy(partner = null)).item(StatusText.NETWORK))
    }

    @Test fun notificationDistinguishesLocalPermissionsFromPartnerSharing() {
        fun notice(status: Locator.Status, show: Boolean = false, st: AppState = state) =
            ServiceNotice.of(st.copy(connected = true), show, StatusText.DEFAULTS, now, status)
        assertTrue(notice(Locator.Status.OK).text.contains("正在和 小雨 分享位置"))
        assertTrue(notice(Locator.Status.OFF).text.contains("手機定位已關閉"))
        assertTrue(notice(Locator.Status.NO_PERMISSION, true).sub.orEmpty().contains("尚未允許定位"))
        assertTrue(notice(Locator.Status.NO_PERMISSION, true).locate)
        val noShare = state.copy(mySharing = Sharing("me"), partnerSharing = Sharing("rain"))
        assertFalse(notice(Locator.Status.OFF, st = noShare).text.contains("定位"))
        assertFalse(notice(Locator.Status.OK, true, noShare).locate)
    }

    @Test fun outOfOrderPartnerDataNeverMovesPinBackOrRestoresRevokedLocation() {
        val delayed = partner.copy(lat = 25.12, recordedAt = now.minusSeconds(100).toString())
        assertEquals(partner, state.withPartnerStatus(PartnerStatus(location = delayed)).sharedLocation)
        assertNull(state.withPartnerStatus(PartnerStatus()).sharedLocation)
        val paused = state.copy(partnerSharing = state.partnerSharing!!.copy(shareLocation = false))
        val clear = paused.withPartnerStatus(PartnerStatus(location = delayed))
        assertNull(clear.partnerStatus.location)
        assertNull(clear.copy(partnerSharing = state.partnerSharing).sharedLocation)
    }

    @Test fun staleOrImpreciseFixDoesNotImplyPresence() {
        val stale = state.copy(partnerStatus = PartnerStatus(location = partner.copy(
            recordedAt = now.minusSeconds(630).toString(), updatedAt = now.toString())))
        assertTrue(Derived.partnerWhere(stale).startsWith("上次定位"))
        val sampled = now.minusSeconds(630)
        val widget = StatusText.of(stale, now, live = false)
        assertEquals(sampled, widget.updatedAt)
        assertEquals("上次定位 ${Fmt.md(Fmt.localDate(sampled))} ${Fmt.time(sampled)}", widget.item(StatusText.PLACE)?.text)
        assertTrue(stale.partnerInside.isEmpty())
        assertNull(Derived.distanceToPartner(stale))
        val unknownAccuracy = state.copy(partnerStatus = PartnerStatus(location = partner.copy(accuracyM = null)))
        assertTrue(unknownAccuracy.partnerInside.isEmpty())
        val vague = state.copy(partnerStatus = PartnerStatus(location = partner.copy(accuracyM = 3000.0)))
        assertTrue(vague.partnerInside.isEmpty())
        assertNull(Derived.distanceText(vague, "距離你"))
        assertNull(Derived.distanceToPartner(state.copy(myLocation = mine.copy(recordedAt = now.minusSeconds(610)))))
    }

    @Test fun localCacheRejectsDelayedPositionsAndInvalidValues() {
        assertSame(state, state.withMyLocation(mine.copy(recordedAt = now.minusSeconds(10))))
        assertSame(state, state.withMyLocation(mine.copy(accuracyM = 50.0)))
        assertSame(state, state.withMyLocation(mine.copy(lng = -182.0)))
        assertSame(state, state.withMyLocation(mine.copy(recordedAt = now.plusSeconds(300))))
        assertEquals(2.0, state.withMyLocation(mine.copy(accuracyM = 2.0)).myLocation?.accuracyM)
    }

    @Test fun scaleFitsTheWidthAndRoundsDown() {
        assertEquals(50, MapViewport.scale(94.5f))
        assertEquals(1000, MapViewport.scale(1159f))
        assertEquals(100_000, MapViewport.scale(100_000f))
        assertNull(MapViewport.scale(Float.POSITIVE_INFINITY))
        assertNull(MapViewport.scale(0f))
    }

    @Test fun viewportUsesShortPathAcrossDateLineAndIncludesAccuracyRadius() {
        val a = LatLng(24.0, 179.999)
        val b = LatLng(24.001, -179.999)
        val t = MapViewport.fit(a, b, 320, 300, 256)
        assertEquals(180.0, kotlin.math.abs(t.lng), 1e-6)
        assertEquals(24.0005, t.lat, 1e-6)
        assertTrue(t.zoom > 15)
        assertTrue(MapViewport.fit(a.copy(accuracyM = 3000.0), b, 320, 300, 256).zoom < t.zoom - 3)
        assertEquals(16.5, MapViewport.fit(a, a, 350, 200, 256).zoom, 0.0)
        val poles = MapViewport.fit(LatLng(-90.0, 0.0), LatLng(90.0, 179.0), 0, 1, 0)
        assertTrue(poles.zoom.isFinite() && poles.lat.isFinite())
        assertTrue(Geo.distance(45.0, -90.0, -45.0, 90.0).isFinite())
    }
}
