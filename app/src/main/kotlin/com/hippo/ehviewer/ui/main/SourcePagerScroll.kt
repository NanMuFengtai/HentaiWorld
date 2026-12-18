package com.hippo.ehviewer.ui.main

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

/**
 * 「点当前源标签 / 二级栏目回顶」的令牌：宿主改成新值，当前 Pager 页观察后把自己的列表滚回顶部。
 *
 * 只滚当前页的列表状态，不重新发请求、不重建页面。
 */
@Stable
class SourcePagerScrollToTopState(private val onRequest: () -> Unit = {}) {
    var token by mutableIntStateOf(0)
        private set

    fun request() {
        token++
        onRequest()
    }
}

val LocalSourcePagerScrollToTop = compositionLocalOf<SourcePagerScrollToTopState?> { null }

/**
 * 列表页的「刷新 / 重新加载 / 程序化回顶」复位把柄。
 *
 * 每次 [request] 递增 [token]，非宿主页把它传给 `SearchBarScreen.collapseResetKey`，
 * 让顶栏强制回到展开态；宿主连页内则顺带调用宿主的回顶令牌，同时展开宿主顶栏。
 */
@Stable
class HeaderRefreshResetState internal constructor() {
    var token by mutableIntStateOf(0)
        private set

    internal var requestHost: (() -> Unit)? = null

    fun request() {
        token++
        requestHost?.invoke()
    }
}

@Composable
fun rememberHeaderRefreshReset(): HeaderRefreshResetState {
    val host = LocalSourcePagerScrollToTop.current
    val state = remember { HeaderRefreshResetState() }
    SideEffect {
        state.requestHost = host?.let { handle -> { handle.request() } }
    }
    return state
}

@Composable
fun SourcePagerScrollToTopEffect(scrollToTop: suspend () -> Unit) {
    val state = LocalSourcePagerScrollToTop.current ?: return
    val token = state.token
    // 新进入的组合只认之后发生的「点当前栏目」事件，不能把切换前留下的令牌当成一次回顶。
    val initialToken = remember(state) { token }
    LaunchedEffect(token) {
        if (token > initialToken) scrollToTop()
    }
}
