package tw.xiaoliangkou.app.service

import android.annotation.SuppressLint
import android.location.Location
import android.location.LocationManager
import android.os.Looper
import android.os.SystemClock
import androidx.core.location.LocationListenerCompat
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import tw.xiaoliangkou.app.container
import tw.xiaoliangkou.app.core.Geo
import tw.xiaoliangkou.app.core.GeofenceTracker
import tw.xiaoliangkou.app.data.AppState
import tw.xiaoliangkou.app.data.RemoteRepository

/** 只在同一組配對、同一個帳號和同一段分享期間重用回呼與進出判斷。 */
internal class LocationSharing(
    private val service: ShareService,
    parent: CoroutineScope,
    private val repo: RemoteRepository,
    private val pair: String,
    private val fine: Boolean,
) {
    private val scope = CoroutineScope(parent.coroutineContext + SupervisorJob(parent.coroutineContext[Job]))
    private val fused = LocationServices.getFusedLocationProviderClient(service)
    private val system = service.getSystemService(LocationManager::class.java)
    private val lock = Mutex()
    private var lastSent: Location? = null
    private var sentAt = 0L
    private var fixes: Job? = null
    private var confirm: Job? = null
    private var fences: GeofenceTracker? = null

    private val googleCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            result.lastLocation?.let { loc -> scope.launch { update(loc, force = false) } }
        }
    }
    private val nativeCallback = object : LocationListenerCompat {
        override fun onLocationChanged(location: Location) {
            scope.launch { update(location, force = false) }
        }
    }

    fun active() = scope.isActive && service.container.repo.value === repo &&
        repo.state.value.sharingPair == pair && Locator.status(service) == Locator.Status.OK && Locator.hasFine(service) == fine

    @SuppressLint("MissingPermission")
    fun start() {
        if (!active()) return
        val request = LocationRequest.Builder(Priority.PRIORITY_BALANCED_POWER_ACCURACY, 60_000L)
            .setMinUpdateIntervalMillis(30_000L)
            .setMinUpdateDistanceMeters(20f)
            .setMaxUpdateDelayMillis(3 * 60_000L)
            .build()
        runCatching {
            fused.requestLocationUpdates(request, googleCallback, Looper.getMainLooper())
                .addOnFailureListener { startNative() }
        }.onFailure { startNative() }
        requestFix(force = true)
    }

    /** 沒有 Google 服務時訂閱省電的系統位置，GPS 仍只在單次定位時請求。 */
    @SuppressLint("MissingPermission")
    private fun startNative() {
        if (!active()) return
        val lm = system ?: return
        val provider = when {
            LocationManager.NETWORK_PROVIDER in lm.allProviders -> LocationManager.NETWORK_PROVIDER
            fine -> LocationManager.PASSIVE_PROVIDER
            else -> return
        }
        runCatching { lm.requestLocationUpdates(provider, 60_000L, 20f, nativeCallback, Looper.getMainLooper()) }
    }

    fun stop() {
        scope.cancel()
        runCatching { fused.removeLocationUpdates(googleCallback) }
        runCatching { system?.removeUpdates(nativeCallback) }
    }

    /** 對方連點也只同時定位一次。若定期更新沒有來，十分鐘後補查。 */
    fun requestFix(force: Boolean) {
        if (!active() || fixes?.isActive == true) return
        if (!force && lastSent != null && SystemClock.elapsedRealtime() - sentAt < Locator.MAX_AGE_MS) return
        fixes = scope.launch { Locator.current(service)?.let { update(it, force) } }
    }

    private suspend fun update(loc: Location, force: Boolean): Unit = lock.withLock {
        if (!active()) return@withLock
        val point = Locator.point(loc) ?: return@withLock
        val at = point.recordedAt ?: return@withLock
        val previous = lastSent
        if (previous != null && previous.elapsedRealtimeNanos > 0 && loc.elapsedRealtimeNanos > 0 &&
            loc.elapsedRealtimeNanos < previous.elapsedRealtimeNanos) return@withLock
        repo.setMyLocation(point)
        // 前景地圖若已取得更新的定位，背景晚到的讀數不可送出或觸發標點。
        if (repo.state.value.currentPosition != point || !active()) return@withLock
        val moved = previous?.distanceTo(loc) ?: Float.MAX_VALUE
        val better = point.accuracyM != null && (previous?.hasAccuracy() != true || point.accuracyM < previous.accuracy * 0.5)
        if (force || moved > 25f || better || SystemClock.elapsedRealtime() - sentAt > 4 * 60_000L) {
            runCatching {
                repo.reportLocation(point.lat, point.lng, point.accuracyM?.toFloat(),
                    loc.speed.takeIf { loc.hasSpeed() && it.isFinite() && it >= 0f }, at)
                lastSent = loc
                sentAt = SystemClock.elapsedRealtime()
            }
            currentCoroutineContext().ensureActive()
        }
        // 太舊、沒有誤差半徑的讀數不判斷進出；其餘仍要經過飄移和二次確認。
        if (!active() || point.accuracyM == null || !point.recent(seconds = 120L)) return@withLock
        val settings = service.container.settings
        val tracker = fences ?: GeofenceTracker(settings.insidePlaces()).also { fences = it }
        val st = repo.state.value
        val watched = st.places.filter { it.watchUser == null || it.watchUser == st.myId }
            .map { Geo.Fence(it.id, it.lat, it.lng, it.radiusM.toDouble()) }
        val before = tracker.insideNow
        val result = tracker.update(watched, GeofenceTracker.Fix(point.lat, point.lng, point.accuracyM, at.toEpochMilli()))
        if (result.inside != before) settings.setInsidePlaces(result.inside)
        for (t in result.transitions) {
            if (!active()) return@withLock
            runCatching { repo.reportPlaceEvent(t.placeId, t.arrive) }
        }
        if (tracker.waiting && confirm?.isActive != true) {
            confirm = scope.launch {
                delay(GeofenceTracker.CONFIRM_MS + 5_000L)
                if (active()) Locator.current(service)?.let { update(it, force = false) }
            }
        }
    }
}

internal val AppState.sharingPair: String?
    get() = couple?.id?.takeIf { paired && myId != null && mySharing?.userId == myId && mySharing?.locationLive == true }
