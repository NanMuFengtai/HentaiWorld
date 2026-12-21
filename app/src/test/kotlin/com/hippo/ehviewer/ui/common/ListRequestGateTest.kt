package com.hippo.ehviewer.ui.common

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 共用列表请求代次门：新请求接管 loading，旧任务不能写回或清掉新请求状态。 */
class ListRequestGateTest {

    @Test
    fun `旧代次完成后不能清掉新请求的loading`() {
        val gate = ListRequestGate()
        val old = gate.begin()
        val new = gate.begin()

        assertFalse(gate.isCurrent(old))
        assertTrue(gate.isCurrent(new))
        assertFalse(gate.finish(old))
        assertTrue(gate.isLoading)
        assertTrue(gate.finish(new))
        assertFalse(gate.isLoading)
    }

    @Test
    fun `连续切换只保留最后一代可写状态`() {
        val gate = ListRequestGate()
        val first = gate.begin()
        val second = gate.begin()
        val third = gate.begin()

        assertFalse(gate.isCurrent(first))
        assertFalse(gate.isCurrent(second))
        assertTrue(gate.isCurrent(third))
        assertFalse(gate.finish(first))
        assertFalse(gate.finish(second))
        assertTrue(gate.isLoading)
        assertTrue(gate.finish(third))
        assertFalse(gate.isLoading)
    }
}
