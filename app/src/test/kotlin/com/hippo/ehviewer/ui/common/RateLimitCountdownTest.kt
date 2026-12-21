package com.hippo.ehviewer.ui.common

import com.ehviewer.core.i18n.R
import com.hippo.ehviewer.error.ErrorAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RateLimitCountdownTest {

    @Test
    fun `源给秒数优先，缺失或负数按兜底处理`() {
        assertEquals(45L, rateLimitWaitSeconds(45L))
        assertEquals(0L, rateLimitWaitSeconds(0L))
        assertEquals(0L, rateLimitWaitSeconds(-5L))
        assertEquals(DEFAULT_RATE_LIMIT_WAIT_SECONDS, rateLimitWaitSeconds(null))
        assertEquals(30L, DEFAULT_RATE_LIMIT_WAIT_SECONDS)
    }

    @Test
    fun `截止时刻乘法加法饱和不溢出`() {
        assertEquals(3_000L, rateLimitDeadlineElapsedMs(1_000L, 2L))
        assertEquals(1_000L, rateLimitDeadlineElapsedMs(1_000L, 0L))
        assertEquals(1_000L, rateLimitDeadlineElapsedMs(1_000L, -3L))
        assertEquals(Long.MAX_VALUE, rateLimitDeadlineElapsedMs(Long.MAX_VALUE - 500L, 1L))
        assertEquals(Long.MAX_VALUE, rateLimitDeadlineElapsedMs(0L, Long.MAX_VALUE))
        assertEquals(Long.MAX_VALUE, rateLimitDeadlineElapsedMs(1_000L, Long.MAX_VALUE / 1000L))
        assertEquals(0L, rateLimitDeadlineElapsedMs(-100L, 0L))
    }

    @Test
    fun `剩余秒数向上取整、到点归零且不从负值开始`() {
        assertEquals(9L, rateLimitRemainingSeconds(10_000L, 1_000L))
        assertEquals(10L, rateLimitRemainingSeconds(10_000L, 1L))
        assertEquals(1L, rateLimitRemainingSeconds(10_000L, 9_001L))
        assertEquals(0L, rateLimitRemainingSeconds(10_000L, 10_000L))
        assertEquals(0L, rateLimitRemainingSeconds(10_000L, 20_000L))
        assertEquals(0L, rateLimitRemainingSeconds(10_000L, Long.MAX_VALUE))
        assertTrue(rateLimitRemainingSeconds(Long.MAX_VALUE, 0L) > 0L)
        assertEquals(1L, rateLimitRemainingSeconds(Long.MAX_VALUE, Long.MAX_VALUE - 1L))
        assertEquals(0L, rateLimitRemainingSeconds(Long.MAX_VALUE, Long.MAX_VALUE))
    }

    @Test
    fun `倒计时文案按秒分小时天人话显示`() {
        assertLabel(R.string.error_rate_limit_retry_in_seconds, listOf(30L), rateLimitCountdownLabel(30L, false))
        assertEquals(listOf(59L), rateLimitCountdownLabel(59L, false)?.args)
        assertLabel(R.string.error_rate_limit_retry_in_minutes, listOf(1L, 0L), rateLimitCountdownLabel(60L, false))
        assertLabel(R.string.error_rate_limit_retry_in_minutes, listOf(1L, 30L), rateLimitCountdownLabel(90L, false))
        assertLabel(R.string.error_rate_limit_retry_in_minutes, listOf(59L, 59L), rateLimitCountdownLabel(3599L, false))
        assertLabel(R.string.error_rate_limit_retry_in_hours, listOf(1L, 0L), rateLimitCountdownLabel(3600L, false))
        assertLabel(R.string.error_rate_limit_retry_in_hours, listOf(1L, 1L), rateLimitCountdownLabel(3660L, false))
        assertLabel(R.string.error_rate_limit_retry_in_hours, listOf(23L, 59L), rateLimitCountdownLabel(86399L, false))
        assertLabel(R.string.error_rate_limit_retry_in_days, listOf(1L, 0L), rateLimitCountdownLabel(86400L, false))
        assertLabel(R.string.error_rate_limit_retry_in_days, listOf(1L, 1L), rateLimitCountdownLabel(90000L, false))
        assertLabel(
            R.string.error_rate_limit_retry_in_days,
            listOf(365L, 0L),
            rateLimitCountdownLabel(MAX_RATE_LIMIT_DISPLAY_SECONDS, false),
        )
    }

    @Test
    fun `无秒数兜底显示约30秒，超大值统一长等待文案`() {
        val approx = rateLimitCountdownLabel(30L, approximate = true)
        assertNotNull(approx)
        assertEquals(R.string.error_rate_limit_retry_approx_seconds, approx?.formatRes)
        assertEquals(listOf(30L), approx?.args)
        assertEquals(
            R.string.error_rate_limit_retry_approx_seconds,
            rateLimitCountdownLabel(1L, approximate = true)?.formatRes,
        )
        val huge = rateLimitCountdownLabel(MAX_RATE_LIMIT_DISPLAY_SECONDS + 1L, approximate = false)
        assertNotNull(huge)
        assertEquals(R.string.error_rate_limit_retry_in_long, huge?.formatRes)
        assertTrue(huge?.args?.isEmpty() == true)
        assertEquals(R.string.error_rate_limit_retry_in_long, rateLimitCountdownLabel(Long.MAX_VALUE, false)?.formatRes)
    }

    @Test
    fun `归零和负数没有倒计时文案`() {
        assertNull(rateLimitCountdownLabel(0L, false))
        assertNull(rateLimitCountdownLabel(0L, true))
        assertNull(rateLimitCountdownLabel(-1L, false))
    }

    @Test
    fun `倒计时只拦重试类动作，返回换源登录下一页不拦`() {
        assertTrue(isRateLimitRetryAction(ErrorAction.RETRY))
        assertTrue(isRateLimitRetryAction(ErrorAction.RETRY_LATER))
        assertTrue(isRateLimitRetryAction(ErrorAction.RETRY_CURRENT_PAGE))
        listOf(
            ErrorAction.BACK,
            ErrorAction.SWITCH_SOURCE,
            ErrorAction.LOGIN,
            ErrorAction.NEXT_PAGE,
            ErrorAction.VIEW_DOWNLOADS,
            ErrorAction.RELOAD,
        ).forEach { action ->
            assertFalse(action.name, isRateLimitRetryAction(action))
        }
    }

    @Test
    fun `倒计时状态固定截止时刻并可注入时钟推进到归零`() {
        val startedAt = 100_000L
        val wait = rateLimitWaitSeconds(45L)
        val deadline = rateLimitDeadlineElapsedMs(startedAt, wait)
        val state = RateLimitCountdownState(
            deadlineElapsedMs = deadline,
            approximate = false,
            initialRemainingSeconds = rateLimitRemainingSeconds(deadline, startedAt),
        )
        assertEquals(45L, state.remainingSeconds)
        assertTrue(state.active)
        state.update(startedAt + 1_000L)
        assertEquals(44L, state.remainingSeconds)
        state.update(startedAt + 44_500L)
        assertEquals(1L, state.remainingSeconds)
        assertTrue(state.active)
        state.update(startedAt + 45_000L)
        assertEquals(0L, state.remainingSeconds)
        assertFalse(state.active)
        state.update(startedAt + 60_000L)
        assertEquals(0L, state.remainingSeconds)
    }

    private fun assertLabel(
        expectedRes: Int,
        expectedArgs: List<Long>,
        actual: RateLimitCountdownLabel?,
    ) {
        assertNotNull(actual)
        assertEquals(expectedRes, actual?.formatRes)
        assertEquals(expectedArgs, actual?.args)
    }
}
