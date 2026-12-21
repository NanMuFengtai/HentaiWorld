package com.hippo.ehviewer.ui.screen

import com.hippo.ehviewer.client.shouldPreserveAutoBlockEmptiedPage
import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoBlockContinuationStateTest {

    private fun page(
        items: List<String> = emptyList(),
        prev: String? = null,
        next: String? = null,
    ) = ContinuationSlice(items, prev, next)

    @Test
    fun `refresh 续取遇到可见项即停并把最后实际页的 next 交给 Paging`() = runBlocking {
        val pages = mapOf(
            "p1" to page(prev = "p0", next = "p2"),
            "p2" to page(prev = "p1", next = "p3"),
            "p3" to page(items = listOf("a"), prev = "p2", next = "p4"),
        )
        val fetched = mutableListOf<String>()
        val state = AutoBlockContinuationState<String>()
        val outcome = state.load(fromRefresh = true, startKey = "p1") { key ->
            fetched += key!!
            pages.getValue(key)
        }

        assertTrue(outcome is ContinuationOutcome.Loaded)
        outcome as ContinuationOutcome.Loaded<*>
        assertEquals(listOf("a"), outcome.slice.items)
        assertEquals("p2", outcome.slice.prevKey)
        assertEquals("p4", outcome.slice.nextKey)
        assertEquals(3, outcome.pagesFetched)
        assertEquals(listOf("p1", "p2", "p3"), fetched)
        assertNull(state.pendingKey)
    }

    @Test
    fun `连续四页滤空到上限 refresh 记 pending 自动追加只 Gate 不发请求重试从 pending 继续`() = runBlocking {
        val pages = mapOf(
            "p1" to page(next = "p2"),
            "p2" to page(next = "p3"),
            "p3" to page(next = "p4"),
            "p4" to page(next = "p5"),
            "p5" to page(next = "p6"),
            "p6" to page(items = listOf("b"), next = "p7"),
        )
        val fetched = mutableListOf<String>()
        val state = AutoBlockContinuationState<String>()
        val first = state.load(fromRefresh = true, startKey = "p1") { key ->
            fetched += key!!
            pages.getValue(key)
        }
        assertTrue(first is ContinuationOutcome.Pending)
        first as ContinuationOutcome.Pending<*>
        assertEquals("p5", first.nextKey)
        assertEquals(true, first.fromRefresh)
        assertEquals(4, first.pagesFetched)
        assertEquals("p5", state.pendingKey)
        assertEquals(listOf("p1", "p2", "p3", "p4"), fetched)

        // Refresh 返回空页带 nextKey 后 Paging 自动发的 Append：只返回 Gate，网络一次都不发。
        val gate = state.load(fromRefresh = false, startKey = "p5") { key ->
            fetched += key!!
            pages.getValue(key)
        }
        assertTrue(gate is ContinuationOutcome.Gate)
        assertEquals("p5", (gate as ContinuationOutcome.Gate<*>).nextKey)
        assertEquals(4, fetched.size)
        assertEquals("p5", state.pendingKey)

        // data.retry() 的 Append（Paging 带的还是失败时的 key）从保存的 p5 继续，不重放前四页。
        val retry = state.load(fromRefresh = false, startKey = "p1") { key ->
            fetched += key!!
            pages.getValue(key)
        }
        assertTrue(retry is ContinuationOutcome.Loaded)
        retry as ContinuationOutcome.Loaded<*>
        assertEquals(listOf("b"), retry.slice.items)
        assertEquals("p7", retry.slice.nextKey)
        assertEquals(2, retry.pagesFetched)
        assertEquals(listOf("p1", "p2", "p3", "p4", "p5", "p6"), fetched)
        assertNull(state.pendingKey)
    }

    @Test
    fun `append 续取到上限直接 pending 重试从保存的 next 开始而不是重放已滤空页`() = runBlocking {
        val pages = mapOf(
            "p1" to page(next = "p2"),
            "p2" to page(next = "p3"),
            "p3" to page(next = "p4"),
            "p4" to page(next = "p5"),
            "p5" to page(next = "p6"),
            "p6" to page(items = listOf("b"), next = null),
        )
        val fetched = mutableListOf<String>()
        val state = AutoBlockContinuationState<String>()
        val first = state.load(fromRefresh = false, startKey = "p1") { key ->
            fetched += key!!
            pages.getValue(key)
        }
        assertTrue(first is ContinuationOutcome.Pending)
        first as ContinuationOutcome.Pending<*>
        assertEquals("p5", first.nextKey)
        assertEquals(false, first.fromRefresh)
        assertEquals("p5", state.pendingKey)

        val retry = state.load(fromRefresh = false, startKey = "p1") { key ->
            fetched += key!!
            pages.getValue(key)
        }
        assertTrue(retry is ContinuationOutcome.Loaded)
        retry as ContinuationOutcome.Loaded<*>
        assertEquals(listOf("b"), retry.slice.items)
        assertNull(retry.slice.nextKey)
        assertEquals(listOf("p1", "p2", "p3", "p4", "p5", "p6"), fetched)
        assertNull(state.pendingKey)
    }

    @Test
    fun `续取到末页无 next 停止并清空 pending`() = runBlocking {
        val pages = mapOf(
            "p1" to page(next = "p2"),
            "p2" to page(next = "p3"),
            "p3" to page(next = "p4"),
            "p4" to page(next = "p5"),
            "p5" to page(next = "p6"),
            "p6" to page(next = null),
        )
        val fetched = mutableListOf<String>()
        val state = AutoBlockContinuationState<String>()
        val first = state.load(fromRefresh = false, startKey = "p1") { key ->
            fetched += key!!
            pages.getValue(key)
        }
        assertTrue(first is ContinuationOutcome.Pending)
        assertEquals("p5", state.pendingKey)

        val retry = state.load(fromRefresh = false, startKey = "p1") { key ->
            fetched += key!!
            pages.getValue(key)
        }
        assertTrue(retry is ContinuationOutcome.Exhausted)
        retry as ContinuationOutcome.Exhausted<*>
        assertEquals(2, retry.pagesFetched)
        assertNull(retry.slice.nextKey)
        assertNull(state.pendingKey)
        assertEquals(listOf("p1", "p2", "p3", "p4", "p5", "p6"), fetched)
    }

    @Test
    fun `中途真实错误保留失败 token append 与 refresh 重试都从该 token 继续`() = runBlocking {
        val state = AutoBlockContinuationState<String>()
        val fetched = mutableListOf<String>()
        var failOnce = true
        val appendFirst = state.load(fromRefresh = false, startKey = "p1") { key ->
            fetched += key!!
            when (key) {
                "p1" -> page(next = "p2")
                "p2" -> if (failOnce) {
                    failOnce = false
                    throw IOException("offline")
                } else {
                    page(items = listOf("ok"), next = "p3")
                }
                else -> error("unexpected $key")
            }
        }
        assertTrue(appendFirst is ContinuationOutcome.Failed)
        appendFirst as ContinuationOutcome.Failed<*>
        assertNotNull(appendFirst.error)
        assertEquals("p2", appendFirst.resumeKey)
        assertEquals("p2", state.pendingKey)

        val appendRetry = state.load(fromRefresh = false, startKey = "p1") { key ->
            fetched += key!!
            if (key == "p2") page(items = listOf("ok"), next = "p3") else error("unexpected $key")
        }
        assertTrue(appendRetry is ContinuationOutcome.Loaded)
        assertEquals(listOf("p1", "p2", "p2"), fetched)
        assertNull(state.pendingKey)

        // Refresh 途中失败：下一次 Refresh（Paging 重试）也从失败 token 继续。
        val refreshState = AutoBlockContinuationState<String>()
        val refreshFetched = mutableListOf<String>()
        var refreshFailOnce = true
        val refreshFirst = refreshState.load(fromRefresh = true, startKey = "r1") { key ->
            refreshFetched += key!!
            when (key) {
                "r1" -> page(next = "r2")
                "r2" -> if (refreshFailOnce) {
                    refreshFailOnce = false
                    throw IOException("offline")
                } else {
                    page(items = listOf("ok"), next = "r3")
                }
                else -> error("unexpected $key")
            }
        }
        assertTrue(refreshFirst is ContinuationOutcome.Failed)
        assertEquals("r2", refreshState.pendingKey)

        val refreshRetry = refreshState.load(fromRefresh = true, startKey = "r1") { key ->
            refreshFetched += key!!
            if (key == "r2") page(items = listOf("ok"), next = "r3") else error("unexpected $key")
        }
        assertTrue(refreshRetry is ContinuationOutcome.Loaded)
        assertEquals(listOf("r1", "r2", "r2"), refreshFetched)
        assertNull(refreshState.pendingKey)
    }

    @Test
    fun `全新 refresh 清空待继续并从首页开始`() = runBlocking {
        val state = AutoBlockContinuationState<String>()
        val fetched = mutableListOf<String>()
        val pending = state.load(fromRefresh = false, startKey = "p1") { key ->
            fetched += key!!
            when (key) {
                "p1" -> page(next = "p2")
                "p2" -> page(next = "p3")
                "p3" -> page(next = "p4")
                "p4" -> page(next = "p5")
                else -> error("unexpected $key")
            }
        }
        assertTrue(pending is ContinuationOutcome.Pending)
        assertEquals("p5", state.pendingKey)

        val refreshed = state.load(fromRefresh = true, startKey = "p1") { key ->
            fetched += key!!
            if (key == "p1") page(items = listOf("fresh"), next = "p2") else error("unexpected $key")
        }
        assertTrue(refreshed is ContinuationOutcome.Loaded)
        refreshed as ContinuationOutcome.Loaded<*>
        assertEquals(listOf("fresh"), refreshed.slice.items)
        assertEquals(listOf("p1", "p2", "p3", "p4", "p1"), fetched)
        assertNull(state.pendingKey)
    }

    @Test
    fun `单页空且无 next 与普通首屏行为不变`() = runBlocking {
        val state = AutoBlockContinuationState<String>()
        var calls = 0
        val exhausted = state.load(fromRefresh = true, startKey = "p1") {
            calls++
            page()
        }
        assertTrue(exhausted is ContinuationOutcome.Exhausted)
        assertEquals(1, calls)
        assertNull(state.pendingKey)

        val visible = state.load(fromRefresh = true, startKey = "p1") {
            calls++
            page(items = listOf("x"), next = "p2")
        }
        assertTrue(visible is ContinuationOutcome.Loaded)
        assertEquals(2, calls)
        assertNull(state.pendingKey)
    }

    @Test
    fun `只有旧过滤后仍有内容且被自动屏蔽清空才保留旧翻页 token`() {
        // 旧 EhFilter 滤空：旧语义 emptyResult（无 next），不保留 token。
        assertFalse(shouldPreserveAutoBlockEmptiedPage(applyAutoBlock = true, afterOldFilterCount = 0, finalCount = 0))
        // 旧过滤后还有 3 条，自动屏蔽清空：保留 parser token 供有界续取。
        assertTrue(shouldPreserveAutoBlockEmptiedPage(applyAutoBlock = true, afterOldFilterCount = 3, finalCount = 0))
        // 旧调用不启用自动屏蔽时行为不变。
        assertFalse(shouldPreserveAutoBlockEmptiedPage(applyAutoBlock = false, afterOldFilterCount = 3, finalCount = 0))
        // 还有可见项或原本为空都不需要特殊保留。
        assertFalse(shouldPreserveAutoBlockEmptiedPage(applyAutoBlock = true, afterOldFilterCount = 3, finalCount = 1))
        assertFalse(shouldPreserveAutoBlockEmptiedPage(applyAutoBlock = true, afterOldFilterCount = 0, finalCount = 0))
    }
}
