package com.hippo.ehviewer.ui.common

import com.ehviewer.core.model.SiteKey
import com.hippo.ehviewer.error.ErrorAction
import com.hippo.ehviewer.error.ErrorContext
import com.hippo.ehviewer.error.ErrorKind
import com.hippo.ehviewer.error.ErrorMapper
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PageErrorActionsTest {

    @Test
    fun `网络类错误保留重试并追加返回，已有下载时才给查看已下载`() {
        val offline = ErrorMapper.classify(
            UnknownHostException("e-hentai.org"),
            ErrorContext.GENERAL,
            hasOfflineDownloads = false,
        )
        assertEquals(ErrorKind.OFFLINE, offline.kind)
        assertEquals(listOf(ErrorAction.RETRY, ErrorAction.BACK), pageErrorActions(offline, hasSwitchSourceQuery = true))

        val offlineWithDownloads = ErrorMapper.classify(
            UnknownHostException("e-hentai.org"),
            ErrorContext.GENERAL,
            hasOfflineDownloads = true,
        )
        assertEquals(
            listOf(ErrorAction.RETRY, ErrorAction.VIEW_DOWNLOADS, ErrorAction.BACK),
            pageErrorActions(offlineWithDownloads, hasSwitchSourceQuery = true),
        )

        val timeout = ErrorMapper.classify(SocketTimeoutException("read timed out"), ErrorContext.GENERAL)
        assertEquals(ErrorKind.TIMEOUT, timeout.kind)
        assertEquals(listOf(ErrorAction.RETRY, ErrorAction.BACK), pageErrorActions(timeout, hasSwitchSourceQuery = false))
    }

    @Test
    fun `登录失效去登录为主，重试返回次之，无账号源过滤掉登录`() {
        val auth = ErrorMapper.classifyHttp(401, ErrorContext.GENERAL)
        assertEquals(ErrorKind.AUTH_EXPIRED, auth.kind)
        val actions = pageErrorActions(auth, hasSwitchSourceQuery = true)
        assertEquals(listOf(ErrorAction.LOGIN, ErrorAction.RETRY, ErrorAction.BACK), actions)

        val withLogin = pageErrorHandlers(onRetry = {}, onBack = {}, onLogin = {})
        assertEquals(actions, errorNoticeActions(actions, withLogin.keys))

        // hitomi / 绅士漫画没有账号页：不挂 LOGIN handler，动作被过滤为主重试
        val noAccount = pageErrorHandlers(onRetry = {}, onBack = {})
        assertEquals(
            listOf(ErrorAction.RETRY, ErrorAction.BACK),
            errorNoticeActions(actions, noAccount.keys),
        )
    }

    @Test
    fun `源拒绝与解析失败按查询词给换源搜索，404 无查询词时不给重试`() {
        val forbidden = ErrorMapper.classifyHttp(403, ErrorContext.GENERAL)
        assertEquals(listOf(ErrorAction.RETRY, ErrorAction.SWITCH_SOURCE, ErrorAction.BACK), pageErrorActions(forbidden, true))
        assertEquals(listOf(ErrorAction.RETRY, ErrorAction.BACK), pageErrorActions(forbidden, false))

        val notFound = ErrorMapper.classifyHttp(404, ErrorContext.GENERAL)
        assertEquals(listOf(ErrorAction.SWITCH_SOURCE, ErrorAction.BACK), pageErrorActions(notFound, true))
        assertEquals(listOf(ErrorAction.BACK), pageErrorActions(notFound, false))
        assertFalse(ErrorAction.RETRY in pageErrorActions(notFound, false))

        val parse = ErrorMapper.forKind(ErrorKind.PARSE_FAILED)
        assertEquals(
            listOf(ErrorAction.SWITCH_SOURCE, ErrorAction.RETRY, ErrorAction.BACK),
            pageErrorActions(parse, hasSwitchSourceQuery = true),
        )
        assertEquals(
            listOf(ErrorAction.RETRY, ErrorAction.BACK),
            pageErrorActions(parse, hasSwitchSourceQuery = false),
        )
    }

    @Test
    fun `限流给手动重试与返回，不出现可立刻自动重试以外的新动作，换源按查询词追加`() {
        val limited = ErrorMapper.forKind(ErrorKind.RATE_LIMITED)
        val withoutQuery = pageErrorActions(limited, hasSwitchSourceQuery = false)
        assertEquals(listOf(ErrorAction.RETRY_LATER, ErrorAction.BACK), withoutQuery)
        val withQuery = pageErrorActions(limited, hasSwitchSourceQuery = true)
        assertEquals(listOf(ErrorAction.RETRY_LATER, ErrorAction.SWITCH_SOURCE, ErrorAction.BACK), withQuery)

        val bounded = pageErrorHandlers(onRetry = {}, onBack = {})
        assertTrue(ErrorAction.RETRY in bounded.keys)
        assertTrue(ErrorAction.RETRY_LATER in bounded.keys)
        assertEquals(withoutQuery, errorNoticeActions(withoutQuery, bounded.keys))
    }

    @Test
    fun `handler 按页面能力组装，缺失处理的换源和下载动作会被过滤`() {
        val onlyRetry = pageErrorHandlers(onRetry = {})
        assertEquals(setOf(ErrorAction.RETRY, ErrorAction.RETRY_LATER), onlyRetry.keys)

        val full = pageErrorHandlers(
            onRetry = {},
            onBack = {},
            onLogin = {},
            onSwitchSource = {},
            onViewDownloads = {},
        )
        assertEquals(
            setOf(
                ErrorAction.RETRY,
                ErrorAction.RETRY_LATER,
                ErrorAction.BACK,
                ErrorAction.LOGIN,
                ErrorAction.SWITCH_SOURCE,
                ErrorAction.VIEW_DOWNLOADS,
            ),
            full.keys,
        )

        val decision = ErrorMapper.forKind(ErrorKind.SOURCE_FORBIDDEN)
        val actions = pageErrorActions(decision, hasSwitchSourceQuery = true)
        assertEquals(
            listOf(ErrorAction.RETRY),
            errorNoticeActions(actions, onlyRetry.keys),
        )
        val offlineWithDownloads = ErrorMapper.classify(
            UnknownHostException("e-hentai.org"),
            ErrorContext.GENERAL,
            hasOfflineDownloads = true,
        )
        assertEquals(
            listOf(ErrorAction.RETRY, ErrorAction.VIEW_DOWNLOADS, ErrorAction.BACK),
            errorNoticeActions(
                pageErrorActions(offlineWithDownloads, false),
                pageErrorHandlers(onRetry = {}, onBack = {}, onViewDownloads = {}).keys,
            ),
        )
    }

    @Test
    fun `登录路由按源映射，hitomi 与绅士漫画不给登录目标`() {
        assertEquals(ErrorLoginTarget.EH_SIGN_IN, errorLoginTargetFor(SiteKey.EH))
        assertEquals(ErrorLoginTarget.NHENTAI_ACCOUNT, errorLoginTargetFor(SiteKey.NHENTAI))
        assertEquals(ErrorLoginTarget.JM_LOGIN, errorLoginTargetFor(SiteKey.JM))
        assertEquals(ErrorLoginTarget.PICACG_ACCOUNT, errorLoginTargetFor(SiteKey.PICACG))
        assertNull(errorLoginTargetFor(SiteKey.HITOMI))
        assertNull(errorLoginTargetFor(SiteKey.HTMANGA))
        assertNull(errorLoginTargetFor(null))
        assertNull(errorLoginTargetFor("unknown"))

        // hitomi 的「需要登录（hitomi 没有账号体系）」按登录失效分类，但本页不提供登录 handler，
        // 最终只留下重试与返回，不会造出点了就错的「去登录」。
        val hitomiAuth = localizedErrorNoticeMessage("需要登录（hitomi 没有账号体系）")
        assertEquals(ErrorKind.AUTH_EXPIRED, hitomiAuth.classification.kind)
        val actions = pageErrorActions(hitomiAuth.classification, hasSwitchSourceQuery = false)
        assertEquals(listOf(ErrorAction.LOGIN, ErrorAction.RETRY, ErrorAction.BACK), actions)
        assertEquals(
            listOf(ErrorAction.RETRY, ErrorAction.BACK),
            errorNoticeActions(actions, pageErrorHandlers(onRetry = {}, onBack = {}).keys),
        )
    }
}
