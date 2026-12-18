package com.hippo.ehviewer.ui.screen

import com.ehviewer.core.model.SiteKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 搜索页提交去向（用户 12-17：全源要在禁漫段出现、选禁漫也要出现、
 * jm 码无论什么情况直达详情、搜过一次再点搜索栏不回旧状态）。
 */
class SearchSubmitRouteTest {

    @Test
    fun `jm 前缀编号任何目标源都直达禁漫详情`() {
        listOf(null, SiteKey.EH, SiteKey.NHENTAI, SiteKey.HITOMI, SiteKey.HTMANGA, SiteKey.PICACG, SiteKey.JM).forEach { target ->
            val route = resolveSearchSubmit("jm1363528", target)
            assertEquals("target=$target", SearchSubmitRoute.JmDetail(1363528L), route)
        }
        assertEquals(SearchSubmitRoute.JmDetail(1363528L), resolveSearchSubmit(" JM 001363528 ", SiteKey.EH))
    }

    @Test
    fun `纯数字只有目标禁漫时直达详情`() {
        assertEquals(SearchSubmitRoute.JmDetail(1363528L), resolveSearchSubmit("1363528", SiteKey.JM))
        // 其他目标不劫持：全部源进分段结果页（禁漫段按编号出卡），别的源走自己的搜索
        assertEquals(SearchSubmitRoute.AllSources("1363528"), resolveSearchSubmit("1363528", null))
        assertEquals(SearchSubmitRoute.SingleSource("1363528"), resolveSearchSubmit("1363528", SiteKey.EH))
        assertEquals(SearchSubmitRoute.SingleSource("1363528"), resolveSearchSubmit("1363528", SiteKey.HTMANGA))
    }

    @Test
    fun `禁漫普通关键词走禁漫列表并带排序`() {
        assertEquals(SearchSubmitRoute.JmList("青梅", "mr"), resolveSearchSubmit(" 青梅 ", SiteKey.JM, "mr"))
        assertEquals(SearchSubmitRoute.JmList("1363528abc", ""), resolveSearchSubmit("1363528abc", SiteKey.JM))
    }

    @Test
    fun `全部源和其它单源的关键词走向不变`() {
        assertEquals(SearchSubmitRoute.AllSources("青梅"), resolveSearchSubmit("青梅", null))
        assertEquals(SearchSubmitRoute.SingleSource("青梅"), resolveSearchSubmit("青梅", SiteKey.EH))
        assertNull(resolveSearchSubmit("   ", null))
    }

    @Test
    fun `从禁漫列表点搜索栏带当前查询目标禁漫和排序`() {
        assertEquals(
            SearchPagePrefill("1363528", SiteKey.JM, "mr"),
            jmListSearchPrefill(" 1363528 ", "mr"),
        )
        assertEquals(
            SearchPagePrefill("青梅", SiteKey.JM, "tf"),
            jmListSearchPrefill("青梅", "tf"),
        )
    }

    @Test
    fun `搜过一次后再点搜索栏回填当前查询目标排序而不回空白选源页`() {
        val last = SearchPageMemoryState(
            query = "1363528",
            targetSiteKey = SiteKey.JM,
            sort = "tf",
            language = "chinese",
            categories = setOf("doujinshi"),
            minStars = 3,
            pagesFrom = "1",
            pagesTo = "50",
            includeDeleted = true,
        )
        // 主页顶栏（无入参）重开搜索页：词/目标/排序/筛选原样回来
        assertEquals(last, initialSearchPageState("", "", "", last))
        // 还没搜过：空白默认
        assertEquals(SearchPageMemoryState(), initialSearchPageState("", "", "", null))
    }

    @Test
    fun `禁漫列表带进来的当前查询目标禁漫和排序优先于旧记忆`() {
        val stale = SearchPageMemoryState(query = "旧词", targetSiteKey = SiteKey.EH, sort = "date")
        val actual = initialSearchPageState("1363528", SiteKey.JM, "mr", stale)
        assertEquals(
            SearchPageMemoryState(query = "1363528", targetSiteKey = SiteKey.JM, sort = "mr"),
            actual,
        )
    }

    @Test
    fun `从结果页编辑时带出当前目标排序和全部高级筛选`() {
        val stale = SearchPageMemoryState(query = "旧词", targetSiteKey = SiteKey.JM, sort = "tf")
        val actual = initialSearchPageState(
            initialQuery = "love",
            initialTarget = SiteKey.EH,
            initialSort = "date",
            last = stale,
            initialLanguage = "chinese",
            initialCategories = setOf("manga", "doujinshi"),
            initialMinStars = 4,
            initialPagesFrom = "10",
            initialPagesTo = "50",
            initialIncludeDeleted = true,
        )
        assertEquals(
            SearchPageMemoryState(
                query = "love",
                targetSiteKey = SiteKey.EH,
                sort = "date",
                language = "chinese",
                categories = setOf("manga", "doujinshi"),
                minStars = 4,
                pagesFrom = "10",
                pagesTo = "50",
                includeDeleted = true,
            ),
            actual,
        )
    }

    @Test
    fun `编辑关键词未变时直接返回不提交`() {
        assertTrue(isUnchangedEditedQuery("love", " love "))
        assertFalse(isUnchangedEditedQuery("love", "lover"))
        assertFalse(isUnchangedEditedQuery("", "x"))
    }
}
