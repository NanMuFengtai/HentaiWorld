package com.hippo.ehviewer.ui.common

import com.ehviewer.core.source.SourceGallery
import com.ehviewer.core.source.SourceId
import com.ehviewer.core.source.SourceTag
import com.hippo.ehviewer.block.AutoBlockRule
import com.hippo.ehviewer.jm.JmApi
import com.hippo.ehviewer.nhentai.NhentaiApi
import com.hippo.ehviewer.ui.screen.hitomiAutoBlockTags
import com.hippo.ehviewer.ui.screen.hitomiAutoBlockTitle
import com.hippo.ehviewer.ui.screen.htmangaAutoBlockTags
import com.hippo.ehviewer.ui.screen.htmangaAutoBlockTitle
import com.hippo.ehviewer.ui.screen.jmAutoBlockTags
import com.hippo.ehviewer.ui.screen.jmAutoBlockTitle
import com.hippo.ehviewer.ui.screen.nhentai.nhentaiAutoBlockEnabled
import com.hippo.ehviewer.ui.screen.nhentaiAutoBlockTags
import com.hippo.ehviewer.ui.screen.nhentaiAutoBlockTitle
import com.hippo.ehviewer.ui.screen.picacg.picacgAutoBlockEnabled
import com.hippo.ehviewer.ui.screen.picacgAutoBlockTags
import com.hippo.ehviewer.ui.screen.picacgAutoBlockTitle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoBlockFeedTest {

    private fun gallery(id: String, title: String, tags: List<SourceTag> = emptyList()) = SourceGallery(
        source = SourceId.HITOMI,
        id = id,
        title = title,
        tags = tags,
    )

    private fun titleRule(keyword: String) = AutoBlockRule(keyword, matchTitle = true, matchTag = false)
    private fun tagRule(keyword: String) = AutoBlockRule(keyword, matchTitle = false, matchTag = true)
    private fun bothRule(keyword: String) = AutoBlockRule(keyword, matchTitle = true, matchTag = true)

    @Test
    fun `标题包含匹配按字面子串且区分大小写`() {
        val items = listOf(
            gallery("1", "My AI Art"),
            gallery("2", "ai art"),
            gallery("3", "rainbow"),
        )
        val feed = AutoBlockFeed(::hitomiAutoBlockTitle, ::hitomiAutoBlockTags)
        feed.updateRules(listOf(titleRule("AI")))

        val visible = feed.updateRaw(items)

        assertEquals(listOf("2", "3"), visible.map { it.id })
        assertFalse(visible.any { it.title == "My AI Art" })
    }

    @Test
    fun `hitomi与哔咔标签整条精确匹配，命名空间与裸标签按规则限定`() {
        val tagged = gallery(
            "1",
            "ordinary title",
            listOf(SourceTag("female", "ai"), SourceTag("", "big breasts")),
        )
        val hitomiFeed = AutoBlockFeed(::hitomiAutoBlockTitle, ::hitomiAutoBlockTags)
        val picacgFeed = AutoBlockFeed(::picacgAutoBlockTitle, ::picacgAutoBlockTags)

        listOf(
            hitomiFeed,
            picacgFeed,
        ).forEach { feed ->
            assertEquals(listOf("1"), feed.updateRaw(listOf(tagged)).map { it.id })
            feed.updateRules(listOf(tagRule("female:ai")))
            assertTrue(feed.updateRaw(listOf(tagged)).isEmpty())
            feed.updateRules(listOf(tagRule("ai")))
            // 规则不带命名空间时按 tag name 整条精确匹配，命中任意命名空间下的 ai。
            assertTrue(feed.updateRaw(listOf(tagged)).isEmpty())
            feed.updateRules(listOf(tagRule("female:a")))
            assertEquals(listOf("1"), feed.updateRaw(listOf(tagged)).map { it.id })
            feed.updateRules(listOf(tagRule("big breasts")))
            assertTrue(feed.updateRaw(listOf(tagged)).isEmpty())
            feed.updateRules(listOf(tagRule("artist:ai")))
            assertEquals(listOf("1"), feed.updateRaw(listOf(tagged)).map { it.id })
            feed.updateRules(listOf(tagRule("female:ai"), tagRule("unmatched")))
            assertTrue(feed.updateRaw(listOf(tagged)).isEmpty())
            feed.updateRules(emptyList())
            assertEquals(listOf("1"), feed.updateRaw(listOf(tagged)).map { it.id })
        }
    }

    @Test
    fun `都选时标题或标签任一命中即屏蔽`() {
        val tagMatchOnly = gallery("1", "ordinary", listOf(SourceTag("female", "ai")))
        val titleMatchOnly = gallery("2", "AI Art", emptyList())
        val neither = gallery("3", "ordinary", listOf(SourceTag("female", "other")))
        val feed = AutoBlockFeed(::hitomiAutoBlockTitle, ::hitomiAutoBlockTags)
        feed.updateRules(listOf(bothRule("AI"), tagRule("female:ai")))

        val visible = feed.updateRaw(listOf(tagMatchOnly, titleMatchOnly, neither))

        assertEquals(listOf("3"), visible.map { it.id })
    }

    @Test
    fun `绅士漫画禁漫nhentai列表无标签，标签规则不生效只按标题过滤`() {
        val htmangaItem = gallery("h1", "ordinary", listOf(SourceTag("female", "ai")))
        val htmangaFeed = AutoBlockFeed(::htmangaAutoBlockTitle, ::htmangaAutoBlockTags)
        htmangaFeed.updateRules(listOf(tagRule("female:ai")))
        assertEquals(listOf("h1"), htmangaFeed.updateRaw(listOf(htmangaItem)).map { it.id })
        htmangaFeed.updateRules(listOf(titleRule("ordinary")))
        assertTrue(htmangaFeed.updateRaw(listOf(htmangaItem)).isEmpty())

        val jmItem = JmApi.AlbumItem(id = "2", name = "ordinary")
        val jmFeed = AutoBlockFeed(::jmAutoBlockTitle, ::jmAutoBlockTags)
        jmFeed.updateRules(listOf(tagRule("female:ai")))
        assertEquals(listOf("2"), jmFeed.updateRaw(listOf(jmItem)).map { it.id })
        jmFeed.updateRules(listOf(titleRule("ordinary")))
        assertTrue(jmFeed.updateRaw(listOf(jmItem)).isEmpty())

        val nhentaiItem = NhentaiApi.GalleryItem(id = 3L, english_title = "ordinary")
        val nhentaiFeed = AutoBlockFeed(::nhentaiAutoBlockTitle, ::nhentaiAutoBlockTags)
        nhentaiFeed.updateRules(listOf(tagRule("female:ai")))
        assertEquals(listOf(3L), nhentaiFeed.updateRaw(listOf(nhentaiItem)).map { it.id })
        nhentaiFeed.updateRules(listOf(titleRule("ordinary")))
        assertTrue(nhentaiFeed.updateRaw(listOf(nhentaiItem)).isEmpty())
    }

    @Test
    fun `规则新增删除实时重筛且保留原始项，不发起任何加载`() {
        val raw = listOf(
            gallery("1", "AI Art"),
            gallery("2", "Other"),
            gallery("3", "ai lower"),
        )
        val feed = AutoBlockFeed(::hitomiAutoBlockTitle, ::hitomiAutoBlockTags)
        assertEquals(listOf("1", "2", "3"), feed.updateRaw(raw).map { it.id })

        val filtered = feed.updateRules(listOf(titleRule("AI")))
        assertEquals(listOf("2", "3"), filtered.map { it.id })
        assertEquals(raw, feed.rawItems)

        val restored = feed.updateRules(emptyList())
        assertEquals(listOf("1", "2", "3"), restored.map { it.id })
        assertEquals(raw, feed.rawItems)
    }

    @Test
    fun `全屏蔽页有界续载、不丢原始项与hasMore，并可继续到末页`() {
        val blocked = (0..4).map { gallery("b$it", "blocked $it") }
        val visible = gallery("v1", "visible target")
        val feed = AutoBlockFeed(::hitomiAutoBlockTitle, ::hitomiAutoBlockTags)
        feed.updateRules(listOf(titleRule("blocked")))

        // 模拟一次加载路径：连续全被屏蔽页最多额外续载 AUTO_BLOCK_CONTINUATION_LIMIT 页。
        val pages = listOf(
            listOf(blocked[0]),
            listOf(blocked[1]),
            listOf(blocked[2]),
            listOf(blocked[3]),
            listOf(visible),
        )
        var next = 0
        var continued = 0
        var hasMore = true
        var fetched = 0
        while (true) {
            fetched += 1
            val page = pages[next]
            val incomingVisible = feed.visibleCountIn(page)
            feed.updateRaw(feed.rawItems + page)
            hasMore = next < pages.lastIndex
            if (!shouldContinueAfterFilteredPage(incomingVisible, hasMore, continued)) break
            continued += 1
            next += 1
        }
        assertEquals(AUTO_BLOCK_CONTINUATION_LIMIT + 1, fetched)
        assertEquals(4, feed.rawItems.size)
        assertTrue(feed.items.isEmpty())
        assertTrue(hasMore)
        assertTrue(shouldContinueFromCurrentList(feed.items.size, feed.rawItems.size, hasMore))
        // 即使已有部分可见项，只要上次停在续载上限，恢复路径仍应从当前进度继续而不是重头再来。
        assertTrue(shouldContinueFromCurrentList(2, 4, hasMore, continuationPending = true))
        assertFalse(shouldContinueFromCurrentList(2, 4, hasMore, continuationPending = false))
        assertFalse(shouldContinueFromCurrentList(0, 4, hasMore = false, continuationPending = true))

        // 用户下拉刷新走恢复路径：从当前原始进度继续，同样受上限约束，最终拿到可见项并到达末页。
        val resumed = simulateResume(feed, pages, next + 1)
        assertEquals(1, resumed.fetched)
        assertEquals(5, feed.rawItems.size)
        assertEquals(listOf("v1"), feed.items.map { it.id })
        assertFalse(resumed.hasMore)
    }

    @Test
    fun `末页全被屏蔽时正常停止且不再续载`() {
        val feed = AutoBlockFeed(::hitomiAutoBlockTitle, ::hitomiAutoBlockTags)
        feed.updateRules(listOf(titleRule("blocked")))
        val page = listOf(gallery("b1", "blocked last"))
        val incomingVisible = feed.visibleCountIn(page)
        feed.updateRaw(feed.rawItems + page)

        assertFalse(shouldContinueAfterFilteredPage(incomingVisible, hasMore = false, continuedPages = 0))
        assertFalse(shouldContinueFromCurrentList(feed.items.size, feed.rawItems.size, hasMore = false))
        assertEquals(1, feed.rawItems.size)
        assertTrue(feed.items.isEmpty())
    }

    @Test
    fun `收藏模式完全旁路自动屏蔽，非收藏仍过滤`() {
        val titleMatch = gallery("1", "AI Art")
        val tagMatch = gallery("2", "ordinary", listOf(SourceTag("female", "ai")))
        val neither = gallery("3", "ordinary")
        val raw = listOf(titleMatch, tagMatch, neither)
        val nhentaiRaw = listOf(
            NhentaiApi.GalleryItem(id = 1L, english_title = "AI Art"),
            NhentaiApi.GalleryItem(id = 2L, english_title = "ordinary"),
            NhentaiApi.GalleryItem(id = 3L, english_title = "ordinary"),
        )
        val rules = listOf(titleRule("AI"), tagRule("female:ai"))

        assertFalse(nhentaiAutoBlockEnabled(NhentaiApi.MODE_FAVORITES))
        assertTrue(nhentaiAutoBlockEnabled(NhentaiApi.MODE_LATEST))
        assertFalse(picacgAutoBlockEnabled("favorites"))
        assertTrue(picacgAutoBlockEnabled("latest"))

        val nhentaiFavorites = AutoBlockFeed(
            ::nhentaiAutoBlockTitle,
            ::nhentaiAutoBlockTags,
            enabled = nhentaiAutoBlockEnabled(NhentaiApi.MODE_FAVORITES),
        )
        nhentaiFavorites.updateRules(rules)
        assertEquals(listOf(1L, 2L, 3L), nhentaiFavorites.updateRaw(nhentaiRaw).map { it.id })
        assertEquals(3, nhentaiFavorites.visibleCountIn(nhentaiRaw))
        assertEquals(nhentaiRaw, nhentaiFavorites.rawItems)
        // 收藏模式下规则继续变更也不重筛，始终展示原始收藏。
        nhentaiFavorites.updateRules(emptyList())
        assertEquals(listOf(1L, 2L, 3L), nhentaiFavorites.updateRules(rules).map { it.id })

        val picacgFavorites = AutoBlockFeed(
            ::picacgAutoBlockTitle,
            ::picacgAutoBlockTags,
            enabled = picacgAutoBlockEnabled("favorites"),
        )
        picacgFavorites.updateRules(rules)
        assertEquals(listOf("1", "2", "3"), picacgFavorites.updateRaw(raw).map { it.id })
        assertEquals(3, picacgFavorites.visibleCountIn(raw))

        val nhentaiDiscover = AutoBlockFeed(
            ::nhentaiAutoBlockTitle,
            ::nhentaiAutoBlockTags,
            enabled = nhentaiAutoBlockEnabled(NhentaiApi.MODE_LATEST),
        )
        nhentaiDiscover.updateRules(listOf(titleRule("AI")))
        assertEquals(listOf(2L, 3L), nhentaiDiscover.updateRaw(nhentaiRaw).map { it.id })

        val picacgDiscover = AutoBlockFeed(
            ::picacgAutoBlockTitle,
            ::picacgAutoBlockTags,
            enabled = picacgAutoBlockEnabled("latest"),
        )
        picacgDiscover.updateRules(rules)
        assertEquals(listOf("3"), picacgDiscover.updateRaw(raw).map { it.id })
        assertEquals(1, picacgDiscover.visibleCountIn(raw))
    }

    private data class ResumeResult(val fetched: Int, val hasMore: Boolean)

    private fun simulateResume(
        feed: AutoBlockFeed<SourceGallery>,
        pages: List<List<SourceGallery>>,
        startPage: Int,
    ): ResumeResult {
        var next = startPage
        var continued = 0
        var hasMore = true
        var fetched = 0
        while (true) {
            fetched += 1
            val page = pages[next]
            val incomingVisible = feed.visibleCountIn(page)
            feed.updateRaw(feed.rawItems + page)
            hasMore = next < pages.lastIndex
            if (!shouldContinueAfterFilteredPage(incomingVisible, hasMore, continued)) break
            continued += 1
            next += 1
        }
        return ResumeResult(fetched, hasMore)
    }
}
