package com.hippo.ehviewer.ui.screen

import com.ehviewer.core.database.dao.SearchDao
import com.ehviewer.core.database.model.Search
import com.ehviewer.core.model.SiteKey
import com.hippo.ehviewer.jm.JmApi
import com.hippo.ehviewer.nhentai.NhentaiApi
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 搜索页 #10 目标/筛选保位、重置与折叠计数，#12 历史折叠/删除撤销恢复位置。 */
class SearchPageUiStateTest {

    @Test
    fun `进入时带出的初始筛选挂在初始目标上，全部源不保存筛选`() {
        val initial = SearchFilterValues(
            sort = NhentaiApi.SORT_DATE,
            language = "chinese",
            categories = setOf("manga"),
            minStars = 3,
        )
        val form = initialSearchPageFormState(SiteKey.NHENTAI, initial)
        assertEquals(SiteKey.NHENTAI, form.targetSiteKey)
        assertEquals(initial, form.currentFilters)

        val all = initialSearchPageFormState(null, initial)
        assertEquals(null, all.targetSiteKey)
        assertEquals(SearchFilterValues(), all.currentFilters)
    }

    @Test
    fun `切换目标保留各自筛选，切回恢复，全部源不带筛选`() {
        var form = initialSearchPageFormState(
            SiteKey.EH,
            SearchFilterValues(language = "chinese", categories = setOf("manga"), minStars = 3),
        )
        form = form.updateCurrentFilters { it.copy(minStars = 4) }
        form = form.selectTarget(SiteKey.NHENTAI)
        assertEquals(SearchFilterValues(), form.currentFilters)
        form = form.updateCurrentFilters { it.copy(sort = NhentaiApi.SORT_DATE, language = "english") }

        form = form.selectTarget(SiteKey.EH)
        assertEquals(
            SearchFilterValues(language = "chinese", categories = setOf("manga"), minStars = 4),
            form.currentFilters,
        )

        form = form.selectTarget(null)
        assertEquals(SearchFilterValues(), form.currentFilters)
        // 全部源下编辑筛选不产生也不保存任何条件
        val unchanged = form.updateCurrentFilters { it.copy(sort = "x") }
        assertEquals(form, unchanged)

        // 从全部源切回 nhentai：该源之前选的仍恢复
        form = form.selectTarget(SiteKey.NHENTAI)
        assertEquals(SearchFilterValues(sort = NhentaiApi.SORT_DATE, language = "english"), form.currentFilters)
    }

    @Test
    fun `重置只清当前目标，保留其它目标和当前目标不变`() {
        var form = initialSearchPageFormState(SiteKey.EH, SearchFilterValues(categories = setOf("manga")))
        form = form.selectTarget(SiteKey.JM).updateCurrentFilters { it.copy(sort = JmApi.ORDER_LATEST) }
        form = form.selectTarget(SiteKey.EH).resetCurrentFilters()
        assertEquals(SearchFilterValues(), form.currentFilters)
        assertEquals(SiteKey.EH, form.targetSiteKey)

        form = form.selectTarget(SiteKey.JM)
        assertEquals(SearchFilterValues(sort = JmApi.ORDER_LATEST), form.currentFilters)
        // 全部源重置是空操作
        assertEquals(form.selectTarget(null).resetCurrentFilters(), form.selectTarget(null))
    }

    @Test
    fun `有效筛选只保留当前源支持的项，全部源一律为空`() {
        val everything = SearchFilterValues(
            sort = NhentaiApi.SORT_DATE,
            language = "chinese",
            categories = setOf("manga"),
            minStars = 3,
            pagesFrom = "10",
            pagesTo = "50",
            includeDeleted = true,
        )
        assertEquals(SearchFilterValues(), effectiveSearchFilters(null, everything))
        assertEquals(
            SearchFilterValues(sort = NhentaiApi.SORT_DATE, language = "chinese"),
            effectiveSearchFilters(SiteKey.NHENTAI, everything),
        )
        assertEquals(
            SearchFilterValues(language = "chinese", categories = setOf("manga"), minStars = 3, pagesFrom = "10", pagesTo = "50", includeDeleted = true),
            effectiveSearchFilters(SiteKey.EH, everything),
        )
        assertEquals(SearchFilterValues(sort = NhentaiApi.SORT_DATE), effectiveSearchFilters(SiteKey.JM, everything))
        // 绅士漫画 / 哔咔 / hitomi 按各自能力表只留支持的项
        assertEquals(SearchFilterValues(), effectiveSearchFilters(SiteKey.HTMANGA, everything))
        assertEquals(SearchFilterValues(sort = NhentaiApi.SORT_DATE), effectiveSearchFilters(SiteKey.PICACG, everything))
        assertEquals(SearchFilterValues(language = "chinese"), effectiveSearchFilters(SiteKey.HITOMI, everything))
    }

    @Test
    fun `高级筛选计数按已选高级项，非 E 站恒为零`() {
        assertEquals(0, advancedFilterCount(SiteKey.EH, SearchFilterValues()))
        assertEquals(0, advancedFilterCount(SiteKey.NHENTAI, SearchFilterValues(minStars = 4, includeDeleted = true)))
        val advanced = SearchFilterValues(
            categories = setOf("manga", "doujinshi", "not-a-category"),
            minStars = 4,
            pagesFrom = "10",
            pagesTo = "50",
            includeDeleted = true,
        )
        assertEquals(6, advancedFilterCount(SiteKey.EH, advanced))
    }

