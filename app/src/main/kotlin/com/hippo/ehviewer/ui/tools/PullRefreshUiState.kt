package com.hippo.ehviewer.ui.tools

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import com.hippo.ehviewer.util.AppLog
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** 下拉后最多等多久让「加载开始」；没开始说明这次刷新没发出请求（例如未登录直接返回）。 */
private const val REFRESH_START_WAIT_MS = 600L

/** 指示器最多转多久。超过就收，哪怕源还卡在 loading——不能让它一直占着竖向手势。 */
private const val REFRESH_MAX_WAIT_MS = 8_000L

/**
 * 下拉刷新指示器的状态机。
 *
 * 为什么不直接 `isRefreshing = isLoading`：某个源卡在 loading 时指示器会一直转，
 * 而 PullToRefreshBox 在刷新态会吃掉竖向手势（连上滑都不响应）。
 * 所以指示器只跟「用户下拉过」这个事件走，并且有上限：
 *  - 下拉先置 true、调一次 onRefresh；
 *  - 最多等 600ms 看加载是否真的开始，没开始（reload 是空操作）立刻收；
 *  - 开始后等它结束，但最多 8 秒；超时也收，列表自己的加载/错误状态不受影响。
 */
@Stable
class PullRefreshUiState internal constructor(
    private val refreshing: MutableState<Boolean>,
    private val onTrigger: () -> Unit,
) {
    val isRefreshing: Boolean get() = refreshing.value

    fun refresh() = onTrigger()
}

/**
 * 给 PullToRefreshBox 用的下拉刷新状态。
 *
 * [isLoading] 只用来判断「这一轮刷新结束了没有」，不直接决定指示器；
 * [onRefresh] 是真正发请求的动作。
 */
@Composable
fun rememberPullRefresh(
    isLoading: () -> Boolean,
    onRefresh: () -> Unit,
): PullRefreshUiState {
    val refreshing = remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val latestLoading = rememberUpdatedState(isLoading)
    val latestOnRefresh = rememberUpdatedState(onRefresh)
    return remember {
        PullRefreshUiState(refreshing) trigger@{
            if (refreshing.value) return@trigger
            refreshing.value = true
            latestOnRefresh.value()
            scope.launch {
                val t0 = SystemClock.elapsedRealtime()
                AppLog.i("PULL-REFRESH", "start")
                val started = withTimeoutOrNull(REFRESH_START_WAIT_MS) {
                    snapshotFlow { latestLoading.value() }.first { it }
                }
                var finished = false
                if (started == true) {
                    finished = withTimeoutOrNull(REFRESH_MAX_WAIT_MS) {
                        snapshotFlow { latestLoading.value() }.first { !it }
                        true
                    } == true
                }
                refreshing.value = false
                AppLog.i(
                    "PULL-REFRESH",
                    "end started=${started == true} finished=$finished elapsed=${SystemClock.elapsedRealtime() - t0}ms",
                )
            }
        }
    }
}
