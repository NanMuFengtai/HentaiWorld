package com.hippo.ehviewer.ui.screen.research

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 搜索结果状态机纯逻辑：阶段、折叠计数、首屏/分页错误分离、重试与切源决策。 */
class ResearchStateTest {

    @Test
    fun `首屏错误和分页错误分开归属，有结果时不进入首屏失败态`() {
        assertTrue(errorIsFirstPage(reset = true))
        assertFalse(errorIsFirstPage(reset = false))

        assertEquals(
            SourcePhase.Results,
            sourcePhase(hasItems = true, loading = true, loaded = true, firstError = null, canSearch = true),
        )
        assertEquals(
            SourcePhase.LoadingFirst,
            sourcePhase(hasItems = false, loading = true, loaded = false, firstError = null, canSearch = true),
        )
        assertEquals(
            SourcePhase.NotFound,
            sourcePhase(hasItems = false, loading = false, loaded = true, firstError = null, canSearch = true),
        )
        assertEquals(
            SourcePhase.FailedFirst,
            sourcePhase(hasItems = false, loading = false, loaded = false, firstError = "boom", canSearch = true),
        )
        assertEquals(
            SourcePhase.Unsupported,
            sourcePhase(hasItems = false, loading = false, loaded = false, firstError = null, canSearch = false),
        )
    }

    @Test
    fun `只有结果和首屏加载中进主区，无效和失败进其他来源折叠`() {
        assertTrue(isMainSection(SourcePhase.Results))
        assertTrue(isMainSection(SourcePhase.LoadingFirst))
        assertFalse(isMainSection(SourcePhase.Unsupported))
        assertFalse(isMainSection(SourcePhase.NotFound))
        assertFalse(isMainSection(SourcePhase.FailedFirst))

        assertTrue(isFoldedSection(SourcePhase.Unsupported))
        assertTrue(isFoldedSection(SourcePhase.NotFound))
        assertTrue(isFoldedSection(SourcePhase.FailedFirst))
        assertFalse(isFoldedSection(SourcePhase.Results))
    }

    @Test
    fun `1363528 场景四个不支持一个未找到折叠，禁漫结果在主区`() {
        val phases = listOf(
            SourcePhase.Unsupported,
            SourcePhase.Unsupported,
            SourcePhase.Unsupported,
            SourcePhase.Unsupported,
            SourcePhase.NotFound,
            SourcePhase.Results,
        )
        val counts = foldedCounts(phases)
        assertEquals(FoldedCounts(unsupported = 4, notFound = 1, failed = 0), counts)
        assertEquals(5, counts.total)
        assertTrue(counts.hasAny)
        assertFalse(showAllSourcesEmptyState(phases, totalResults = 1, anyLoading = false))
        assertEquals(ResultsSummary.Found, resultsSummary(1, anyLoading = false, allUnsupported = false))
    }

    @Test
    fun `加载中不计入找到结果也不提前显示空态`() {
        val loadingOnly = listOf(SourcePhase.LoadingFirst, SourcePhase.Unsupported)
        assertEquals(FoldedCounts(unsupported = 1), foldedCounts(loadingOnly))
        assertFalse(showAllSourcesEmptyState(loadingOnly, totalResults = 0, anyLoading = true))
        assertEquals(ResultsSummary.None, resultsSummary(0, anyLoading = true, allUnsupported = false))
        assertEquals(ResultsSummary.FoundStillSearching, resultsSummary(3, anyLoading = true, allUnsupported = false))
    }

    @Test
    fun `全部无效或全部无结果时不折叠，直接空态`() {
        val allFolded = listOf(
            SourcePhase.Unsupported,
            SourcePhase.Unsupported,
            SourcePhase.NotFound,
            SourcePhase.FailedFirst,
            SourcePhase.NotFound,
            SourcePhase.FailedFirst,
        )
        assertEquals(FoldedCounts(unsupported = 2, notFound = 2, failed = 2), foldedCounts(allFolded))
        assertTrue(showAllSourcesEmptyState(allFolded, totalResults = 0, anyLoading = false))
        assertFalse(showAllSourcesEmptyState(allFolded, totalResults = 0, anyLoading = true))
        assertFalse(showAllSourcesEmptyState(allFolded, totalResults = 1, anyLoading = false))

        assertTrue(allSourcesUnsupported(List(6) { SourcePhase.Unsupported }))
        assertFalse(allSourcesUnsupported(allFolded))
        assertEquals(ResultsSummary.AllUnsupported, resultsSummary(0, anyLoading = false, allUnsupported = true))
        assertEquals(ResultsSummary.NoMatch, resultsSummary(0, anyLoading = false, allUnsupported = false))
        assertEquals(ResultsSummary.Found, resultsSummary(2, anyLoading = false, allUnsupported = false))
    }

