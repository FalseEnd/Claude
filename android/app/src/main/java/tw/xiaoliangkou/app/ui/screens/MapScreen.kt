package tw.xiaoliangkou.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import tw.xiaoliangkou.app.data.AppState
import tw.xiaoliangkou.app.data.LatLng
import tw.xiaoliangkou.app.data.Place
import tw.xiaoliangkou.app.data.PlaceSearcher
import tw.xiaoliangkou.app.service.Locator
import tw.xiaoliangkou.app.ui.AppViewModel
import tw.xiaoliangkou.app.ui.Derived
import tw.xiaoliangkou.app.ui.Fmt
import tw.xiaoliangkou.app.ui.SheetSpec
import tw.xiaoliangkou.app.ui.components.*
import tw.xiaoliangkou.app.ui.theme.Cute
import java.time.LocalDateTime

fun placeEmoji(icon: String) = when (icon) {
    "home" -> "🏠"; "work" -> "💼"; "school" -> "🏫"; "gym" -> "🏋️"; "cafe" -> "☕"; "food" -> "🍜"; "shop" -> "🛍️"; "heart" -> "💗"; else -> "📍"
}

@Composable
fun MapScreen(
    s: AppState,
    vm: AppViewModel,
    sheet: (SheetSpec) -> Unit,
    initialPlace: String? = null,
    initialPlaceId: String? = null,
    onPlaceHandled: () -> Unit = {},
    onSharing: (() -> Unit)? = null,
    backToDate: (() -> Unit)? = null,
    searcher: PlaceSearcher = vm.container.placeSearch,
) {
    val camera = rememberSaveable(s.myId, s.couple?.id, saver = MapCamera.saver) { MapCamera() }
    val scope = rememberCoroutineScope()
    val search = rememberSaveable(s.myId, s.couple?.id, searcher,
        saver = MapSearch.saver(scope, searcher, s.myId, s.couple?.id)) { MapSearch(scope, searcher) }
    DisposableEffect(search) { onDispose { search.stop() } }
    var expanded by rememberSaveable { mutableStateOf(false) }
    var picking by rememberSaveable(s.couple?.id) { mutableStateOf(false) }
    var movingId by rememberSaveable(s.couple?.id) { mutableStateOf<String?>(null) }
    val moving = s.places.firstOrNull { it.id == movingId }
    val radius = moving?.radiusM ?: 150
    var editingSearch by remember(s.myId, s.couple?.id) { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val scroll = rememberScrollState()
    val context = LocalContext.current
    val connection = rememberMapConnection()
    val offline = !s.demo && !connection.validated
    val owner = rememberDevicePosition(s, vm) { point -> camera.focus(point, level = 16.3) }
    val partner = s.sharedLocation?.point
    val show = if (owner.status == Locator.Status.OK) s else s.copy(myLocation = null)

    fun endSearchInput() {
        if (!editingSearch) return
        editingSearch = false
        keyboard?.hide()
        focus.clearFocus()
    }
    fun top() { scope.launch { scroll.animateScrollTo(0) } }
    fun leaveSelection() {
        picking = false
        movingId = null
        camera.picking = false
        search.dismiss()
        endSearchInput()
    }
    fun choose(item: MapResult) {
        endSearchInput()
        owner.cancelFocus()
        search.pick(item)
        camera.focus(item.point, level = item.hit.zoom)
        top()
    }
    fun submit(includeSaved: Boolean = true, localOnly: Boolean = false) {
        endSearchInput()
        owner.cancelFocus()
        camera.takeControl()
        search.run(if (includeSaved) s.places else emptyList(), camera.center ?: owner.point, ::choose, localOnly)
    }
    fun pickOnMap(place: Place? = null) {
        leaveSelection()
        owner.cancelFocus()
        camera.takeControl()
        movingId = place?.id
        if (place != null) camera.focus(LatLng(place.lat, place.lng, place.radiusM.toDouble()), animate = false)
        camera.picking = true
        picking = true
        top()
    }
    fun editPlace(place: Place) {
        sheet(SheetSpec.PlaceEdit(place.id, place.lat, place.lng))
    }
    fun planDate(selection: MapResult, saved: Place?) {
        val now = LocalDateTime.now()
        val day = now.toLocalDate().plusDays(if (now.hour >= 19) 1L else 0L)
        sheet(SheetSpec.EventEdit(null, day, saved?.name ?: selection.dateAddress(), saved?.id))
    }

    // 不讓上一頁的輸入法遮住地圖。草稿跟著分頁保留，編輯焦點則只在點擊搜尋欄時取得。
    LaunchedEffect(Unit) { if (!editingSearch) keyboard?.hide() }
    OnTabReselected("map") { endSearchInput(); scroll.animateScrollTo(0) }
    LaunchedEffect(initialPlace, initialPlaceId, s.places) {
        if (initialPlaceId != null) {
            // 剛儲存的結果可能比清單早一個畫面到達，依 ID 等清單更新，避免把私人標點名稱交給地址服務。
            val linked = s.places.firstOrNull { it.id == initialPlaceId }
            if (linked != null) {
                leaveSelection()
                choose(linked.result())
                onPlaceHandled()
            } else if (!initialPlace.isNullOrBlank()) {
                vm.toast("這個標點已不存在")
                onPlaceHandled()
            }
        } else if (!initialPlace.isNullOrBlank()) {
            leaveSelection()
            search.edit(initialPlace)
            submit(localOnly = true)
            onPlaceHandled()
        }
    }
    LaunchedEffect(picking) { camera.picking = picking }
    LaunchedEffect(s.places, movingId, search.selected?.savedId) {
        if (movingId != null && moving == null) {
            leaveSelection()
            vm.toast("這個標點已不存在")
        }
        search.selected?.savedId?.let { id ->
            val updated = s.places.firstOrNull { it.id == id }?.result()
            if (updated == null) search.dismiss() else if (updated != search.selected) search.pick(updated)
        }
    }
    BackHandler(enabled = editingSearch || search.hasContent || expanded || picking || backToDate != null) {
        when {
            editingSearch -> endSearchInput()
            picking -> leaveSelection()
            expanded -> expanded = false
            backToDate != null && (search.selected != null || !search.hasContent) -> backToDate()
            else -> leaveSelection()
        }
    }
    // 保留同一個 MapView；捲動、放大地圖、返回分頁時不重建圖磚。
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val height = if (expanded) (maxHeight - 108.dp).coerceAtLeast(260.dp)
            else (maxHeight * 0.60f).coerceIn(310.dp, 470.dp)
        // 縮放鍵放在標題列，地圖兩側留給頭像、誤差圈與連線。
        val showZoom = expanded || picking
        val fontScale = LocalDensity.current.fontScale
        val titleRoom = maxWidth - (if (backToDate == null) 32.dp else 64.dp) -
            (if (showZoom) 144.dp else 48.dp)
        val title = when {
            !picking -> "地圖"
            titleRoom < 108.dp * fontScale -> if (moving != null) "移動" else "選點"
            moving != null -> "移動標點"
            else -> "選擇位置"
        }
        Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(bottom = if (expanded) 0.dp else 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ScreenHeader(title, onBack = backToDate) {
                if (!picking) {
                    val mine = s.mySharing
                    val info = when {
                        s.demo -> "示範模式"
                        mine?.paused == true -> "已暫停分享"
                        mine?.locationLive == true && owner.status != Locator.Status.OK -> "定位未開啟"
                        mine?.locationLive == true -> "位置分享開啟"
                        else -> "未分享位置"
                    }
                    val symbol = if (mine?.locationLive == true && owner.status == Locator.Status.OK)
                        Icons.Rounded.LocationOn else Icons.Rounded.Lock
                    if (fontScale > 1.4f || titleRoom < (if (s.demo) 155.dp else 188.dp) * fontScale) {
                        if (onSharing != null && s.paired) IconButton(onClick = onSharing) {
                            Icon(symbol, "$info，管理位置分享")
                        }
                    } else {
                        val statusModifier = if (onSharing == null || !s.paired) Modifier else Modifier
                            .clip(CircleShape).clickable(role = Role.Button, onClickLabel = "管理位置分享", onClick = onSharing)
                            .padding(vertical = 8.dp)
                        Box(statusModifier, contentAlignment = Alignment.Center) {
                            Pill(info, Cute.colors.meSoft, MaterialTheme.colorScheme.onSurface, icon = symbol)
                        }
                    }
                }
                if (showZoom) ZoomButtons { step -> endSearchInput(); camera.zoomBy(step) }
                IconButton(onClick = { endSearchInput(); expanded = !expanded; top() }) {
                    Icon(if (expanded) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                        if (expanded) "縮小地圖" else "展開地圖")
                }
            }
            Column(Modifier.padding(horizontal = if (expanded) 6.dp else 14.dp)) {
                Box(Modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(26.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant).testTag("map")) {
                    if (LocalInspectionMode.current) Text("地圖", Modifier.align(Alignment.Center))
                    else OsmMap(
                        if (moving == null) s else s.copy(places = s.places.filterNot { it.id == moving.id }),
                        owner.point, camera, search.selected?.hit, radius.takeIf { picking }, online = connection.available,
                        fallback = offline, showScale = (picking || expanded) && search.selected == null,
                        onTouch = {
                            endSearchInput()
                            owner.cancelFocus()
                            if (search.busy || search.results.isNotEmpty()) search.dismiss(keepText = true)
                        },
                        onTap = { if (!picking) leaveSelection() },
                        onPlace = { if (!picking) choose(it.result()) },
                        onLongPress = { lat, lng ->
                            if (picking) camera.focus(LatLng(lat, lng))
                            else { leaveSelection(); sheet(SheetSpec.PlaceEdit(null, lat, lng)) }
                        },
                    )
                    if (picking) {
                        CenterPicker(camera, radius, onCancel = ::leaveSelection) { point ->
                            camera.takeControl()
                            val actual = camera.selection ?: point
                            val id = movingId
                            leaveSelection()
                            sheet(SheetSpec.PlaceEdit(id, actual.lat, actual.lng, relocating = id != null))
                        }
                    } else {
                        val selected = search.selected
                        if (selected == null && search.results.isEmpty()) {
                            MapShortcuts(s, owner, Modifier.align(Alignment.BottomCenter).padding(10.dp),
                                onMe = {
                                    leaveSelection()
                                    camera.takeControl()
                                    if (!s.demo) owner.point?.let { camera.focus(it, level = 16.3) }
                                    owner.request()
                                },
                                onPair = {
                                    leaveSelection()
                                    owner.cancelFocus()
                                    val a = owner.point
                                    when {
                                        a != null && partner != null -> camera.focus(a, partner)
                                        partner != null -> { camera.focus(partner); vm.toast("先定位自己，就能一起看兩個位置") }
                                        a != null -> { camera.focus(a); vm.toast("目前只有你的位置") }
                                        else -> vm.toast("還沒有兩人的位置")
                                    }
                                },
                                onPartner = {
                                    leaveSelection()
                                    owner.cancelFocus()
                                    if (partner == null) vm.toast(if (s.canSeePartnerLocation) "還沒收到對方的位置" else "對方目前沒有分享位置")
                                    else camera.focus(partner, level = 16.3)
                                }, onAdd = { pickOnMap() })
                        }
                        Column(Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(10.dp)) {
                            MapSearchBar(search, editingSearch,
                                onStart = { owner.cancelFocus(); editingSearch = true },
                                onBlur = { editingSearch = false }, onSearch = { submit() }, close = ::leaveSelection)
                            if (search.results.isNotEmpty()) SearchResults(search.results, ::choose) { submit(includeSaved = false) }
                            else search.message?.let { SearchMessage(it) { search.message = null } }
                        }
                        if (selected != null) {
                            val saved = s.places.firstOrNull { it.id == selected.savedId }
                            PinCard(selected, saved, owner.point, Modifier.align(Alignment.BottomCenter).padding(10.dp),
                                onAdd = {
                                    if (saved != null) editPlace(saved)
                                    else sheet(SheetSpec.PlaceEdit(null, selected.hit.lat, selected.hit.lng, selected.hit.title))
                                },
                                onClose = ::leaveSelection, onMove = { pickOnMap(it) }, onNavigate = { openMapApp(context, selected.point, vm) },
                                onDate = if (s.paired) ({ planDate(selected, saved) }) else null,
                            )
                        }
                    }
                }
                Credits(s.demo || offline)
            }
            if (offline) Row(Modifier.padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.CloudOff, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                TidyText("離線瀏覽 · 仍可定位、查標點和貼上座標",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (!s.demo && !picking) PositionLine(owner)
            if (!expanded) {
                if (s.paired) PartnerLine(show, vm)
                SectionTitle("標點與通知", Modifier.padding(horizontal = 16.dp), trailing = "${s.places.size} 個")
                if (s.places.isEmpty()) {
                    SoftButton("在地圖上選第一個標點", Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        icon = Icons.Rounded.AddLocationAlt, onClick = { pickOnMap() })
                }
                s.places.forEach { p ->
                    key(p.id) {
                        PlaceRow(s, p, onClick = { leaveSelection(); choose(p.result()) }, onEdit = { editPlace(p) })
                    }
                }
                Box(Modifier.padding(horizontal = 16.dp)) {
                    Note("長按地圖可以選點。儲存後兩人都看得到，偵測對方進出時會通知對方。", "🛡️")
                }
            }
        }
    }
}

@Composable
private fun MapShortcuts(
    s: AppState,
    device: DevicePosition,
    modifier: Modifier,
    onMe: () -> Unit,
    onPair: () -> Unit,
    onPartner: () -> Unit,
    onAdd: () -> Unit,
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.weight(1f).shadow(4.dp, CircleShape).background(Cute.colors.card, CircleShape)
            .clip(CircleShape).padding(horizontal = 3.dp), verticalAlignment = Alignment.CenterVertically) {
            @Composable
            fun RowScope.shortcut(title: String, label: String, onClick: () -> Unit, icon: @Composable () -> Unit) {
                Row(Modifier.weight(1f).heightIn(min = 48.dp).clip(CircleShape)
                    .semantics { contentDescription = label }.clickable(role = Role.Button, onClick = onClick),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    icon()
                    if (LocalDensity.current.fontScale < 1.45f) {
                        Spacer(Modifier.width(4.dp))
                        Text(title, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            shortcut("我", "我的位置", onMe) {
                if (device.busy) CircularProgressIndicator(Modifier.size(18.dp), color = Cute.colors.me, strokeWidth = 2.dp)
                else Icon(Icons.Rounded.MyLocation, null, Modifier.size(20.dp), tint = Cute.colors.me)
            }
            shortcut("兩人", "顯示兩人位置", onPair) { IllustratedIcon("💞", Modifier.size(22.dp)) }
            shortcut(s.partnerName, "查看對方的位置", onPartner) {
                Avatar(s.partnerName, Cute.colors.partner, 23.dp, image = s.partner?.avatarUrl)
            }
        }
        FilledIconButton(onClick = onAdd, modifier = Modifier.size(50.dp).shadow(4.dp, CircleShape)) {
            Icon(Icons.Rounded.AddLocationAlt, "新增標點", Modifier.size(26.dp))
        }
    }
}

@Composable
private fun ZoomButtons(zoom: (Int) -> Unit) {
    Row(Modifier.clip(CircleShape).background(Cute.colors.card), verticalAlignment = Alignment.CenterVertically) {
        ZoomStep(Icons.Rounded.Remove, "縮小一級") { zoom(-1) }
        ZoomStep(Icons.Rounded.Add, "放大一級") { zoom(1) }
    }
}

@Composable
private fun ZoomStep(symbol: ImageVector, label: String, onClick: () -> Unit) {
    // 讓 48 dp 全部可按，無須依賴相鄰按鈕延伸的觸控範圍。
    Box(
        Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(symbol, label)
    }
}

@Composable
private fun BoxScope.CenterPicker(camera: MapCamera, radius: Int, onCancel: () -> Unit, onUse: (LatLng) -> Unit) {
    val point = camera.selection
    Column(Modifier.align(Alignment.TopCenter).padding(10.dp).shadow(4.dp, RoundedCornerShape(20.dp))
        .background(Cute.colors.card, RoundedCornerShape(20.dp)).padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Text("拖曳選點 · 半徑 $radius 公尺", style = MaterialTheme.typography.titleSmall)
        point?.let { Text(it.coordinatesText(), style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
    Box(Modifier.align(Alignment.Center).size(12.dp).background(MaterialTheme.colorScheme.primary, CircleShape)
        .border(2.dp, Cute.colors.card, CircleShape))
    Icon(Icons.Rounded.Place, "選取位置", Modifier.align(Alignment.Center).offset(y = (-23).dp).size(52.dp),
        tint = MaterialTheme.colorScheme.primary)
    Row(Modifier.align(Alignment.BottomCenter).padding(10.dp).fillMaxWidth()
        .shadow(4.dp, RoundedCornerShape(24.dp)).background(Cute.colors.card, RoundedCornerShape(24.dp)).padding(6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = onCancel, modifier = Modifier.weight(1f)) { Text("取消") }
        CuteButton("用這個位置", Modifier.weight(2f), enabled = point?.valid == true, small = true) {
            if (point != null) onUse(point)
        }
    }
}

/** 瀏覽時只提供可按的搜尋列，避免 Android 8 在清除焦點時自動選回唯一的文字輸入框。 */
@Composable
private fun MapSearchBar(
    search: MapSearch,
    editing: Boolean,
    onStart: () -> Unit,
    onBlur: () -> Unit,
    onSearch: () -> Unit,
    close: () -> Unit,
) {
    val label = "搜尋地址、標點或座標"
    val prompt = if (LocalDensity.current.fontScale > 1.4f) "搜尋地點或座標" else label
    Row(Modifier.fillMaxWidth().shadow(5.dp, RoundedCornerShape(25.dp)).background(Cute.colors.card).padding(end = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        val activate = if (editing) Modifier else Modifier
            .clickable(role = Role.Button, onClickLabel = "輸入搜尋內容", onClick = onStart)
            .semantics { contentDescription = label }
        Row(Modifier.weight(1f).heightIn(min = 48.dp).then(activate).padding(start = 14.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Search, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(21.dp))
            Spacer(Modifier.width(8.dp))
            val style = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface)
            val hint = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (editing) {
                val requester = remember { FocusRequester() }
                var acquired by remember { mutableStateOf(false) }
                var field by remember(search) { mutableStateOf(TextFieldValue(search.query, TextRange(search.query.length))) }
                BasicTextField(
                    value = field.copy(text = search.query),
                    onValueChange = {
                        field = it
                        if (it.text != search.query) search.edit(it.text)
                    },
                    modifier = Modifier.weight(1f).focusRequester(requester).onFocusChanged {
                        if (it.isFocused) acquired = true else if (acquired) onBlur()
                    }.semantics { contentDescription = label },
                    singleLine = true,
                    textStyle = style,
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search, autoCorrectEnabled = false),
                    keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                    decorationBox = { input ->
                        Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) {
                            if (search.query.isEmpty()) Text(prompt, style = hint, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            input()
                        }
                    },
                )
                LaunchedEffect(requester) { requester.requestFocus() }
            } else {
                Text(search.query.ifEmpty { prompt }, style = if (search.query.isEmpty()) hint else style,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (search.busy) CircularProgressIndicator(Modifier.size(19.dp), color = MaterialTheme.colorScheme.primary, strokeWidth = 2.dp)
        if (search.query.isNotEmpty()) {
            IconButton(onClick = close) { Icon(Icons.Rounded.Close, if (search.busy) "取消搜尋" else "清除", Modifier.size(20.dp)) }
            if (!search.busy) TextButton(onClick = onSearch) { Text("搜尋") }
        }
    }
}

@Composable
private fun SearchResults(hits: List<MapResult>, onPick: (MapResult) -> Unit, addresses: () -> Unit) {
    Column(Modifier.padding(top = 8.dp).fillMaxWidth().shadow(6.dp, RoundedCornerShape(22.dp))
        .background(Cute.colors.card, RoundedCornerShape(22.dp)).clip(RoundedCornerShape(22.dp))
        .verticalScroll(rememberScrollState()).padding(vertical = 4.dp)) {
        if (hits.firstOrNull()?.savedId != null) {
            TextButton(onClick = addresses, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.Search, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("搜尋其他地址")
            }
        }
        hits.forEach { item ->
            val hit = item.hit
            Row(Modifier.fillMaxWidth().heightIn(min = 50.dp).clickable { onPick(item) }.padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                IllustratedIcon(if (item.savedId == null) "📍" else "💗", Modifier.size(24.dp))
                Column(Modifier.weight(1f)) {
                    Text(hit.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (hit.subtitle.isNotEmpty()) Text(hit.subtitle, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun SearchMessage(message: String, close: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp).shadow(4.dp, RoundedCornerShape(20.dp))
        .background(Cute.colors.card, RoundedCornerShape(20.dp)).padding(start = 14.dp),
        verticalAlignment = Alignment.CenterVertically) {
        TidyText(message, Modifier.weight(1f).padding(vertical = 10.dp), style = MaterialTheme.typography.bodyMedium,
            maxLines = 4, overflow = TextOverflow.Ellipsis)
        IconButton(onClick = close) { Icon(Icons.Rounded.Close, "關閉提示", Modifier.size(18.dp)) }
    }
}

@Composable
private fun PinCard(
    item: MapResult, saved: Place?, me: LatLng?, modifier: Modifier, onAdd: () -> Unit, onClose: () -> Unit,
    onMove: (Place) -> Unit, onNavigate: () -> Unit, onDate: (() -> Unit)?,
) {
    val context = LocalContext.current
    val compact = windowNarrowerThan(350.dp) || LocalDensity.current.fontScale > 1.2f
    fun copyCoordinates() {
        context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(
            ClipData.newPlainText("座標", item.point.coordinatesText()))
        if (android.os.Build.VERSION.SDK_INT < 33) android.widget.Toast.makeText(context, "已複製座標", android.widget.Toast.LENGTH_SHORT).show()
    }
    Column(modifier.fillMaxWidth().shadow(4.dp, RoundedCornerShape(22.dp))
        .background(Cute.colors.card, RoundedCornerShape(22.dp)).padding(start = 12.dp, end = 6.dp, bottom = 6.dp, top = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(saved?.name ?: item.hit.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val distance = item.distanceFrom(me)?.let { "距你 " + Fmt.distance(it) }
                val description = if (saved != null && distance != null) "半徑 ${saved.radiusM} 公尺"
                    else item.hit.subtitle.ifBlank { item.point.coordinatesText() }
                Text(if (compact && distance != null) distance else listOfNotNull(distance, description).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = if (compact) 1 else 2, overflow = TextOverflow.Ellipsis)
            }
            if (!compact && onDate != null) {
                TextButton(onClick = onDate, modifier = Modifier.semantics { contentDescription = "在這裡約會" }) {
                    Icon(Icons.Rounded.DateRange, null, Modifier.size(18.dp))
                    Text(" 約會")
                }
            }
            IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, "關閉標記", Modifier.size(18.dp)) }
        }
        if (compact) {
            // 窄螢幕或大字時，每個操作都有自己的寬度。圖示下只放動詞，讀屏仍可讀出完整名稱。
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                PinAction("複製", "複製座標", Icons.Rounded.ContentCopy, onClick = ::copyCoordinates)
                PinAction("導航", "導航至選定地點", Icons.Rounded.Directions, onClick = onNavigate)
                if (saved != null) PinAction("移動", "移動標點", Icons.Rounded.OpenWith) { onMove(saved) }
                if (onDate != null) PinAction("約會", "在這裡約會", Icons.Rounded.DateRange, onClick = onDate)
                if (saved != null) PinAction("編輯", "編輯標點", Icons.Rounded.Edit, primary = true, onClick = onAdd)
                else PinAction("新增", "新增標點", Icons.Rounded.AddLocationAlt, primary = true, onClick = onAdd)
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = ::copyCoordinates) { Icon(Icons.Rounded.ContentCopy, "複製座標", Modifier.size(19.dp)) }
                TextButton(onClick = onNavigate) {
                    Icon(Icons.Rounded.Directions, null, Modifier.size(19.dp))
                    Text(" 導航")
                }
                if (saved != null) {
                    TextButton(onClick = { onMove(saved) }, modifier = Modifier.semantics { contentDescription = "移動標點" }) { Text("移動") }
                }
                Spacer(Modifier.width(4.dp))
                CuteButton(if (saved != null) "編輯標點" else "新增標點", Modifier.weight(1f), small = true, onClick = onAdd)
            }
        }
    }
}

@Composable
private fun RowScope.PinAction(label: String, description: String, icon: ImageVector,
    primary: Boolean = false, onClick: () -> Unit) {
    val ink = if (primary) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary
    Column(Modifier.weight(1f).heightIn(min = 52.dp).clip(RoundedCornerShape(16.dp))
        .then(if (primary) Modifier.background(MaterialTheme.colorScheme.primary) else Modifier)
        .semantics { contentDescription = description }.clickable(role = Role.Button, onClick = onClick)
        .padding(vertical = 5.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)) {
        Icon(icon, null, Modifier.size(19.dp), tint = ink)
        Text(label, style = MaterialTheme.typography.labelSmall, color = ink, maxLines = 1)
    }
}

private fun openMapApp(context: Context, point: LatLng, vm: AppViewModel) {
    val coords = point.coordinatesText().replace(" ", "")
    for (uri in listOf("google.navigation:q=$coords", "geo:$coords?q=$coords")) {
        if (runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uri))) }.isSuccess) return
    }
    vm.toast("沒有可用的地圖 App，可先複製座標")
}

@Composable
private fun Credits(localMap: Boolean) {
    val context = LocalContext.current
    var show by remember { mutableStateOf(false) }
    val links = buildList {
        add("© OpenStreetMap 貢獻者" to "https://www.openstreetmap.org/copyright")
        if (localMap) {
            add("OpenFreeMap" to "https://openfreemap.org/")
            add("© OpenMapTiles" to "https://openmaptiles.org/")
            add("資料授權 ODbL 1.0" to "https://opendatacommons.org/licenses/odbl/1-0/")
        }
    }
    Text(if (localMap) "OpenFreeMap · © OpenMapTiles · © OpenStreetMap" else "地圖資料 © OpenStreetMap 貢獻者",
        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.clip(RoundedCornerShape(14.dp)).clickable(onClickLabel = "檢視地圖資料授權") { show = true }
            .padding(horizontal = 6.dp, vertical = 5.dp))
    if (show) AlertDialog(onDismissRequest = { show = false }, title = { Text("地圖資料來源") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (localMap) TidyText("台北市部分區域可離線瀏覽，街道與站名為簡化資料。")
                links.forEach { (name, url) ->
                    TextButton(onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } }) { Text(name) }
                }
            }
        }, confirmButton = { TextButton(onClick = { show = false }) { Text("完成") } })
}

/** Wi-Fi 已連線也可能還要登入。允許繼續讀取圖磚，同時提供本機底圖。 */
private data class MapConnection(val available: Boolean, val validated: Boolean)

private fun NetworkCapabilities?.connection() = MapConnection(
    available = this?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true,
    validated = this?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true,
)

@Composable
private fun rememberMapConnection(): MapConnection {
    val context = LocalContext.current
    val cm = remember(context) { context.getSystemService(ConnectivityManager::class.java) }
        ?: return MapConnection(true, true)
    val initial = remember(cm) { cm.getNetworkCapabilities(cm.activeNetwork).connection() }
    val state by produceState(initial, cm) {
        val observer = object : ConnectivityManager.NetworkCallback() {
            private var active = cm.activeNetwork

            override fun onAvailable(network: Network) {
                active = network
            }
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                if (active == network) value = caps.connection()
            }
            override fun onLost(network: Network) {
                if (active == network) {
                    active = null
                    value = MapConnection(false, false)
                }
            }
        }
        val registered = runCatching { cm.registerDefaultNetworkCallback(observer) }.isSuccess
        awaitDispose { if (registered) runCatching { cm.unregisterNetworkCallback(observer) } }
    }
    return state
}

@Composable
private fun PositionLine(owner: DevicePosition) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.MyLocation, null, Modifier.size(17.dp), tint = Cute.colors.me)
        TidyText(owner.message, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        TextButton(onClick = if (owner.busy) owner.cancel else owner.request) { Text(owner.action) }
    }
}

