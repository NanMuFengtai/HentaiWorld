package com.hippo.ehviewer.ui.common

import android.os.SystemClock
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.ehviewer.core.i18n.R
import com.hippo.ehviewer.error.ErrorAction
import kotlinx.coroutines.delay

/** 源没有给出可解析的等待秒数时的兜底（用户已确认 30 秒，并显示「约」）。 */
const val DEFAULT_RATE_LIMIT_WAIT_SECONDS: Long = 30L

/** 超过一年只显示统一的长等待文案，避免把超长秒数展示成巨大数字。 */
const val MAX_RATE_LIMIT_DISPLAY_SECONDS: Long = 365L * 24L * 60L * 60L

/** 源给出的秒数优先（负数按 0 处理）；没有秒数才用 30 秒兜底。 */
fun rateLimitWaitSeconds(retryAfterSeconds: Long?): Long = retryAfterSeconds?.coerceAtLeast(0L) ?: DEFAULT_RATE_LIMIT_WAIT_SECONDS

/** 开始时刻 + 等待秒数 → 截止时刻（单调时钟毫秒）；乘加都做饱和保护，不溢出。 */
fun rateLimitDeadlineElapsedMs(startElapsedMs: Long, waitSeconds: Long): Long {
    val start = startElapsedMs.coerceAtLeast(0L)
    val seconds = waitSeconds.coerceAtLeast(0L)
    if (seconds > (Long.MAX_VALUE - start) / 1000L) return Long.MAX_VALUE
    val delta = seconds * 1000L
    return if (delta > Long.MAX_VALUE - start) Long.MAX_VALUE else start + delta
}

/** 剩余等待秒数：向上取整，已到/超过截止时刻为 0，绝不返回负数。 */
fun rateLimitRemainingSeconds(deadlineElapsedMs: Long, nowElapsedMs: Long): Long {
    val deadline = deadlineElapsedMs.coerceAtLeast(0L)
    val now = nowElapsedMs.coerceAtLeast(0L)
    if (deadline <= now) return 0L
    val diff = deadline - now
    return diff / 1000L + if (diff % 1000L == 0L) 0L else 1L
}

/** 倒计时按钮文案：资源 id + 最多两个整数参数；由 UI 用 stringResource 渲染。 */
data class RateLimitCountdownLabel(
    @StringRes val formatRes: Int,
    val args: List<Long> = emptyList(),
)

/**
 * 剩余秒数 → 人话倒计时文案。
 * - `approximate` 仅用于源未给秒数的 30 秒兜底（显示「约 N 秒后」）；
 * - 秒/分/小时/天按档位显示；超过 [MAX_RATE_LIMIT_DISPLAY_SECONDS] 用统一长等待文案；
 * - 已归零返回 null，按钮恢复普通重试文案。
 */
fun rateLimitCountdownLabel(remainingSeconds: Long, approximate: Boolean): RateLimitCountdownLabel? {
    if (remainingSeconds <= 0L) return null
    if (remainingSeconds > MAX_RATE_LIMIT_DISPLAY_SECONDS) {
        return RateLimitCountdownLabel(R.string.error_rate_limit_retry_in_long)
    }
    return when {
        approximate && remainingSeconds < 60L -> RateLimitCountdownLabel(
            R.string.error_rate_limit_retry_approx_seconds,
            listOf(remainingSeconds),
        )
        remainingSeconds < 60L -> RateLimitCountdownLabel(
            R.string.error_rate_limit_retry_in_seconds,
            listOf(remainingSeconds),
        )
        remainingSeconds < 3600L -> RateLimitCountdownLabel(
            R.string.error_rate_limit_retry_in_minutes,
            listOf(remainingSeconds / 60L, remainingSeconds % 60L),
        )
        remainingSeconds < 86400L -> RateLimitCountdownLabel(
            R.string.error_rate_limit_retry_in_hours,
            listOf(remainingSeconds / 3600L, (remainingSeconds % 3600L) / 60L),
        )
        else -> RateLimitCountdownLabel(
            R.string.error_rate_limit_retry_in_days,
            listOf(remainingSeconds / 86400L, (remainingSeconds % 86400L) / 3600L),
        )
    }
}

