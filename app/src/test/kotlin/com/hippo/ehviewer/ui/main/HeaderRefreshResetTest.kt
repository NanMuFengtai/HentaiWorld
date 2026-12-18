package com.hippo.ehviewer.ui.main

import org.junit.Assert.assertEquals
import org.junit.Test

/** 刷新/程序化回顶的头部复位令牌：本地非宿主页与宿主连页回调。 */
class HeaderRefreshResetTest {

    @Test
    fun `每次刷新复位都会推进本地令牌并通知宿主`() {
        val state = HeaderRefreshResetState()
        var hostRequests = 0
        state.requestHost = { hostRequests++ }

        state.request()
        state.request()

        assertEquals(2, state.token)
        assertEquals(2, hostRequests)
    }

    @Test
    fun `没有宿主时只推进本地令牌不抛异常`() {
        val state = HeaderRefreshResetState()

        state.request()

        assertEquals(1, state.token)
    }

    @Test
    fun `宿主回顶令牌同时推进滚动令牌并触发头部复位回调`() {
        var headerResets = 0
        val host = SourcePagerScrollToTopState(onRequest = { headerResets++ })

        host.request()
        host.request()

        assertEquals(2, host.token)
        assertEquals(2, headerResets)
    }
}
