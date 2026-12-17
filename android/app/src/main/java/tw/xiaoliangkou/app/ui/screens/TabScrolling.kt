package tw.xiaoliangkou.app.ui.screens

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filter

/** A second tap scrolls the existing page. No new back-stack entry or lost form state. */
internal val LocalReselections = staticCompositionLocalOf<SharedFlow<String>?> { null }

@Composable
internal fun OnTabReselected(route: String, returnToTop: suspend () -> Unit) {
    val events = LocalReselections.current ?: return
    val current by rememberUpdatedState(returnToTop)
    LaunchedEffect(events, route) {
        events.filter { it == route }.collectLatest { current() }
    }
}

@Composable
internal fun rememberTabListState(route: String): LazyListState {
    val list = rememberLazyListState()
    OnTabReselected(route) { list.animateScrollToItem(0) }
    return list
}
