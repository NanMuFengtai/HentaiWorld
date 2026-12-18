package com.hippo.ehviewer.ui.screen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 下载页多选状态机。
 *
 * 选中项按 `site:gid` 复合键存：两个站同 gid 极常见，只用 gid 会把不同站的下载互相串选。
 */
class DownloadSelectionStateTest {

    @Test
    fun `长按一张卡就进选择态`() {
        val state = DownloadSelectionState().select("eh:1")
        assertTrue(state.active)
        assertEquals(1, state.count)
        assertTrue(state.contains("eh:1"))
    }

    @Test
    fun `长按同一张卡不会重复计数`() {
        val state = DownloadSelectionState().select("eh:1").select("eh:1")
        assertEquals(setOf("eh:1"), state.selected)
    }

    @Test
    fun `不同源同一个 gid 是两本，互不串选`() {
        val state = DownloadSelectionState().select("eh:1").select("hitomi:1")
        assertTrue(state.contains("eh:1"))
        assertTrue(state.contains("hitomi:1"))
        assertEquals(2, state.count)
        val after = state.toggle("eh:1")
        assertEquals(setOf("hitomi:1"), after.selected)
        assertTrue(after.contains("hitomi:1"))
        assertFalse(after.contains("eh:1"))
    }

    @Test
    fun `选择态里再点同一张是取消它`() {
        val two = DownloadSelectionState().select("eh:1").select("eh:2")
        val one = two.toggle("eh:1")
        assertEquals(setOf("eh:2"), one.selected)
        assertTrue(one.active)
        // 取消到最后一个就自动退出选择态，不用额外按退出
        assertFalse(one.toggle("eh:2").active)
    }

    @Test
    fun `全选只选当前列表里看得见的`() {
        val state = DownloadSelectionState().select("eh:9").selectAll(listOf("eh:1", "eh:2", "eh:3"))
        assertEquals(setOf("eh:1", "eh:2", "eh:3"), state.selected)
        assertEquals(3, state.count)
    }

    @Test
    fun `空列表全选等于没选`() {
        assertFalse(DownloadSelectionState().selectAll(emptyList()).active)
    }

    @Test
    fun `退出清空`() {
        assertFalse(DownloadSelectionState().select("eh:1").select("eh:2").exit().active)
    }

    @Test
    fun `切换过滤条件后丢掉看不见的选中项`() {
        val state = DownloadSelectionState().selectAll(listOf("eh:1", "eh:2", "eh:3"))
        val kept = state.retain(listOf("eh:2", "eh:3", "eh:4"))
        // 1 号已经不在列表里了，留着的话批量删除会删掉用户看不见的书
        assertEquals(setOf("eh:2", "eh:3"), kept.selected)
    }

    @Test
    fun `全都还在时保留原对象`() {
        val state = DownloadSelectionState().selectAll(listOf("eh:1", "eh:2"))
        // 同一个实例 = 不会触发无意义的重组
        assertEquals(state, state.retain(listOf("eh:1", "eh:2", "eh:3")))
    }

    @Test
    fun `一轮长按加点的完整动作`() {
        // 长按第 2 张进入选择态 → 点第 1 张加进来 → 再点第 1 张撤回
        var state = DownloadSelectionState().select("eh:2")
        state = state.toggle("eh:1")
        assertEquals(setOf("eh:1", "eh:2"), state.selected)
        state = state.toggle("eh:1")
        assertEquals(setOf("eh:2"), state.selected)
        assertEquals(1, state.count)
    }
}
