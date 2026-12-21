package com.hippo.ehviewer.nhentai

import com.hippo.ehviewer.error.ErrorKind
import com.hippo.ehviewer.error.ErrorMapper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NhentaiRateLimitTest {

    @Test
    fun retryAfterHeaderSecondsAndResetAreParsed() {
        assertEquals(8L, nhentaiRetryAfterSeconds("8", null, 1_000L))
        assertEquals(
            25L,
            nhentaiRetryAfterSeconds("Tue, 14 Nov 2023 22:13:45 GMT", null, 1_700_000_000L),
        )
        assertEquals(30L, nhentaiRetryAfterSeconds(null, "1700000030", 1_700_000_000L))
        assertEquals(5L, nhentaiRetryAfterSeconds("5", "1700000030", 1_700_000_000L))
        assertNull(nhentaiRetryAfterSeconds(null, null, 1_700_000_000L))
        assertNull(nhentaiRetryAfterSeconds("bad", null, 1_700_000_000L))
    }

    @Test
    fun waitUsesHeaderWithClampAndFallsBackToTwoFourSeconds() {
        assertEquals(8_000L, nhentaiRateLimitWaitMs(0, 8L))
        assertEquals(1_000L, nhentaiRateLimitWaitMs(0, 0L))
        assertEquals(15_000L, nhentaiRateLimitWaitMs(1, 120L))
        assertEquals(2_000L, nhentaiRateLimitWaitMs(0, null))
        assertEquals(4_000L, nhentaiRateLimitWaitMs(1, null))
        assertEquals(15_000L, nhentaiRateLimitWaitMs(0, Long.MAX_VALUE))
    }

    @Test
    fun final429ExceptionKeepsSecondsThroughErrorMapper() {
        val error = nhentaiRateLimitException(45L, "too many requests")
        assertEquals(45L, error.retryAfterSeconds)
        assertTrue(error.message.orEmpty().startsWith("HTTP 429:"))
        val classification = ErrorMapper.classify(error)
        assertEquals(ErrorKind.RATE_LIMITED, classification.kind)
        assertEquals(45L, classification.retryAfterSeconds)

        val noHeader = ErrorMapper.classify(nhentaiRateLimitException(null, "too many requests"))
        assertEquals(ErrorKind.RATE_LIMITED, noHeader.kind)
        assertNull(noHeader.retryAfterSeconds)
    }
}
