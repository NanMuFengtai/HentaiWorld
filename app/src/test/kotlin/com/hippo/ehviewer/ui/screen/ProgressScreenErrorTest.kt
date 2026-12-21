package com.hippo.ehviewer.ui.screen

import com.ehviewer.core.i18n.R
import com.hippo.ehviewer.error.ErrorAction
import com.hippo.ehviewer.error.ErrorKind
import com.hippo.ehviewer.error.ErrorMapper
import com.hippo.ehviewer.ui.common.errorNoticeActions
import com.hippo.ehviewer.ui.common.pageErrorHandlers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 跳页中间页：无效参数/404/解析失败不再给原地重试死循环，网络类保留重试 + 返回。 */
class ProgressScreenErrorTest {

    @Test
    fun `无效跳页参数只给返回，不再给重试`() {
        assertTrue(isInvalidProgressParams(-1L, "abcdef", 1))
        assertTrue(isInvalidProgressParams(123L, "invalid", 1))
        assertTrue(isInvalidProgressParams(123L, "abcdef", -1))
        assertFalse(isInvalidProgressParams(123L, "abcdef", 0))
        assertFalse(isInvalidProgressParams(123L, "", 1))

        val notice = progressErrorNotice("被玩坏了", invalidParams = true)
        assertEquals(ErrorKind.UNKNOWN, notice.classification.kind)
        assertEquals(R.string.error_something_wrong_happened, notice.classification.titleRes)
        assertNull(notice.classification.technicalDetail)

        val actions = progressErrorActions(notice.classification, invalidParams = true)
        assertEquals(listOf(ErrorAction.BACK), actions)
        val handlers = pageErrorHandlers(onRetry = {}, onBack = {})
        assertEquals(listOf(ErrorAction.BACK), errorNoticeActions(actions, handlers.keys))
        assertFalse(ErrorAction.RETRY in actions)
    }

    @Test
    fun `网络与超时保留重试和返回`() {
        val offline = progressErrorNotice("java.net.UnknownHostException: e-hentai.org", invalidParams = false)
        assertEquals(ErrorKind.OFFLINE, offline.classification.kind)
        assertEquals(listOf(ErrorAction.RETRY, ErrorAction.BACK), progressErrorActions(offline.classification, false))
        assertNotNull(offline.classification.technicalDetail)

        val timeout = progressErrorNotice("java.net.SocketTimeoutException: timeout", invalidParams = false)
        assertEquals(ErrorKind.TIMEOUT, timeout.classification.kind)
        assertEquals(listOf(ErrorAction.RETRY, ErrorAction.BACK), progressErrorActions(timeout.classification, false))
    }

    @Test
    fun `不存在、解析失败与404不给重试`() {
        val notFound = ErrorMapper.forKind(ErrorKind.NOT_FOUND)
        assertEquals(listOf(ErrorAction.SWITCH_SOURCE, ErrorAction.BACK), notFound.actions)
        assertEquals(listOf(ErrorAction.BACK), progressErrorActions(notFound, invalidParams = false))

        val parse = progressErrorNotice("禁漫接口返回空数据", invalidParams = false)
        assertEquals(ErrorKind.PARSE_FAILED, parse.classification.kind)
        assertEquals(listOf(ErrorAction.BACK), progressErrorActions(parse.classification, false))

        val http404 = progressErrorNotice("HTTP 404", invalidParams = false)
        assertEquals(ErrorKind.NOT_FOUND, http404.classification.kind)
        val actions = progressErrorActions(http404.classification, false)
        assertEquals(listOf(ErrorAction.BACK), actions)
        assertFalse(ErrorAction.RETRY in actions)
    }

    @Test
    fun `登录失效与限流按分类给动作并追加返回`() {
        val auth = progressErrorNotice("HTTP 401", invalidParams = false)
        assertEquals(ErrorKind.AUTH_EXPIRED, auth.classification.kind)
        val authActions = progressErrorActions(auth.classification, false)
        assertEquals(listOf(ErrorAction.LOGIN, ErrorAction.RETRY, ErrorAction.BACK), authActions)
        // 登录失效的「重试」必须能真正挂上回调（登录返回后 error 仍在，需要重新兑换 token）。
        val handlers = pageErrorHandlers(onRetry = {}, onBack = {}, onLogin = {})
        assertEquals(listOf(ErrorAction.LOGIN, ErrorAction.RETRY, ErrorAction.BACK), errorNoticeActions(authActions, handlers.keys))

        val rate = progressErrorNotice("请求太频繁，稍后重试", invalidParams = false)
        assertEquals(ErrorKind.RATE_LIMITED, rate.classification.kind)
        assertEquals("请求太频繁，稍后重试", rate.classification.technicalDetail)
        assertEquals(listOf(ErrorAction.RETRY_LATER, ErrorAction.BACK), progressErrorActions(rate.classification, false))
    }

    @Test
    fun `未知异常保留重试和返回并带原文详情`() {
        val unknown = progressErrorNotice("HonkaiImpact: 4xx (unexpected)", invalidParams = false)
        assertEquals(ErrorKind.UNKNOWN, unknown.classification.kind)
        assertEquals("HonkaiImpact: 4xx (unexpected)", unknown.classification.technicalDetail)
        assertEquals(listOf(ErrorAction.RETRY, ErrorAction.BACK), progressErrorActions(unknown.classification, false))
    }

    @Test
    fun `跳页限流保留源秒数并给稍后再试加返回`() {
        val rate = progressErrorNotice(
            error = "请求太频繁，稍后重试",
            invalidParams = false,
            rateLimited = true,
            retryAfterSeconds = 48L,
        )
        assertEquals(ErrorKind.RATE_LIMITED, rate.classification.kind)
        assertEquals(48L, rate.classification.retryAfterSeconds)
        assertEquals("请求太频繁，稍后重试", rate.titleText)
        assertEquals(listOf(ErrorAction.RETRY_LATER, ErrorAction.BACK), progressErrorActions(rate.classification, false))
    }
}
