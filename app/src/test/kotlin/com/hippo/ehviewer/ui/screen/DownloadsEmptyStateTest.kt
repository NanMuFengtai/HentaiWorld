package com.hippo.ehviewer.ui.screen

import com.hippo.ehviewer.download.DownloadsFilterMode
import org.junit.Assert.assertEquals
import org.junit.Test

/** 下载页空态的原因判定：不能把「筛没了」说成「还没有下载」。 */
class DownloadsEmptyStateTest {

    @Test
    fun `全库没有下载才是还没有下载`() {
        val filter = DownloadsFilterState(DownloadsFilterMode.CUSTOM, "")
        assertEquals(DownloadsEmptyKind.NoDownloads, filter.emptyKind(totalCount = 0, visibleCount = 0))
    }

    @Test
    fun `有下载但搜索不匹配是搜索无结果`() {
        val filter = DownloadsFilterState(DownloadsFilterMode.CUSTOM, "", keyword = "不存在")
        assertEquals(DownloadsEmptyKind.SearchMiss, filter.emptyKind(totalCount = 12, visibleCount = 0))
    }

    @Test
    fun `搜索和筛选同时生效时先识别搜索`() {
        val filter = DownloadsFilterState(DownloadsFilterMode.CUSTOM, "标签A", state = 3, keyword = "x")
        assertEquals(DownloadsEmptyKind.SearchMiss, filter.emptyKind(totalCount = 12, visibleCount = 0))
    }

    @Test
    fun `有下载但标签或状态筛选为空是筛选无结果`() {
        val byLabel = DownloadsFilterState(DownloadsFilterMode.CUSTOM, "标签A")
        assertEquals(DownloadsEmptyKind.FilterMiss, byLabel.emptyKind(totalCount = 12, visibleCount = 0))
        val byState = DownloadsFilterState(DownloadsFilterMode.CUSTOM, "", state = 3)
        assertEquals(DownloadsEmptyKind.FilterMiss, byState.emptyKind(totalCount = 12, visibleCount = 0))
        val byArtist = DownloadsFilterState(DownloadsFilterMode.ARTIST, null)
        assertEquals(DownloadsEmptyKind.FilterMiss, byArtist.emptyKind(totalCount = 12, visibleCount = 0))
    }

    @Test
    fun `有可见条目时不是空态`() {
        val filter = DownloadsFilterState(DownloadsFilterMode.CUSTOM, "", keyword = "x")
        assertEquals(DownloadsEmptyKind.None, filter.emptyKind(totalCount = 12, visibleCount = 2))
    }
}
