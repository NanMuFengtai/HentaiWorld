package com.hippo.ehviewer.ui.screen

import com.hippo.ehviewer.download.DownloadsFilterMode
import org.junit.Assert.assertEquals
import org.junit.Test

/** 下载页空态的原因判定：不能把「筛没了」说成「还没有下载」。 */
class DownloadsEmptyStateTest {

    @Test
    fun `全库没有下载才是还没有下载`() {
        val filter = DownloadsFilterState(DownloadsFilterMode.CUSTOM, "")
        assertEquals(DownloadsEmptyKind.NoDownloads, filter.emptyKind(libraryTotal = 0, keywordMatchCount = 0, visibleCount = 0))
    }

    @Test
    fun `有下载但搜索不匹配是搜索无结果`() {
        val filter = DownloadsFilterState(DownloadsFilterMode.CUSTOM, "", keyword = "不存在")
        assertEquals(DownloadsEmptyKind.SearchMiss, filter.emptyKind(libraryTotal = 12, keywordMatchCount = 0, visibleCount = 0))
    }

    @Test
    fun `搜索有匹配但叠加筛选为空是筛选无结果`() {
        val filter = DownloadsFilterState(
            DownloadsFilterMode.CUSTOM,
            "标签A",
            status = DownloadStatusFilter.FINISHED,
            keyword = "x",
        )
        assertEquals(DownloadsEmptyKind.FilterMiss, filter.emptyKind(libraryTotal = 12, keywordMatchCount = 3, visibleCount = 0))
    }

    @Test
    fun `有下载但标签或状态筛选为空是筛选无结果`() {
        val byLabel = DownloadsFilterState(DownloadsFilterMode.CUSTOM, "标签A")
        assertEquals(DownloadsEmptyKind.FilterMiss, byLabel.emptyKind(libraryTotal = 12, keywordMatchCount = 12, visibleCount = 0))
        val byState = DownloadsFilterState(DownloadsFilterMode.CUSTOM, "", status = DownloadStatusFilter.FINISHED)
        assertEquals(DownloadsEmptyKind.FilterMiss, byState.emptyKind(libraryTotal = 12, keywordMatchCount = 12, visibleCount = 0))
        val byArtist = DownloadsFilterState(DownloadsFilterMode.ARTIST, null)
        assertEquals(DownloadsEmptyKind.FilterMiss, byArtist.emptyKind(libraryTotal = 12, keywordMatchCount = 12, visibleCount = 0))
    }

    @Test
    fun `有可见条目时不是空态`() {
        val filter = DownloadsFilterState(DownloadsFilterMode.CUSTOM, "", keyword = "x")
        assertEquals(DownloadsEmptyKind.None, filter.emptyKind(libraryTotal = 12, keywordMatchCount = 3, visibleCount = 2))
    }
}
