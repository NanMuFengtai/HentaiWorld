package com.hippo.ehviewer.ui.screen.research

import com.ehviewer.core.source.search.ResearchSource
import com.hippo.ehviewer.block.AutoBlockRule
import com.hippo.ehviewer.jm.JmApi
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ResearchContinuationTest {

    private fun item(id: String) = ResearchItem(
        source = ResearchSource.HITOMI,
        id = id,
        title = "标题$id",
        pages = 1,
        language = null,
        payload = id,
    )

    private fun page(
        items: List<ResearchItem> = emptyList(),
        hasMore: Boolean = false,
        page: Int = 0,
        nextUrl: String? = null,
    ) = SourceSearchPage(
        source = ResearchSource.HITOMI,
        items = items,
        hasMore = hasMore,
        nextUrl = nextUrl,
        page = page,
    )

    @Test
    fun `首屏整页滤空但下一页有可见项时自动续取且游标对应最后实际页`() = runBlocking {
        val calls = mutableListOf<Pair<Int, String?>>()
        val outcome = fetchResearchWithContinuation(startPage = 0, startNextUrl = null) { pageNumber, nextUrl ->
            calls += pageNumber to nextUrl
            when (pageNumber) {
                0 -> page(hasMore = true, nextUrl = "u1", page = 0)
                1 -> page(items = listOf(item("a"), item("b")), hasMore = true, nextUrl = "u2", page = 1)
                else -> error("unexpected page $pageNumber")
            }
        }

        assertEquals(listOf(0 to null, 1 to "u1"), calls)
        assertEquals(listOf("a", "b"), outcome.items.map { it.id })
        assertEquals(1, outcome.page)
        assertTrue(outcome.hasMore)
        assertEquals("u2", outcome.nextUrl)
        assertFalse(outcome.pendingContinuation)
    }

    @Test
    fun `首屏可见项或末页立即停止不再续取`() = runBlocking {
        val visibleCalls = mutableListOf<Int>()
        val visible = fetchResearchWithContinuation(0, null) { pageNumber, _ ->
            visibleCalls += pageNumber
            page(items = listOf(item("only")), hasMore = true, nextUrl = "u1", page = pageNumber)
        }
        assertEquals(listOf(0), visibleCalls)
        assertEquals(listOf("only"), visible.items.map { it.id })
        assertEquals(0, visible.page)
        assertTrue(visible.hasMore)
        assertFalse(visible.pendingContinuation)

        val terminalCalls = mutableListOf<Int>()
        val terminal = fetchResearchWithContinuation(0, null) { pageNumber, _ ->
            terminalCalls += pageNumber
            page(hasMore = false, page = pageNumber)
        }
        assertEquals(listOf(0), terminalCalls)
        assertTrue(terminal.items.isEmpty())
        assertFalse(terminal.hasMore)
        assertFalse(terminal.pendingContinuation)
        assertEquals(0, terminal.page)
    }

    @Test
    fun `连续空页在末页停止保留最后实际页`() = runBlocking {
        val calls = mutableListOf<Pair<Int, String?>>()
        val outcome = fetchResearchWithContinuation(0, null) { pageNumber, nextUrl ->
            calls += pageNumber to nextUrl
            when (pageNumber) {
                0 -> page(hasMore = true, nextUrl = "u1", page = 0)
                1 -> page(hasMore = false, nextUrl = null, page = 1)
                else -> error("unexpected page $pageNumber")
            }
        }
        assertEquals(listOf(0 to null, 1 to "u1"), calls)
        assertTrue(outcome.items.isEmpty())
        assertFalse(outcome.hasMore)
        assertFalse(outcome.pendingContinuation)
        assertEquals(1, outcome.page)
        assertNull(outcome.nextUrl)
    }

    @Test
    fun `连续四页空仍有下一页停在上限保留最后页和next并由显式继续从下一页取`() = runBlocking {
        val calls = mutableListOf<Pair<Int, String?>>()
        suspend fun fetch(pageNumber: Int, nextUrl: String?): SourceSearchPage {
            calls += pageNumber to nextUrl
            return when (pageNumber) {
                in 0..3 -> page(hasMore = true, nextUrl = "u${pageNumber + 1}", page = pageNumber)
                4 -> page(items = listOf(item("x"), item("y")), hasMore = true, nextUrl = "u5", page = 4)
                else -> error("unexpected page $pageNumber")
            }
        }

        val first = fetchResearchWithContinuation(0, null) { pageNumber, nextUrl -> fetch(pageNumber, nextUrl) }
        assertEquals(listOf(0 to null, 1 to "u1", 2 to "u2", 3 to "u3"), calls)
        assertTrue(first.items.isEmpty())
        assertTrue(first.hasMore)
        assertTrue(first.pendingContinuation)
        assertEquals(3, first.page)
        assertEquals("u4", first.nextUrl)
        assertEquals(4, calls.size)

        // 不自动追页；只有用户显式继续才从 page+1 和保留的 nextUrl 取下一批。
        val continued = fetchResearchWithContinuation(first.page + 1, first.nextUrl) { pageNumber, nextUrl ->
            fetch(pageNumber, nextUrl)
        }
        assertEquals(4 to "u4", calls.last())
        assertEquals(listOf("x", "y"), continued.items.map { it.id })
        assertEquals(4, continued.page)
        assertTrue(continued.hasMore)
        assertEquals("u5", continued.nextUrl)
        assertFalse(continued.pendingContinuation)
        assertEquals(5, calls.size)
    }

    @Test
    fun `每次继续仍最多四页并再次停在新的上限`() = runBlocking {
        val calls = mutableListOf<Int>()
        suspend fun fetch(pageNumber: Int): SourceSearchPage {
            calls += pageNumber
            return when (pageNumber) {
                in 0..7 -> page(hasMore = true, nextUrl = "u${pageNumber + 1}", page = pageNumber)
                8 -> page(items = listOf(item("z")), hasMore = true, nextUrl = "u9", page = 8)
                else -> error("unexpected page $pageNumber")
            }
        }
        val first = fetchResearchWithContinuation(0, null) { pageNumber, _ -> fetch(pageNumber) }
        assertTrue(first.pendingContinuation)
        assertEquals(3, first.page)
        assertEquals("u4", first.nextUrl)

        val second = fetchResearchWithContinuation(first.page + 1, first.nextUrl) { pageNumber, _ -> fetch(pageNumber) }
        assertTrue(second.items.isEmpty())
        assertTrue(second.hasMore)
        assertTrue(second.pendingContinuation)
        assertEquals(7, second.page)
        assertEquals("u8", second.nextUrl)
        assertEquals(listOf(0, 1, 2, 3, 4, 5, 6, 7), calls)

        val third = fetchResearchWithContinuation(second.page + 1, second.nextUrl) { pageNumber, _ -> fetch(pageNumber) }
        assertEquals(listOf("z"), third.items.map { it.id })
        assertFalse(third.pendingContinuation)
        assertEquals(8, third.page)
        assertEquals(listOf(0, 1, 2, 3, 4, 5, 6, 7, 8), calls)
    }

    private fun album(id: String, name: String) = JmApi.AlbumItem(id = id, name = name)

    private fun jmPage(content: List<JmApi.AlbumItem>, total: Int) = JmApi.Page(total = total, content = content)

    @Test
    fun `禁漫标题过滤滤空后按 rawLoaded 续页且标签规则不命中`() = runBlocking {
        val rules = listOf(AutoBlockRule(keyword = "block", matchTitle = true, matchTag = false))
        val calls = mutableListOf<Int>()
        val outcome = fetchJmWithContinuation(1, 0, rules) { pageNumber ->
            calls += pageNumber
            when (pageNumber) {
                1 -> jmPage(listOf(album("1", "block-one"), album("2", "block-two")), total = 10)
                2 -> jmPage(listOf(album("3", "block-three"), album("4", "visible")), total = 10)
                else -> error("unexpected page $pageNumber")
            }
        }
        assertEquals(listOf(1, 2), calls)
        assertEquals(listOf("visible"), outcome.items.map { it.name })
        assertEquals(2, outcome.page)
        assertEquals(4, outcome.rawLoaded)
        assertTrue(outcome.hasMore)
        assertFalse(outcome.pendingContinuation)

        // 只开标签匹配时禁漫列表没有标签数据，标题命中也不过滤。
        val tagOnlyCalls = mutableListOf<Int>()
        val tagOnly = fetchJmWithContinuation(
            1,
            0,
            listOf(AutoBlockRule(keyword = "block", matchTitle = false, matchTag = true)),
        ) { pageNumber ->
            tagOnlyCalls += pageNumber
            jmPage(listOf(album("1", "block-me")), total = 10)
        }
        assertEquals(listOf(1), tagOnlyCalls)
        assertEquals(listOf("block-me"), tagOnly.items.map { it.name })
        assertEquals(1, tagOnly.page)
        assertTrue(tagOnly.hasMore)
        assertFalse(tagOnly.pendingContinuation)
    }

    @Test
    fun `禁漫连续四页滤空到上限保留页码与 rawLoaded 显式继续取下一页`() = runBlocking {
        val rules = listOf(AutoBlockRule(keyword = "block", matchTitle = true, matchTag = false))
        val calls = mutableListOf<Int>()
        suspend fun fetch(pageNumber: Int): JmApi.Page {
            calls += pageNumber
            return when (pageNumber) {
                in 1..4 -> jmPage(listOf(album("$pageNumber", "block-$pageNumber")), total = 10)
                5 -> jmPage(listOf(album("5", "visible")), total = 10)
                else -> error("unexpected page $pageNumber")
            }
        }
        val first = fetchJmWithContinuation(1, 0, rules) { fetch(it) }
        assertEquals(listOf(1, 2, 3, 4), calls)
        assertTrue(first.items.isEmpty())
        assertTrue(first.hasMore)
        assertTrue(first.pendingContinuation)
        assertEquals(4, first.page)
        assertEquals(4, first.rawLoaded)

        val continued = fetchJmWithContinuation(first.page + 1, first.rawLoaded, rules) { fetch(it) }
        assertEquals(5, calls.last())
        assertEquals(listOf("visible"), continued.items.map { it.name })
        assertEquals(5, continued.page)
        assertEquals(5, continued.rawLoaded)
        assertTrue(continued.hasMore)
        assertFalse(continued.pendingContinuation)
        assertEquals(5, calls.size)
    }

    @Test
    fun `禁漫原始总量到底与无规则时不额外续页`() = runBlocking {
        val rules = listOf(AutoBlockRule(keyword = "block", matchTitle = true, matchTag = false))
        val endCalls = mutableListOf<Int>()
        val end = fetchJmWithContinuation(1, 0, rules) { pageNumber ->
            endCalls += pageNumber
            jmPage(listOf(album("1", "block-last")), total = 1)
        }
        assertEquals(listOf(1), endCalls)
        assertTrue(end.items.isEmpty())
        assertFalse(end.hasMore)
        assertFalse(end.pendingContinuation)
        assertEquals(1, end.page)

        val noRuleCalls = mutableListOf<Int>()
        val noRule = fetchJmWithContinuation(1, 0, emptyList()) { pageNumber ->
            noRuleCalls += pageNumber
            jmPage(listOf(album("1", "block-one"), album("2", "second")), total = 100)
        }
        assertEquals(listOf(1), noRuleCalls)
        assertEquals(listOf("block-one", "second"), noRule.items.map { it.name })
        assertEquals(1, noRule.page)
        assertEquals(2, noRule.rawLoaded)
        assertTrue(noRule.hasMore)
        assertFalse(noRule.pendingContinuation)
    }
}
