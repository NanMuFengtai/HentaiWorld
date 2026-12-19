package com.hippo.ehviewer.ui.screen.htmanga

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Htmanga 列表 reload 竞态：新代次接管 loading，旧请求的完成/异常不再能改动状态。 */
class HtmangaListRequestGateTest {

    @Test
    fun reloadInvalidatesOldRequestAndOwnsLoading() {
        val gate = HtmangaListRequestGate()
        val old = gate.begin()
        assertTrue(gate.isCurrent(old))
        assertTrue(gate.isLoading)

        // reload：旧请求尚未真正结束，新代次已接管 loading。
        val reloaded = gate.begin()
        assertFalse(gate.isCurrent(old))
        assertTrue(gate.isCurrent(reloaded))
        assertTrue(gate.isLoading)

        // 旧任务 finally 晚到不能把新请求的 loading 清掉。
        assertFalse(gate.finish(old))
        assertTrue(gate.isLoading)

        // 新请求完成后才允许收尾。
        assertTrue(gate.finish(reloaded))
        assertFalse(gate.isLoading)
        assertFalse(gate.finish(reloaded))
    }

    @Test
    fun repeatedReloadKeepsLatestRequestInCharge() {
        val gate = HtmangaListRequestGate()
        val first = gate.begin()
        val second = gate.begin()
        val third = gate.begin()

        assertFalse(gate.finish(first))
        assertFalse(gate.finish(second))
        assertTrue(gate.isLoading)
        assertTrue(gate.isCurrent(third))
        assertTrue(gate.finish(third))
        assertFalse(gate.isLoading)
        assertFalse(gate.isCurrent(second))
    }

    @Test
    fun finishAfterIdleIsNoOpAndNextRequestStartsFresh() {
        val gate = HtmangaListRequestGate()
        val first = gate.begin()
        assertTrue(gate.finish(first))
        assertFalse(gate.finish(first))
        assertFalse(gate.isLoading)

        val next = gate.begin()
        assertTrue(gate.isCurrent(next))
        assertTrue(gate.isLoading)
        assertFalse(gate.finish(first))
        assertTrue(gate.isLoading)
    }
}
