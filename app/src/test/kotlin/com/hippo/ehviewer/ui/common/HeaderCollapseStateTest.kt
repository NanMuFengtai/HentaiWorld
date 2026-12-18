package com.hippo.ehviewer.ui.common

import org.junit.Assert.assertEquals
import org.junit.Test

class HeaderCollapseStateTest {

    private fun state() = HeaderCollapseState(
        firstCollapseThreshold = 24f,
        secondCollapseThreshold = 24f,
        revealThreshold = 16f,
    )

    @Test
    fun `两次向下累计分别收起搜索条和标签条`() {
        val state = state()
        assertEquals(HeaderCollapseStage.Expanded, state.onScroll(20f))
        assertEquals(HeaderCollapseStage.SearchCollapsed, state.onScroll(4f))
        assertEquals(HeaderCollapseStage.SearchCollapsed, state.onScroll(20f))
        assertEquals(HeaderCollapseStage.AllCollapsed, state.onScroll(4f))
        assertEquals(HeaderCollapseStage.AllCollapsed, state.onScroll(100f))
    }

    @Test
    fun `轻微上滑达到阈值两级一起回来`() {
        val state = state()
        state.onScroll(24f)
        assertEquals(HeaderCollapseStage.SearchCollapsed, state.stage)
        assertEquals(HeaderCollapseStage.SearchCollapsed, state.onScroll(-15f))
        assertEquals(HeaderCollapseStage.Expanded, state.onScroll(-1f))

        state.onScroll(24f)
        assertEquals(HeaderCollapseStage.SearchCollapsed, state.stage)
        state.onScroll(24f)
        assertEquals(HeaderCollapseStage.AllCollapsed, state.stage)
        assertEquals(HeaderCollapseStage.AllCollapsed, state.onScroll(-15f))
        assertEquals(HeaderCollapseStage.Expanded, state.onScroll(-1f))
    }

    @Test
    fun `反向会清掉另一方向的累计`() {
        val state = state()
        state.onScroll(20f)
        state.onScroll(-5f)
        assertEquals(HeaderCollapseStage.Expanded, state.onScroll(20f))
        assertEquals(HeaderCollapseStage.Expanded, state.stage)

        assertEquals(HeaderCollapseStage.SearchCollapsed, state.onScroll(4f))
        state.onScroll(20f)
        state.onScroll(-10f)
        assertEquals(HeaderCollapseStage.SearchCollapsed, state.onScroll(20f))
        assertEquals(HeaderCollapseStage.SearchCollapsed, state.stage)
    }

    @Test
    fun `已展开时继续向上不累计也不重复触发`() {
        val state = state()
        repeat(10) {
            assertEquals(HeaderCollapseStage.Expanded, state.onScroll(-100f))
        }
    }

    @Test
    fun `reset 回到展开态并清空累计`() {
        val state = state()
        state.onScroll(40f)
        state.reset()
        assertEquals(HeaderCollapseStage.Expanded, state.stage)
        assertEquals(HeaderCollapseStage.Expanded, state.onScroll(23f))
        assertEquals(HeaderCollapseStage.SearchCollapsed, state.onScroll(1f))
    }
}
