package tw.xiaoliangkou.app.service

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import android.os.CancellationSignal
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import tw.xiaoliangkou.app.data.LatLng
import java.time.Instant
import kotlin.coroutines.resume

/** 單次定位。只在有權限、系統開啟定位時讀取，取消時同時釋放所有來源。 */
object Locator {
    enum class Status { OK, NO_PERMISSION, OFF }

    const val MAX_AGE_MS = 10 * 60_000L
    private const val FRESH_MS = 30_000L
    private const val FINE_GRACE_MS = 1_200L

    fun hasFine(context: Context) =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun hasPermission(context: Context) = hasFine(context) ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun status(context: Context): Status = when {
        !hasPermission(context) -> Status.NO_PERMISSION
        !isEnabled(context) -> Status.OFF
        else -> Status.OK
    }

    fun isEnabled(context: Context): Boolean =
        context.getSystemService(LocationManager::class.java)?.let { LocationManagerCompat.isLocationEnabled(it) } ?: false

    /** 經過的時間不受時區或手動校時影響。只有缺少開機時間的舊來源才用手機時鐘。 */
    internal fun ageMs(loc: Location): Long =
        if (loc.elapsedRealtimeNanos != 0L) (SystemClock.elapsedRealtimeNanos() - loc.elapsedRealtimeNanos) / 1_000_000L
        else System.currentTimeMillis() - loc.time

    internal fun valid(loc: Location, maxAgeMs: Long = MAX_AGE_MS) =
        loc.latitude in -90.0..90.0 && loc.longitude in -180.0..180.0 && ageMs(loc) in 0..maxAgeMs

    private fun accuracy(loc: Location) = loc.accuracy.takeIf { loc.hasAccuracy() && it.isFinite() && it > 0f }

    /** 快取的位置要保留採樣時間，不能把讀到快取的時間回報給對方。 */
    fun point(loc: Location): LatLng? {
        if (!valid(loc)) return null
        val measured = Instant.now().minusMillis(ageMs(loc))
        // 同一筆定位由不同來源傳入時使用相同時間；系統校時後改用開機時間推算。
        val taken = Instant.ofEpochMilli(loc.time).takeIf { kotlin.math.abs(it.toEpochMilli() - measured.toEpochMilli()) < 1_000 }
        return LatLng(loc.latitude, loc.longitude, accuracy(loc)?.toDouble(), taken ?: measured)
    }

    /** 各來源同時開始。剛取得的粗略定位先短暫等 GPS，沒有新讀數才採用十分鐘內的快取。 */
    @SuppressLint("MissingPermission")
    suspend fun current(context: Context, googleMs: Long = 12_000L, systemMs: Long = 10_000L): Location? = coroutineScope {
        if (status(context) != Status.OK) return@coroutineScope null
        val lm = context.getSystemService(LocationManager::class.java)
        val providers = lm?.let { providers(context, it) }.orEmpty()
        val fine = hasFine(context)
        val cache = async { lastKnown(context) }
        val results = Channel<Location?>(providers.size + 1)
        fun request(timeout: Long, block: suspend () -> Location?) = launch {
            val value = withTimeoutOrNull(timeout) { safely(block) }
            results.send(value?.takeIf { valid(it) })
        }
        val jobs = providers.map { provider -> request(systemMs) { fromProvider(context, lm!!, provider) } } +
            request(googleMs) { fromGoogle(context, fine) }
        try {
            var best: Location? = null
            var remaining = jobs.size
            suspend fun collectFixes(waitForFine: Boolean) {
                while (remaining > 0) {
                    val loc = results.receive()
                    remaining--
                    if (loc == null) continue
                    val previous = best
                    val precise = (accuracy(loc) ?: Float.MAX_VALUE) <= 40f
                    if (previous == null || ageMs(previous) - ageMs(loc) > 15_000L ||
                        (ageMs(loc) - ageMs(previous) <= 15_000L &&
                            (accuracy(loc) ?: Float.MAX_VALUE) < (accuracy(previous) ?: Float.MAX_VALUE))) {
                        best = loc
                    }
                    if (ageMs(loc) <= FRESH_MS && (!waitForFine || precise)) return
                }
            }
            collectFixes(waitForFine = false)
            if (fine && remaining > 0 && (best?.let(::accuracy) ?: Float.MAX_VALUE) > 40f) {
                withTimeoutOrNull(FINE_GRACE_MS) { collectFixes(waitForFine = true) }
            }
            val live = best
            val fix = if (live != null && valid(live, FRESH_MS)) live else
                listOfNotNull(live, cache.await()).filter { valid(it) }.minByOrNull(::ageMs)
            fix?.takeIf { status(context) == Status.OK && valid(it) }
        } finally {
            jobs.forEach { it.cancel() }
            cache.cancel()
        }
    }

    /** Google 工作可能自行取消，不應該拖住其他來源；畫面或服務取消時則繼續往外傳。 */
    private suspend fun <T> safely(block: suspend () -> T?): T? = try {
        block()
    } catch (_: Exception) {
        currentCoroutineContext().ensureActive()
        null
    }

    @SuppressLint("MissingPermission")
    private suspend fun fromGoogle(context: Context, fine: Boolean): Location? {
        val token = CancellationTokenSource()
        val priority = if (fine) Priority.PRIORITY_HIGH_ACCURACY else Priority.PRIORITY_BALANCED_POWER_ACCURACY
        return try {
            LocationServices.getFusedLocationProviderClient(context).getCurrentLocation(priority, token.token).await()
        } finally {
            token.cancel()
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun fromProvider(context: Context, lm: LocationManager, provider: String): Location? = suspendCancellableCoroutine { cont ->
        val signal = CancellationSignal()
        cont.invokeOnCancellation { signal.cancel() }
        runCatching {
            LocationManagerCompat.getCurrentLocation(lm, provider, signal, ContextCompat.getMainExecutor(context)) { if (cont.isActive) cont.resume(it) }
        }.onFailure { if (cont.isActive) cont.resume(null) }
    }

    @SuppressLint("MissingPermission")
    suspend fun lastKnown(context: Context, maxAgeMs: Long = MAX_AGE_MS): Location? = coroutineScope {
        if (status(context) != Status.OK) return@coroutineScope null
        val google = async {
            withTimeoutOrNull(1_500L) { safely { LocationServices.getFusedLocationProviderClient(context).lastLocation.await() } }
        }
        val system = async(Dispatchers.IO) {
            val lm = context.getSystemService(LocationManager::class.java) ?: return@async emptyList()
            providers(context, lm).mapNotNull { safely { lm.getLastKnownLocation(it) } }
        }
        (system.await() + listOfNotNull(google.await())).filter { valid(it, maxAgeMs) }
            .minByOrNull(::ageMs)?.takeIf { status(context) == Status.OK }
    }

    private fun providers(context: Context, lm: LocationManager): List<String> {
        val wanted = if (hasFine(context)) listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER) else listOf(LocationManager.NETWORK_PROVIDER)
        return wanted.filter { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }
    }
}
