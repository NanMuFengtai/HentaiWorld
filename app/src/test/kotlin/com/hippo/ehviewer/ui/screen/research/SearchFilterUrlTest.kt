package com.hippo.ehviewer.ui.screen.research

import com.ehviewer.core.model.SiteKey
import com.hippo.ehviewer.client.EhUtils
import com.hippo.ehviewer.ui.main.AdvanceTable
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 搜索页选完筛选之后，**交给请求构造器的值对不对**。
 *
 * 上一环（UI → `SearchFilter` → handler）由 [SourceSearchApiTest] 覆盖；这里盯紧最容易漂的一段：
 * 分类 key → 位掩码、语言 tag → 站点下标、星级/页数/已删除 → 高级搜索字段。
 * 字段到 URL 参数（`f_cats` / `f_srdd` / `f_spf` / `f_spt` / `f_sto`）是既有 `ListUrlBuilder`
 * 的活儿，真机 logcat 里那行 `EH url=` 可以直接对。
 */
class SearchFilterUrlTest {

    @Test
    fun ehBuilderCarriesEveryAdvancedFilter() {
        val builder = ehSearchUrlBuilder(
            "love",
            SearchFilter(
                target = SiteKey.EH,
                categories = setOf("doujinshi"),
                language = "chinese",
                minStars = 4,
                pagesFrom = 100,
                pagesTo = 500,
                includeDeleted = true,
            ),
        )

        assertEquals(EhUtils.DOUJINSHI, builder.category)
        assertEquals(SearchFilterOptions.ehLanguageIndex("chinese"), builder.language)
        assertEquals("love", builder.keyword)
        assertEquals(4, builder.minRating)
        assertEquals(100, builder.pageFrom)
        assertEquals(500, builder.pageTo)
        assertTrue("「浏览已删除」要走 advsearch 的 f_sto", builder.advanceSearch and AdvanceTable.STO != 0)
    }

    @Test
    fun emptyFilterKeepsDefaults() {
        val builder = ehSearchUrlBuilder("love", null)

        assertEquals(EhUtils.NONE, builder.category)
        assertEquals(-1, builder.language)
        assertEquals(-1, builder.minRating)
        assertEquals(-1, builder.pageFrom)
        assertEquals(-1, builder.pageTo)
        assertEquals("没选已删除就不该带 advsearch", -1, builder.advanceSearch)
    }

    @Test
    fun unknownCategoryKeyDoesNotBreakMask() {
        val builder = ehSearchUrlBuilder("love", SearchFilter(categories = setOf("doujinshi", "nope")))

        assertEquals(EhUtils.DOUJINSHI, builder.category)
    }

    @Test
    fun singleSourceSearchOnlyCallsThatOneHandler() = runBlocking {
        // 用户点「E-Hentai」提交：只该有 E 站这一条请求，不许顺手把五家都拉一遍
        val calls = mutableListOf<ResearchSource>()
        val handlers = ResearchSource.entries.associateWith { source ->
            object : SourceSearchHandler {
                override suspend fun fetch(
                    mapping: MappedQuery,
                    page: Int,
                    nextUrl: String?,
                    filter: SearchFilter?,
                ): SourceSearchPage {
                    calls += source
                    return SourceSearchPage(source, emptyList(), hasMore = false)
                }
            }
        }

        SourceSearchApi(handlers, retryDelayMs = 1).search(
            SearchFilter(target = SiteKey.EH, categories = setOf("doujinshi")),
            query = "love",
        )

        assertEquals(listOf(ResearchSource.EH), calls)
    }

    @Test
    fun filterReachesHandlerUnchanged() = runBlocking {
        var seen: SearchFilter? = null
        val handlers = mapOf(
            ResearchSource.EH to object : SourceSearchHandler {
                override suspend fun fetch(
                    mapping: MappedQuery,
                    page: Int,
                    nextUrl: String?,
                    filter: SearchFilter?,
                ): SourceSearchPage {
                    seen = filter
                    return SourceSearchPage(ResearchSource.EH, emptyList(), hasMore = false)
                }
            },
        )
        val filter = SearchFilter(
            target = SiteKey.EH,
            categories = setOf("doujinshi"),
            language = "chinese",
            minStars = 4,
            pagesFrom = 100,
            pagesTo = 500,
            includeDeleted = true,
        )

        SourceSearchApi(handlers, retryDelayMs = 1).search(filter, query = "love")

        assertEquals(filter, seen)
        assertNull("单源搜索不该混进别的源的筛选字段", seen?.sort)
    }

    // ---------- 语言筛选：两个「UI 有选项、请求却没带上」的回归 ----------

    @Test
    fun ehJapaneseLanguageIsPrefixedIntoKeyword() {
        // GalleryInfo.S_LANG_TAGS 里没有 language:japanese，但 E 站搜索认它；
        // 选「日文」不能因为查表 -1 就把筛选丢掉。
        val builder = ehSearchUrlBuilder("love", SearchFilter(language = "japanese"))

        assertEquals("language:japanese love", builder.keyword)
        assertEquals(-1, builder.language)
    }

    @Test
    fun ehChineseLanguageStillUsesIndexNotKeywordPrefix() {
        // 老路径不能被改坏：中文在表里，继续走下标记，keyword 保持裸词
        val builder = ehSearchUrlBuilder("love", SearchFilter(language = "chinese"))

        assertEquals("love", builder.keyword)
        assertEquals(SearchFilterOptions.ehLanguageIndex("chinese"), builder.language)
    }

    @Test
    fun unknownLanguageIsNotInjectedIntoKeyword() {
        val builder = ehSearchUrlBuilder("love", SearchFilter(language = "klingon"))

        assertEquals("love", builder.keyword)
        assertEquals(-1, builder.language)
    }

    @Test
    fun nhentaiQueryCarriesLanguagePrefix() {
        // nhentai 的语言是查询语法 language:<tag>，不是独立参数
        assertEquals("language:chinese love", nhentaiSearchQuery("love", "chinese"))
        assertEquals("language:japanese love", nhentaiSearchQuery("love", "japanese"))
        assertEquals("love", nhentaiSearchQuery("love", null))
        assertEquals("love", nhentaiSearchQuery("love", " "))
        // 用户自己已经写了 language: 就别叠两层
        assertEquals("language:korean love", nhentaiSearchQuery("language:korean love", "chinese"))
        // 不认识的值不往查询里塞
        assertEquals("love", nhentaiSearchQuery("love", "klingon"))
    }
}
