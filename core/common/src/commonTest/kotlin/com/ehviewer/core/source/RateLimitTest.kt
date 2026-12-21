package com.ehviewer.core.source

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** 限流等待秒数解析：Retry-After（秒/HTTP-date）、X-RateLimit-Reset、E 站 ban 文本。 */
class RateLimitTest {

    @Test
    fun retryAfterIntegerSecondsAndInvalidValues() {
        assertEquals(120L, RateLimit.parseRetryAfter("120", 1_000L))
        assertEquals(0L, RateLimit.parseRetryAfter("0", 1_000L))
        assertEquals(5L, RateLimit.parseRetryAfter("  5  ", 1_000L))
        assertNull(RateLimit.parseRetryAfter("-1", 1_000L))
        assertNull(RateLimit.parseRetryAfter("12.5", 1_000L))
        assertNull(RateLimit.parseRetryAfter("abc", 1_000L))
        assertNull(RateLimit.parseRetryAfter("", 1_000L))
        assertNull(RateLimit.parseRetryAfter(null, 1_000L))
        assertNull(RateLimit.parseRetryAfter("999999999999999999999999", 1_000L))
    }

    @Test
    fun retryAfterHttpDateUsesCeilToCurrentSecondAndPastIsZero() {
        val rfcExample = "Sun, 06 Nov 1994 08:49:37 GMT"
        assertEquals(784111777L, RateLimit.parseRetryAfter(rfcExample, 0L))
        assertEquals(7L, RateLimit.parseRetryAfter(rfcExample, 784111770L))
        assertEquals(0L, RateLimit.parseRetryAfter(rfcExample, 784111777L))
        assertEquals(0L, RateLimit.parseRetryAfter(rfcExample, 784111900L))
        // case-insensitive IMF-fixdate
        assertEquals(7L, RateLimit.parseRetryAfter("sun, 06 nov 1994 08:49:37 gmt", 784111770L))
        // asctime 格式
        assertEquals(7L, RateLimit.parseRetryAfter("Sun Nov  6 08:49:37 1994", 784111770L))

        assertNull(RateLimit.parseRetryAfter("1994-11-06T08:49:37Z", 784111770L))
        assertNull(RateLimit.parseRetryAfter("Sun, 06 Nov 1994 08:49:37 UTC", 784111770L))
        assertNull(RateLimit.parseRetryAfter("Sun, 30 Feb 1994 08:49:37 GMT", 784111770L))
        assertNull(RateLimit.parseRetryAfter("Sun, 06 Foo 1994 08:49:37 GMT", 784111770L))
        assertNull(RateLimit.parseRetryAfter("Sun, 06 Nov 1994 24:00:00 GMT", 784111770L))
    }

    @Test
    fun rateLimitResetEpochSecondsIsRemainingOrZero() {
        assertEquals(30L, RateLimit.parseRateLimitReset("1000", 970L))
        assertEquals(0L, RateLimit.parseRateLimitReset("1000", 1000L))
        assertEquals(0L, RateLimit.parseRateLimitReset("1000", 2000L))
        assertNull(RateLimit.parseRateLimitReset("abc", 970L))
        assertNull(RateLimit.parseRateLimitReset("-1", 970L))
        assertNull(RateLimit.parseRateLimitReset("", 970L))
        assertNull(RateLimit.parseRateLimitReset("999999999999999999999999", 970L))
    }

    @Test
    fun headerPriorityIsRetryAfterThenResetWithCaseInsensitiveLookup() {
        assertEquals(5L, RateLimit.parseHeaders(retryAfter = "5", rateLimitReset = "100", nowEpochSeconds = 50L))
        assertEquals(50L, RateLimit.parseHeaders(retryAfter = "bad", rateLimitReset = "100", nowEpochSeconds = 50L))
        assertEquals(50L, RateLimit.parseHeaders(retryAfter = null, rateLimitReset = "100", nowEpochSeconds = 50L))
        assertNull(RateLimit.parseHeaders(retryAfter = null, rateLimitReset = null, nowEpochSeconds = 50L))
        assertEquals(
            4L,
            RateLimit.parseHeaders(
                mapOf("Retry-After" to "4", "X-RateLimit-Reset" to "999"),
                100L,
            ),
        )
        assertEquals(
            10L,
            RateLimit.parseHeaders(
                mapOf("retry-after" to "bad", "X-RateLimit-Reset" to "110"),
                100L,
            ),
        )
    }

    @Test
    fun ehentaiBanTextParsesDaysHoursMinutesSecondsCombinations() {
        val full = "This IP address has been temporarily banned due to an excessive request rate. " +
            "This probably means you are using automated mirroring/harvesting software or share the IP address " +
            "with someone who does. The ban expires in 14 hours and 8 minutes"
        assertTrue(RateLimit.isEhentaiBanMessage(full))
        assertEquals(50_880L, RateLimit.parseEhentaiBanSeconds(full))

        assertEquals(46_740L, RateLimit.parseEhentaiBanSeconds("The ban expires in 12 hours and 59 minutes"))
        assertEquals(3_600L, RateLimit.parseEhentaiBanSeconds("ban expires in 1 hour"))
        assertEquals(3_660L, RateLimit.parseEhentaiBanSeconds("expires in 1 hour and 1 minute"))
        assertEquals(3_540L, RateLimit.parseEhentaiBanSeconds("ban expires in 59 minutes"))
        assertEquals(30L, RateLimit.parseEhentaiBanSeconds("ban expires in 30 seconds"))
        assertEquals(86_400L, RateLimit.parseEhentaiBanSeconds("ban expires in 1 day"))
        assertEquals(176_400L, RateLimit.parseEhentaiBanSeconds("ban expires in 2 days 1 hour"))
        assertEquals(86_700L, RateLimit.parseEhentaiBanSeconds("ban expires in 1 day, and 5 minutes"))
        assertEquals(46_740L, RateLimit.parseEhentaiBanSeconds("BAN EXPIRES IN 12 HOURS AND 59 MINUTES"))
        assertEquals(3_600L, RateLimit.parseEhentaiBanSeconds("the ban will expire in 1 hour"))
    }

    @Test
    fun ehentaiBanTextWithoutDurationOrWithOverflowIsNull() {
        assertTrue(RateLimit.isEhentaiBanMessage("This IP address has been temporarily banned due to an excessive request rate."))
        assertTrue(RateLimit.isEhentaiBanMessage("IP banned"))
        assertTrue(RateLimit.isEhentaiBanMessage("IP 被封禁"))
        assertTrue(RateLimit.isEhentaiBanMessage("IP 被封鎖"))
        assertFalse(RateLimit.isEhentaiBanMessage("HTTP 429 Too Many Requests"))
        assertFalse(RateLimit.isEhentaiBanMessage(null))

        assertNull(RateLimit.parseEhentaiBanSeconds("This IP address has been temporarily banned."))
        assertNull(RateLimit.parseEhentaiBanSeconds("Error 403 happened 2 hours ago"))
        assertNull(RateLimit.parseEhentaiBanSeconds("ban expires in unknown"))
        assertNull(RateLimit.parseEhentaiBanSeconds("ban expires in"))
        assertNull(RateLimit.parseEhentaiBanSeconds(""))
        assertNull(RateLimit.parseEhentaiBanSeconds(null))
        assertNull(RateLimit.parseEhentaiBanSeconds("ban expires in 99999999999999999999 hours"))
        assertNull(RateLimit.parseEhentaiBanSeconds("ban expires in 9223372036854775807 days"))
    }
}
