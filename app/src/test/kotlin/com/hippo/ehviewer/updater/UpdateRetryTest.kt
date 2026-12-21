package com.hippo.ehviewer.updater

import com.hippo.ehviewer.error.HttpRateLimitException
import com.hippo.ehviewer.update.GITHUB_RATE_LIMIT_MESSAGE
import com.hippo.ehviewer.update.gitHubDownloadFailure
import com.hippo.ehviewer.update.gitHubRateLimitException
import com.hippo.ehviewer.update.isGitHubRateLimitStatus
import com.hippo.ehviewer.update.isRateLimitFailure
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * ⑥ 更新检查：成功才写时间戳、失败 30 分钟退避、403/429 限流文案、双源失败优先限流错误。
 */
class UpdateRetryTest {
    private val now = 2_000_000_000L
    private val interval = 7
    private val day = 24L * 60 * 60

    @Test
    fun notDueBeforeIntervalAndDueAfterIt() {
        assertFalse(shouldCheckForUpdate(now, now - 6 * day, 0, interval))
        assertTrue(shouldCheckForUpdate(now, now - 8 * day, 0, interval))
        // 上次成功很久以前，但上次尝试就是成功那一刻之后没失败过：不触发退避
        assertTrue(shouldCheckForUpdate(now, now - 8 * day, now - 8 * day, interval))
    }

    @Test
    fun failedAttemptBacksOffFor30MinutesThenRetries() {
        val lastSuccess = now - 8 * day
        // 10 分钟前刚失败：不自动重试
        assertFalse(shouldCheckForUpdate(now, lastSuccess, now - 600, interval))
        // 29 分 59 秒：仍在退避
        assertFalse(shouldCheckForUpdate(now, lastSuccess, now - 1799, interval))
        // 满 30 分钟：允许下次启动重试
        assertTrue(shouldCheckForUpdate(now, lastSuccess, now - 1800, interval))
    }

    @Test
    fun forceCheckIgnoresBackoffAndDisabledAutoCheck() {
        val lastSuccess = now - 8 * day
        assertTrue(shouldCheckForUpdate(now, lastSuccess, now - 1, interval, forceCheck = true))
        assertTrue(shouldCheckForUpdate(now, now - 1, 0, 0, forceCheck = true))
        assertFalse("关闭自动检查", shouldCheckForUpdate(now, now - 8 * day, 0, 0))
    }

    @Test
    fun rateLimitStatusAndFailureUseReadableMessage() {
        assertTrue(isGitHubRateLimitStatus(403))
        assertTrue(isGitHubRateLimitStatus(429))
        assertFalse(isGitHubRateLimitStatus(404))
        assertFalse(isGitHubRateLimitStatus(500))
        assertEquals("GitHub 接口限流，请稍后再试", GITHUB_RATE_LIMIT_MESSAGE)
        assertTrue(isRateLimitFailure(Exception("Client request invalid: 403 Forbidden")))
        assertTrue(isRateLimitFailure(IOException("wrapper", Exception("HTTP 429 Too Many Requests"))))
        assertTrue(isRateLimitFailure(IOException("GitHub HTTP 403")))
        assertTrue(isRateLimitFailure(IOException("API rate limits exceeded")))
        assertFalse(isRateLimitFailure(IOException("timeout")))
        assertFalse(isRateLimitFailure(IOException("GitHub 500")))
        // 普通消息里恰好出现 403/429 数字不能误判成限流
        assertFalse(isRateLimitFailure(IOException("The gallery list has 403 items")))
        assertFalse(isRateLimitFailure(IOException("chapter 429 is missing")))
    }

    @Test
    fun bothReposFailingPrefersRateLimitErrorOverNetworkError() {
        val error = assertThrows(IOException::class.java) {
            selectStableUpdate(
                "1.0.232",
                listOf(
                    StableRepoOutcome("NanMuFengtai/HentaiWorld", failure = IOException("connection reset")),
                    StableRepoOutcome("NanMuFengtai/ehviewer-pro-apk", failure = IOException("Client request invalid: 403 Forbidden")),
                ),
            )
        }
        assertTrue(isRateLimitFailure(error))
    }

    @Test
    fun gitHubRateLimitFailureCarriesParsedHeaderSeconds() {
        val now = 1_700_000_000L
        assertEquals(45L, gitHubRateLimitException(403, "45", null, now)!!.retryAfterSeconds)
        assertEquals(90L, gitHubRateLimitException(429, null, (now + 90).toString(), now)!!.retryAfterSeconds)
        assertEquals(
            12L,
            gitHubRateLimitException(403, "12", (now + 90).toString(), now)!!.retryAfterSeconds,
        )
        assertEquals(0L, gitHubRateLimitException(403, null, (now - 10).toString(), now)!!.retryAfterSeconds)
        assertNull(gitHubRateLimitException(403, null, null, now)!!.retryAfterSeconds)
        assertNull(gitHubRateLimitException(404, "12", null, now))
        assertNull(gitHubRateLimitException(500, "12", null, now))
    }

    @Test
    fun downloadRateLimitFailureCarriesHeaderSecondsAndKeepsOtherStatusMessage() {
        val now = 1_700_000_000L
        val retryAfter = gitHubDownloadFailure(429, "6", null, now) as HttpRateLimitException
        assertEquals(6L, retryAfter.retryAfterSeconds)
        assertEquals(GITHUB_RATE_LIMIT_MESSAGE, retryAfter.message)

        val reset = gitHubDownloadFailure(429, null, (now + 90).toString(), now) as HttpRateLimitException
        assertEquals(90L, reset.retryAfterSeconds)

        val forbidden = gitHubDownloadFailure(403, "6", null, now) as HttpRateLimitException
        assertEquals(6L, forbidden.retryAfterSeconds)
        assertNull((gitHubDownloadFailure(429, null, null, now) as HttpRateLimitException).retryAfterSeconds)

        val server = gitHubDownloadFailure(500, "6", null, now)
        assertEquals("下载失败：HTTP 500", server.message)
        assertFalse(server is HttpRateLimitException)
        val notFound = gitHubDownloadFailure(404, null, null, now)
        assertEquals("下载失败：HTTP 404", notFound.message)
        assertFalse(notFound is HttpRateLimitException)
    }
}
