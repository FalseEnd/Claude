package tw.xiaoliangkou.app.ui.screens

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.location.LocationManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import tw.xiaoliangkou.app.data.AppState
import tw.xiaoliangkou.app.data.LatLng
import tw.xiaoliangkou.app.service.Locator
import tw.xiaoliangkou.app.service.ShareService
import tw.xiaoliangkou.app.ui.AppViewModel
import tw.xiaoliangkou.app.ui.Fmt
import tw.xiaoliangkou.app.ui.components.findActivity
import tw.xiaoliangkou.app.ui.components.openAppSettings
import java.time.Instant
import kotlin.math.roundToInt

/** 僅在權限要求已被拒絕後呼叫，避免首次使用就把人送往系統設定。 */
internal fun Context.locationNeedsSettings() = !Locator.hasPermission(this) && findActivity()?.let {
    !ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.ACCESS_COARSE_LOCATION)
} == true

/** 從設定返回，或用快速設定切換定位時重讀權限。觀察開關本身不發出定位請求。 */
@Composable
internal fun ObserveLocationSettings(onStop: () -> Unit = {}, onRefresh: () -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val refresh by rememberUpdatedState(onRefresh)
    val stop by rememberUpdatedState(onStop)
    DisposableEffect(context, lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> refresh()
                Lifecycle.Event.ON_STOP -> stop()
                else -> Unit
            }
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) refresh()
            }
        }
        ContextCompat.registerReceiver(context, receiver,
            IntentFilter(LocationManager.MODE_CHANGED_ACTION), ContextCompat.RECEIVER_NOT_EXPORTED)
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            context.unregisterReceiver(receiver)
            stop()
        }
    }
}

internal class DevicePosition(
    val point: LatLng?,
    val status: Locator.Status,
    val busy: Boolean,
    val message: String,
    val action: String,
    val request: () -> Unit,
    val cancel: () -> Unit,
    val cancelFocus: () -> Unit,
)

internal fun LatLng.precision(): String? = accuracyM?.takeIf { it.isFinite() && it > 0 }?.let {
    if (it >= 1000) "誤差約 " + Fmt.distance(it) else "±" + it.roundToInt().coerceAtLeast(1) + " 公尺"
}

/**
 * 地圖和天氣共用的前景單次定位。只更新本機，不改分享設定。
 * 第一次進來只沿用已有權限；使用者按下定位才會請求權限或開啟系統設定。
 */