@Composable
private fun PartnerLine(s: AppState, vm: AppViewModel) {
    val partner = s.sharedLocation?.point
    val scope = rememberCoroutineScope()
    var waiting by remember(s.couple?.id, s.canSeePartnerLocation) { mutableStateOf(false) }
    fun ask() {
        val repo = vm.repo.value ?: return
        if (waiting || !repo.state.value.canSeePartnerLocation) return
        waiting = true
        scope.launch {
            try {
                val before = repo.state.value.sharedLocation?.point?.recordedAt
                val answer = withTimeoutOrNull(20_000) {
                    if (!repo.locatePartner()) return@withTimeoutOrNull "對方的手機目前不在線上"
                    val update = repo.state.first { st ->
                        !st.canSeePartnerLocation || st.sharedLocation?.point?.recordedAt?.let { before == null || it > before } == true
                    }
                    if (update.canSeePartnerLocation) "已收到新位置" else "對方已停止分享位置"
                }
                if (vm.repo.value === repo) vm.toast(answer ?: "尚未收到新位置，稍後可以再試")
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                vm.toast("目前無法請求位置，請確認網路連線")
            } finally {
                waiting = false
            }
        }
    }
    val separateButton = LocalDensity.current.fontScale > 1.25f || windowNarrowerThan(340.dp)
    Box(Modifier.padding(horizontal = 14.dp)) {
        CuteCard(padding = PaddingValues(horizontal = 13.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Avatar(s.partnerName, Cute.colors.partner, 40.dp, image = s.partner?.avatarUrl)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    val fresh = partner?.recent() == true
                    val label = if (fresh) "${s.partnerName} ${Derived.partnerWhere(s)}" else s.partnerName
                    TidyText(label, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    val subtitle = when {
                        s.partnerSharing?.paused == true -> "暫停分享中"
                        !s.canSeePartnerLocation -> "沒有分享位置"
                        waiting -> "已請求定位，等待手機回報…"
                        partner == null -> "還沒收到位置"
                        !fresh -> "上次定位 " + Fmt.rel(partner.recordedAt)
                        else -> listOfNotNull(Derived.distanceText(s, "相距"), partner.precision(), Fmt.rel(partner.recordedAt))
                            .joinToString(" · ")
                    }
                    TidyText(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (s.canSeePartnerLocation && !separateButton) {
                    if (waiting) CircularProgressIndicator(Modifier.padding(12.dp).size(20.dp), strokeWidth = 2.dp)
                    else SoftButton("找找看", small = true, onClick = ::ask)
                }
            }
            if (s.canSeePartnerLocation && separateButton) {
                SoftButton(if (waiting) "等待回報…" else "找找看", Modifier.fillMaxWidth(), enabled = !waiting,
                    small = true, onClick = ::ask)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlaceRow(s: AppState, p: Place, onClick: () -> Unit, onEdit: () -> Unit) {
    val watch = when (p.watchUser) { null -> "兩人"; s.myId -> "我"; else -> s.partnerName }
    val flags = listOfNotNull("抵達".takeIf { p.notifyArrive }, "離開".takeIf { p.notifyLeave }).joinToString("、").ifEmpty { "不" }
    val here = s.partnerInside.any { it.id == p.id }
    Row(Modifier.padding(horizontal = 14.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp))
        .background(Cute.colors.card).clickable(role = Role.Button, onClickLabel = "在地圖查看", onClick = onClick)
        .padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        EmojiBubble(placeEmoji(p.icon), if (p.watchUser == s.myId) Cute.colors.meSoft else Cute.colors.partnerSoft, 42.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(p.name, Modifier.align(Alignment.CenterVertically), style = MaterialTheme.typography.titleSmall)
                if (here) Pill("${s.partnerName} 在這", MaterialTheme.colorScheme.secondaryContainer,
                    MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.align(Alignment.CenterVertically))
            }
            TidyText("$watch · ${p.radiusM} 公尺 · ${flags}通知", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        IconButton(onClick = onEdit) {
            Icon(Icons.Rounded.Edit, "編輯${p.name}", Modifier.size(19.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** 多視窗、分割畫面或摺疊時改用目前 App 視窗的實際寬度。 */
@Composable
private fun windowNarrowerThan(limit: Dp): Boolean {
    val width = LocalWindowInfo.current.containerSize.width
    return width < with(LocalDensity.current) { limit.roundToPx() }
}
