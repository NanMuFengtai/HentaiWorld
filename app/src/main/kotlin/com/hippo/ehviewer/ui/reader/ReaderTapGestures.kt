package com.hippo.ehviewer.ui.reader

import android.os.SystemClock
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import com.hippo.ehviewer.util.AppLog
import kotlinx.coroutines.withTimeoutOrNull

private const val TAG = "READER-TAP"

/**
 * 阅读器的点按手势：**抬手就翻页**，不等长按超时。
 *
 * 为什么不用 `detectTapGestures`：那套 API 要同时服务 `onLongPress` / `onDoubleTap`，
 * 单击必须等判定窗口过去才能确定；设备端实测「注入 → 页面变化」343ms，手感就是点了没反应。
 * 这里把三种手势拆开，各走各的最短路径：
 *
 * 1. **单击**：抬手且没有超过 `touchSlop` 的位移 → 立刻回调；
 * 2. **长按**：按住超过 `longPressTimeoutMillis` 才回调，之后吃掉事件直到抬手；
 * 3. **滑动 / 多指**：出现超过 `touchSlop` 的位移或第二根手指就**立刻退出、不消费事件**，
 *    横向翻页与双指缩放照旧交给 pager / zoomable。
 *
 * 走 [PointerEventPass.Initial]（父节点先看），抬手事件能在下层 zoomable 的单击判定之前被消费，
 * 避免「立即翻页」和「zoomable 延迟单击」各翻一次。
 *
 * 代价（报告里明写）：双击缩放要先分辨「第二击来不来」，天然要等一个双击窗口。
 * 要「点了立刻有反应」，翻页区就不能再等双击，所以双击缩放让给捏合缩放。
 */
suspend fun PointerInputScope.detectReaderTap(
    onTap: (Offset) -> Unit,
    onLongPress: (Offset) -> Unit,
) = awaitEachGesture {
    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
    val downAt = SystemClock.uptimeMillis()
    when (val outcome = awaitTapOutcome(down)) {
        is TapOutcome.Up -> {
            outcome.change.consume()
            // 质检量 tap 延迟用这一行：手指按下到真正回调翻页的毫秒数（不含系统注入耗时）
            AppLog.i(TAG, "tap handled in ${SystemClock.uptimeMillis() - downAt}ms")
            onTap(outcome.change.position)
        }
        TapOutcome.Timeout -> {
            onLongPress(down.position)
            consumeUntilUp(down)
        }
        TapOutcome.Cancelled -> Unit
    }
}

private sealed interface TapOutcome {
    data class Up(val change: PointerInputChange) : TapOutcome
    data object Timeout : TapOutcome
    data object Cancelled : TapOutcome
}

/**
 * 等这一次按下的结果：抬手（[TapOutcome.Up]）、超时（[TapOutcome.Timeout]）、
 * 或者放弃（滑动/多指/事件被别处消费，[TapOutcome.Cancelled]）。
 */
private suspend fun AwaitPointerEventScope.awaitTapOutcome(down: PointerInputChange): TapOutcome {
    val slop = viewConfiguration.touchSlop
    var outcome: TapOutcome = TapOutcome.Timeout
    withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            // 第二根手指落下：这是缩放，不是点按
            if (event.changes.count { it.pressed } > 1) {
                outcome = TapOutcome.Cancelled
                return@withTimeoutOrNull
            }
            val change = event.changes.firstOrNull { it.id == down.id }
            if (change == null) {
                outcome = TapOutcome.Cancelled
                return@withTimeoutOrNull
            }
            // 明显位移：这是滑动翻页
            if ((change.position - down.position).getDistance() > slop) {
                outcome = TapOutcome.Cancelled
                return@withTimeoutOrNull
            }
            if (!change.pressed) {
                outcome = TapOutcome.Up(change)
                return@withTimeoutOrNull
            }
        }
    }
    return outcome
}

/** 长按之后把到抬手为止的事件吃掉，别再触发滑动。 */
private suspend fun AwaitPointerEventScope.consumeUntilUp(down: PointerInputChange) {
    while (true) {
        val event = awaitPointerEvent(PointerEventPass.Initial)
        val change = event.changes.firstOrNull { it.id == down.id } ?: return
        if (!change.pressed) return
        change.consume()
    }
}