/** 倒计时期间需要禁用的重试类动作；返回 / 换源 / 去登录 / 下一页 / 查看已下载等不受影响。 */
fun isRateLimitRetryAction(action: ErrorAction): Boolean = when (action) {
    ErrorAction.RETRY, ErrorAction.RETRY_LATER, ErrorAction.RETRY_CURRENT_PAGE -> true
    else -> false
}

/**
 * 倒计时状态的 remember key：除了秒数/开关，还必须包含每次新错误的唯一标识，
 * 否则连续两次同秒数限流（常见固定 30 秒兜底）会停在旧截止时刻。
 */
fun rateLimitCountdownKey(
    retryAfterSeconds: Long?,
    enabled: Boolean,
    approximate: Boolean,
    resetKey: Any?,
): List<Any?> = listOf(retryAfterSeconds, enabled, approximate, resetKey)

@Stable
class RateLimitCountdownState internal constructor(
    val deadlineElapsedMs: Long,
    val approximate: Boolean,
    initialRemainingSeconds: Long,
) {
    var remainingSeconds by mutableLongStateOf(initialRemainingSeconds)
        private set

    val active: Boolean get() = remainingSeconds > 0L

    internal fun update(nowElapsedMs: Long) {
        remainingSeconds = rateLimitRemainingSeconds(deadlineElapsedMs, nowElapsedMs)
    }
}

/**
 * 可复用的倒计时状态（基于 `SystemClock.elapsedRealtime()`，不受系统时间改动影响）。
 *
 * 截止时刻在首次组合时按收到的秒数固定下来，后续重组不会重置；
 * 每秒按注入的 [clock] 重算剩余秒数，归零后不再自动触发任何请求。
 * [resetKey] 变化（例如新的 [UiError.token]）会重建倒计时，即使秒数相同。
 * [clock] 可注入用于平台/测试。
 */
@Composable
fun rememberRateLimitCountdown(
    retryAfterSeconds: Long?,
    enabled: Boolean = true,
    approximate: Boolean = retryAfterSeconds == null,
    resetKey: Any? = Unit,
    clock: () -> Long = { SystemClock.elapsedRealtime() },
): RateLimitCountdownState {
    val currentClock by rememberUpdatedState(clock)
    val waitSeconds = if (enabled) rateLimitWaitSeconds(retryAfterSeconds) else 0L
    val key = rateLimitCountdownKey(retryAfterSeconds, enabled, approximate, resetKey)
    val state = remember(key) {
        val now = currentClock()
        val deadline = rateLimitDeadlineElapsedMs(now, waitSeconds)
        RateLimitCountdownState(
            deadlineElapsedMs = deadline,
            approximate = approximate,
            initialRemainingSeconds = rateLimitRemainingSeconds(deadline, now),
        )
    }
    LaunchedEffect(state) {
        state.update(currentClock())
        while (state.active) {
            delay(1000L)
            state.update(currentClock())
        }
    }
    return state
}

@Composable
fun rateLimitCountdownText(label: RateLimitCountdownLabel?): String? {
    if (label == null) return null
    return when (label.args.size) {
        0 -> stringResource(label.formatRes)
        1 -> stringResource(label.formatRes, label.args[0])
        else -> stringResource(label.formatRes, label.args[0], label.args[1])
    }
}

/**
 * 页面级门禁：当前错误是限流且等待未结束时为 true。
 * 供错误区之外的刷新按钮、下拉刷新和自动翻页入口做同样的禁用，避免绕过错误区按钮。
 */
@Composable
fun rememberRateLimitRetryBlocked(error: UiError?): Boolean = rememberRateLimitRetryBlocked(
    retryAfterSeconds = error?.retryAfterSeconds,
    enabled = error?.rateLimited == true,
    resetKey = error?.token ?: 0L,
)

@Composable
fun rememberRateLimitRetryBlocked(
    retryAfterSeconds: Long?,
    enabled: Boolean,
    resetKey: Any? = Unit,
): Boolean {
    val countdown = rememberRateLimitCountdown(
        retryAfterSeconds = retryAfterSeconds,
        enabled = enabled,
        resetKey = resetKey,
    )
    return enabled && countdown.active
}
