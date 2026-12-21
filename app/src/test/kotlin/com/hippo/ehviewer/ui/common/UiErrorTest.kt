package com.hippo.ehviewer.ui.common

import com.ehviewer.core.source.SourceException
import com.hippo.ehviewer.error.ErrorAction
import com.hippo.ehviewer.error.ErrorContext
import com.hippo.ehviewer.error.ErrorKind
import com.hippo.ehviewer.error.ErrorMapper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 秒数从分类异常保留到页面错误、再进入统一错误文案/倒计时的路径。 */
class UiErrorTest {

    @Test
    fun `限流异常进入UiError时保留秒数，未知秒数也保留限流类别`() {
        val withWait = SourceException.RateLimited(45L).toUiError("请求太频繁，稍后重试")
        assertTrue(withWait.rateLimited)
        assertEquals(45L, withWait.retryAfterSeconds)
        assertEquals("请求太频繁，稍后重试", withWait.message)

        val withoutWait = SourceException.RateLimited(null).toUiError("请求太频繁，稍后重试")
        assertTrue(withoutWait.rateLimited)
        assertNull(withoutWait.retryAfterSeconds)

        val offline = SourceException.Network("no route").toUiError("网络连接失败")
        assertFalse(offline.rateLimited)
        assertNull(offline.retryAfterSeconds)
    }

    @Test
    fun `被包装在cause链里的限流异常仍保留秒数`() {
        val wrapped = IllegalStateException("outer", RuntimeException("inner", SourceException.RateLimited(9L)))
        val ui = wrapped.toUiError("源请求失败")
        assertTrue(ui.rateLimited)
        assertEquals(9L, ui.retryAfterSeconds)
    }

    @Test
    fun `更新页分类直接带出限流秒数并保持稍后再试动作`() {
        val classification = ErrorMapper.classify(SourceException.RateLimited(12L), ErrorContext.UPDATE)
        assertEquals(ErrorKind.RATE_LIMITED, classification.kind)
        assertEquals(12L, classification.retryAfterSeconds)
        assertEquals(listOf(ErrorAction.RETRY_LATER), classification.actions)

        val unknownSeconds = ErrorMapper.classify(SourceException.RateLimited(null), ErrorContext.UPDATE)
        assertEquals(ErrorKind.RATE_LIMITED, unknownSeconds.kind)
        assertNull(unknownSeconds.retryAfterSeconds)
    }

    @Test
    fun `本地化限流文案合并显式类别和源秒数`() {
        val exact = localizedErrorNoticeMessage(
            raw = "请求太频繁，稍后重试",
            rateLimited = true,
            retryAfterSeconds = 75L,
        )
        assertEquals(ErrorKind.RATE_LIMITED, exact.classification.kind)
        assertEquals(75L, exact.classification.retryAfterSeconds)
        assertEquals("请求太频繁，稍后重试", exact.titleText)

        val noWait = localizedErrorNoticeMessage(
            raw = "源没有给出具体原因",
            rateLimited = true,
            retryAfterSeconds = null,
        )
        assertEquals(ErrorKind.RATE_LIMITED, noWait.classification.kind)
        assertNull(noWait.classification.retryAfterSeconds)
        assertNull(noWait.titleText)
        assertEquals("源没有给出具体原因", noWait.classification.technicalDetail)
    }

    @Test
    fun `旧字符串路径仍从E站封禁文本恢复精确秒数`() {
        val raw = "This IP address has been temporarily banned. The ban expires in 12 hours and 59 minutes"
        val message = localizedErrorNoticeMessage(raw)
        assertEquals(ErrorKind.RATE_LIMITED, message.classification.kind)
        assertEquals(46_740L, message.classification.retryAfterSeconds)
        assertNull(message.titleText)
        assertEquals(raw, message.classification.technicalDetail)

        val withExplicit = localizedErrorNoticeMessage(raw, retryAfterSeconds = 20L)
        assertEquals(20L, withExplicit.classification.retryAfterSeconds)
        assertEquals(ErrorKind.RATE_LIMITED, withExplicit.classification.kind)
    }

    @Test
    fun `登录表单限流失败保留类别秒数与原文主文案`() {
        val message = loginErrorNoticeMessage(
            raw = "请求太频繁，稍后重试",
            rateLimited = true,
            retryAfterSeconds = 33L,
        )
        assertEquals(ErrorKind.RATE_LIMITED, message.classification.kind)
        assertEquals(33L, message.classification.retryAfterSeconds)
        assertEquals("请求太频繁，稍后重试", message.titleText)
        assertEquals("请求太频繁，稍后重试", message.classification.technicalDetail)
    }

    @Test
    fun `同秒数连续两次限流拿到不同token和倒计时key`() {
        val first = SourceException.RateLimited(30L).toUiError("请求太频繁，稍后重试")
        val second = SourceException.RateLimited(30L).toUiError("请求太频繁，稍后重试")

        assertEquals(first.message, second.message)
        assertEquals(first.rateLimited, second.rateLimited)
        assertEquals(first.retryAfterSeconds, second.retryAfterSeconds)
        assertNotEquals(first.token, second.token)

        val firstKey = rateLimitCountdownKey(30L, true, false, first.token)
        val secondKey = rateLimitCountdownKey(30L, true, false, second.token)
        assertNotEquals(firstKey, secondKey)
        assertEquals(firstKey, rateLimitCountdownKey(30L, true, false, first.token))
        assertEquals(first.token, first.copy(message = "改写").token)
    }
}
