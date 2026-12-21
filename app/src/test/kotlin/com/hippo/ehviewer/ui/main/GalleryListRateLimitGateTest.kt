package com.hippo.ehviewer.ui.main

import com.ehviewer.core.source.SourceException
import com.hippo.ehviewer.block.AutoBlockContinuationPendingException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class GalleryListRateLimitGateTest {

    @Test
    fun `refresh与append错误里选等待最长的限流错误`() {
        val shorter = SourceException.RateLimited(30L)
        val longer = SourceException.RateLimited(60L)

        val selected = slowestRateLimitError(listOf(shorter, longer))

        assertNotNull(selected)
        assertSame(longer, selected?.first)
        assertEquals(60L, selected?.second?.retryAfterSeconds)
    }

    @Test
    fun `无秒数按30秒兜底参与比较，普通错误不触发门禁`() {
        val fallback = SourceException.RateLimited(null)
        val shorter = SourceException.RateLimited(20L)
        val longer = SourceException.RateLimited(45L)
        val network = SourceException.Network("offline")

        assertSame(longer, slowestRateLimitError(listOf(network, fallback, longer))?.first)
        assertSame(fallback, slowestRateLimitError(listOf(fallback, shorter))?.first)
        assertSame(fallback, slowestRateLimitError(listOf(fallback))?.first)
        assertNull(slowestRateLimitError(listOf(network)))
        assertNull(slowestRateLimitError(listOf(null)))
    }

    @Test
    fun `同秒数新异常是不同的重置标识`() {
        val first = SourceException.RateLimited(30L)
        val second = SourceException.RateLimited(30L)

        val selectedFirst = slowestRateLimitError(listOf(first))
        val selectedSecond = slowestRateLimitError(listOf(second))

        assertSame(first, selectedFirst?.first)
        assertSame(second, selectedSecond?.first)
        assertNotSame(selectedFirst?.first, selectedSecond?.first)
    }

    @Test
    fun `自动屏蔽待继续异常不是限流错误`() {
        val pending = AutoBlockContinuationPendingException()
        val limited = SourceException.RateLimited(30L)

        assertNull(slowestRateLimitError(listOf(pending)))
        assertSame(limited, slowestRateLimitError(listOf(pending, limited))?.first)
        assertEquals(30L, slowestRateLimitError(listOf(pending, limited))?.second?.retryAfterSeconds)
    }
}
