package com.hippo.ehviewer.jm

import com.ehviewer.core.source.RetryAfterProvider
import com.hippo.ehviewer.error.ErrorKind
import com.hippo.ehviewer.error.ErrorMapper
import com.hippo.ehviewer.error.HttpRateLimitException
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JmRateLimitTest {

    @Test
    fun `429 with retry after header keeps parsed seconds`() {
        val result = JmHttp.Result(429, ByteArray(0), emptyList(), mapOf("retry-after" to "17"))
        val error = JmHttp.errorFor(result, nowEpochSeconds = 1_000L) as HttpRateLimitException
        assertEquals(17L, error.retryAfterSeconds)
        val classification = ErrorMapper.classify(error)
        assertEquals(ErrorKind.RATE_LIMITED, classification.kind)
        assertEquals(17L, classification.retryAfterSeconds)
    }

    @Test
    fun `429 parses date and reset headers and defaults null`() {
        val date = JmHttp.Result(
            429,
            ByteArray(0),
            emptyList(),
            mapOf("retry-after" to "Tue, 14 Nov 2023 22:13:45 GMT"),
        )
        assertEquals(
            25L,
            (JmHttp.errorFor(date, nowEpochSeconds = 1_700_000_000L) as HttpRateLimitException).retryAfterSeconds,
        )
        val reset = JmHttp.Result(429, ByteArray(0), emptyList(), mapOf("x-ratelimit-reset" to "1700000040"))
        assertEquals(
            40L,
            (JmHttp.errorFor(reset, nowEpochSeconds = 1_700_000_000L) as HttpRateLimitException).retryAfterSeconds,
        )
        val none = JmHttp.Result(429, ByteArray(0), emptyList())
        assertNull((JmHttp.errorFor(none, nowEpochSeconds = 1_000L) as HttpRateLimitException).retryAfterSeconds)
    }

    @Test
    fun `non 429 stays plain IOException`() {
        val error = JmHttp.errorFor(
            JmHttp.Result(500, ByteArray(0), emptyList(), mapOf("retry-after" to "5")),
            nowEpochSeconds = 1_000L,
        )
        assertTrue(error is IOException)
        assertFalse(error is RetryAfterProvider)
        assertEquals("HTTP 500", error.message)
    }
}