    @Test
    fun `分页失败后不自动重发，只允许重试失败页`() {
        assertTrue(shouldAutoLoadMore(loaded = true, loading = false, hasMore = true, pageError = null, canSearch = true))
        assertFalse(shouldAutoLoadMore(loaded = true, loading = false, hasMore = true, pageError = "boom", canSearch = true))
        assertFalse(shouldAutoLoadMore(loaded = true, loading = true, hasMore = true, pageError = null, canSearch = true))
        assertFalse(shouldAutoLoadMore(loaded = true, loading = false, hasMore = false, pageError = null, canSearch = true))
        assertFalse(shouldAutoLoadMore(loaded = true, loading = false, hasMore = true, pageError = null, canSearch = false))

        assertTrue(shouldRetryFailedPage(loaded = true, loading = false, hasItems = true, pageError = "boom"))
        assertFalse(shouldRetryFailedPage(loaded = true, loading = false, hasItems = false, pageError = "boom"))
        assertFalse(shouldRetryFailedPage(loaded = true, loading = true, hasItems = true, pageError = "boom"))
        assertFalse(shouldRetryFailedPage(loaded = true, loading = false, hasItems = true, pageError = null))
    }

    @Test
    fun `自动屏蔽续取到上限的待继续源进主区不算未找到且不自动追页`() {
        assertEquals(
            SourcePhase.Results,
            sourcePhase(
                hasItems = false,
                loading = false,
                loaded = true,
                firstError = null,
                canSearch = true,
                pendingContinuation = true,
            ),
        )
        assertEquals(
            SourcePhase.Results,
            sourcePhase(
                hasItems = false,
                loading = true,
                loaded = true,
                firstError = null,
                canSearch = true,
                pendingContinuation = true,
            ),
        )
        // 待继续不能算未找到被折叠，也不能让全部源空态把它的「继续加载」入口盖掉。
        assertTrue(isMainSection(SourcePhase.Results))
        assertFalse(
            showAllSourcesEmptyState(
                phases = listOf(SourcePhase.Results, SourcePhase.Unsupported),
                totalResults = 0,
                anyLoading = false,
            ),
        )
        assertEquals(FoldedCounts(unsupported = 1), foldedCounts(listOf(SourcePhase.Results, SourcePhase.Unsupported)))

        assertTrue(
            shouldAutoLoadMore(
                loaded = true,
                loading = false,
                hasMore = true,
                pageError = null,
                canSearch = true,
            ),
        )
        assertFalse(
            shouldAutoLoadMore(
                loaded = true,
                loading = false,
                hasMore = true,
                pageError = null,
                canSearch = true,
                pendingContinuation = true,
            ),
        )
        // 默认参数保持旧调用行为。
        assertTrue(shouldAutoLoadMore(loaded = true, loading = false, hasMore = true, pageError = null, canSearch = true))
    }

    @Test
    fun `切源只加载从没请求过的源，已有状态不重置`() {
        assertTrue(shouldLoadOnSwitch(mappingExists = false, loading = false))
        assertFalse(shouldLoadOnSwitch(mappingExists = true, loading = false))
        assertFalse(shouldLoadOnSwitch(mappingExists = false, loading = true))
    }

    @Test
    fun `专辑查询异常失败后全部源顶栏重试要重拉禁漫`() {
        assertTrue(shouldRetryJmOnAllRetry(firstError = null, attempted = true, albumLookupFailed = true))
        assertTrue(shouldRetryJmOnAllRetry(firstError = "boom", attempted = true, albumLookupFailed = false))
        assertTrue(shouldRetryJmOnAllRetry(firstError = null, attempted = false, albumLookupFailed = false))
        // 正常关键词搜索空结果（已请求成功、非专辑异常）不自动重拉
        assertFalse(shouldRetryJmOnAllRetry(firstError = null, attempted = true, albumLookupFailed = false))
    }
}