    @Test
    fun `任一有效筛选生效时显示重置，无效或不支持项不算`() {
        assertFalse(SearchFilterValues().hasActiveFilters(SiteKey.EH))
        assertFalse(SearchFilterValues(sort = "date").hasActiveFilters(SiteKey.EH))
        assertFalse(SearchFilterValues(categories = setOf("manga")).hasActiveFilters(null))
        assertFalse(SearchFilterValues(language = "chinese").hasActiveFilters(SiteKey.JM))
        assertTrue(SearchFilterValues(language = "chinese").hasActiveFilters(SiteKey.EH))
        assertTrue(SearchFilterValues(categories = setOf("manga")).hasActiveFilters(SiteKey.EH))
        assertTrue(SearchFilterValues(sort = JmApi.ORDER_LATEST).hasActiveFilters(SiteKey.JM))
    }

    @Test
    fun `历史默认只显示前 9 条，展开显示全部`() {
        val history = (1..12).map { "q$it" }
        assertEquals((1..9).map { "q$it" }, visibleSearchHistory(history, expanded = false))
        assertEquals(history, visibleSearchHistory(history, expanded = true))
        assertEquals(emptyList<String>(), visibleSearchHistory(emptyList(), expanded = false))
    }

    @Test
    fun `删除与撤销恢复原位置，越界安全`() {
        val history = listOf("a", "b", "c", "d")
        val removed = removeSearchHistoryAt(history, 2)
        assertEquals(listOf("a", "b", "d"), removed)
        assertEquals(history, restoreSearchHistoryAt(removed, 2, "c"))
        assertEquals(listOf("a", "b", "d", "c"), restoreSearchHistoryAt(removed, 99, "c"))
        assertEquals(listOf("z", "a", "b", "d"), restoreSearchHistoryAt(removed, -1, "z"))
        assertEquals(history, removeSearchHistoryAt(history, 99))
        assertEquals(history, removeSearchHistoryAt(history, -1))
    }

    @Test
    fun `清空确认数量取全部历史，空表与 60 条边界一致`() = runBlocking {
        val empty = FakeSearchHistoryDao()
        val emptyHistory = empty.loadSearchHistory()
        assertEquals(emptyList<String>(), emptyHistory)
        assertEquals(0, searchHistoryClearCount(emptyHistory))

        val sixty = FakeSearchHistoryDao((1..60).map { "q$it" })
        val loaded60 = sixty.loadSearchHistory()
        assertEquals(60, loaded60.size)
        assertEquals(60, searchHistoryClearCount(loaded60))
        sixty.clear()
        assertEquals(0, searchHistoryClearCount(sixty.loadSearchHistory()))
    }

    @Test
    fun `超过 60 条时确认数量不再被截断，清空后全部消失`() = runBlocking {
        val dao = FakeSearchHistoryDao((1..75).map { "q$it" })
        val history = dao.loadSearchHistory()
        assertEquals(75, history.size)
        // 折叠只影响默认展示前 9 条；展开计数与清空确认数量都取全部 75 条
        assertEquals(9, visibleSearchHistory(history, expanded = false).size)
        assertEquals(75, visibleSearchHistory(history, expanded = true).size)
        assertEquals(75, searchHistoryClearCount(history))

        // 搜索框里输入关键词只影响 suggestions 前缀查询，不缩窄历史列表与清空范围
        assertEquals(listOf("q7", "q70", "q71"), dao.suggestions("q7", 3))
        assertEquals(75, searchHistoryClearCount(dao.loadSearchHistory()))

        dao.clear()
        assertEquals(emptyList<String>(), dao.loadSearchHistory())
        assertEquals(0, searchHistoryClearCount(dao.loadSearchHistory()))
    }

    @Test
    fun `旧库重复搜索词按页面可见条目计数，清空仍清掉整表`() = runBlocking {
        // 旧库可能有同一 query 的多行；列表按去重搜索词展示，确认数量也应与可见条目一致
        val dao = FakeSearchHistoryDao((1..70).map { "q$it" } + listOf("q1", "q1", "q2"))
        val history = dao.loadSearchHistory()
        assertEquals(70, history.size)
        assertEquals(70, searchHistoryClearCount(history))
        assertEquals(73, dao.count())

        dao.clear()
        assertEquals(emptyList<String>(), dao.loadSearchHistory())
        assertEquals(0, dao.count())
    }
}

/** 按 SearchDao 的 SQL 口径模拟：list/rawSuggestions 对 query 去重并按 date 倒序，clear 清掉整表所有行。 */
private class FakeSearchHistoryDao(preload: List<String> = emptyList()) : SearchDao {
    private val rows = mutableListOf<Search>()
    private var nextId = 1

    init {
        preload.forEachIndexed { index, query -> rows += Search(10_000L - index, query, nextId++) }
    }

    override suspend fun clear() {
        rows.clear()
    }

    override suspend fun deleteQuery(query: String) {
        rows.removeAll { it.query == query }
    }

    override suspend fun rawSuggestions(prefix: String, limit: Int): List<String> = suggestions(prefix, limit)

    override suspend fun list(limit: Int): List<String> = ordered().take(limit)

    override suspend fun count(): Int = rows.size

    override suspend fun insert(search: Search) {
        rows += search.copy(id = nextId++)
    }

    private fun suggestions(prefix: String, limit: Int): List<String> = ordered().filter { it.startsWith(prefix, ignoreCase = true) }.take(limit)

    private fun ordered(): List<String> = rows.sortedByDescending { it.date }.distinctBy { it.query }.map { it.query }
}