@Composable
internal fun rememberDevicePosition(
    s: AppState,
    vm: AppViewModel,
    onLocated: (LatLng) -> Unit = {},
): DevicePosition {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val scope = rememberCoroutineScope()
    val onResult by rememberUpdatedState(onLocated)
    val state by rememberUpdatedState(s)
    val demo = s.demo || vm.demo != null
    fun readStatus() = if (demo) Locator.Status.OK else Locator.status(context)
    var status by remember(demo) { mutableStateOf(readStatus()) }
    var blocked by rememberSaveable { mutableStateOf(false) }
    var requested by rememberSaveable { mutableStateOf(false) }
    var waitingSettings by rememberSaveable { mutableStateOf(false) }
    var task by remember { mutableStateOf<Job?>(null) }
    var failed by remember { mutableStateOf(false) }
    var cancelled by remember { mutableStateOf(false) }
    var now by remember { mutableStateOf(Instant.now()) }

    fun cancel() {
        task?.cancel()
        task = null
        requested = false
        cancelled = true
    }

    fun obtain() {
        if (demo || task?.isActive == true || status != Locator.Status.OK) return
        val repo = vm.repo.value ?: return
        failed = false
        cancelled = false
        // 就算手機沒有任何可用來源而同步結束，也要讓 finally 能清掉正確的工作。
        val next = scope.launch(start = CoroutineStart.LAZY) {
            try {
                val result = Locator.current(context)?.let(Locator::point)
                status = readStatus()
                if (vm.repo.value !== repo || status != Locator.Status.OK) return@launch
                if (result == null) {
                    failed = true
                } else {
                    now = Instant.now()
                    repo.setMyLocation(result)
                    if (requested) onResult(repo.state.value.currentPosition ?: result)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                failed = true
            } finally {
                if (task === coroutineContext[Job]) {
                    task = null
                    requested = false
                }
            }
        }
        task = next
        next.start()
    }

    fun resume() {
        now = Instant.now()
        val was = status
        status = readStatus()
        if (demo) return
        if (status != Locator.Status.OK) {
            if (task != null) cancel()
            vm.repo.value?.takeIf { it.state.value.myId == state.myId }?.clearMyLocation()
            if (waitingSettings) requested = false
            waitingSettings = false
            return
        }
        blocked = false
        waitingSettings = false
        if (was != Locator.Status.OK && state.mySharing?.locationLive == true) ShareService.start(context)
        if (requested || state.myLocation?.recent(now, 120) != true) obtain()
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        status = readStatus()
        if (status == Locator.Status.NO_PERMISSION) {
            blocked = context.locationNeedsSettings()
            requested = false
        } else if (status == Locator.Status.OK) {
            if (state.mySharing?.locationLive == true) ShareService.start(context)
            obtain()
        }
    }

    if (!demo) key(s.myId) {
        ObserveLocationSettings(onStop = { if (task != null) cancel() }, onRefresh = ::resume)
    }
    // 前景停留較久時，優先沿用系統已有的新位置。取消、切到背景或定位失敗後不輪詢 GPS。
    LaunchedEffect(demo, lifecycle, s.myId) {
        if (!demo) while (true) {
            delay(60_000)
            if (!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) continue
            now = Instant.now()
            status = readStatus()
            if (status != Locator.Status.OK || task != null || failed || cancelled) continue
            val recent = state.myLocation ?: continue
            if (recent.recent(now, 120)) continue
            val repo = vm.repo.value ?: continue
            val cached = Locator.lastKnown(context)?.let(Locator::point)
            if (vm.repo.value !== repo || !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) || cancelled) continue
            if (cached != null) repo.setMyLocation(cached)
            if (repo.state.value.currentPosition == null && !recent.recent(now)) obtain()
        }
    }

    val point = s.myLocation?.takeIf { status == Locator.Status.OK && it.valid && (demo || it.recent(now)) }
    val busy = task != null
    val message = when {
        demo -> "示範位置"
        status == Locator.Status.NO_PERMISSION -> if (blocked) "請在應用程式設定允許位置權限" else "允許定位即可查看自己的位置"
        status == Locator.Status.OFF -> "手機定位已關閉"
        busy -> "正在定位…"
        failed && point != null -> "暫時無法更新 · 上次 " + Fmt.rel(point.recordedAt)
        failed && !Locator.hasFine(context) -> "找不到概略位置，可到權限設定允許精確位置"
        failed -> "暫時找不到位置，請到窗邊或戶外再試"
        point != null -> listOfNotNull(if (Locator.hasFine(context)) "我的位置" else "概略位置",
            point.precision(), Fmt.rel(point.recordedAt)).joinToString(" · ")
        cancelled -> "已停止定位"
        else -> "尚未取得位置"
    }
    val action = when {
        busy -> "取消"
        status == Locator.Status.OFF -> "開啟定位"
        status == Locator.Status.NO_PERMISSION -> if (blocked) "前往設定" else "允許定位"
        point == null -> "重試"
        else -> "重新定位"
    }
    fun request() {
        if (demo) {
            point?.let(onResult)
            return
        }
        requested = true
        status = readStatus()
        when (status) {
            Locator.Status.OK -> obtain()
            Locator.Status.OFF -> {
                waitingSettings = true
                runCatching { context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) }
                    .onFailure { waitingSettings = false; requested = false; vm.toast("請在系統設定打開定位") }
            }
            Locator.Status.NO_PERMISSION -> if (blocked) {
                waitingSettings = true
                openAppSettings(context)
            } else {
                permission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
            }
        }
    }

    return DevicePosition(point, status, busy, message, action, ::request, ::cancel) { requested = false }
}
