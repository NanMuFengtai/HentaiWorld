package com.hippo.ehviewer.ui.screen.htmanga

import com.ehviewer.core.source.SourceGallery
import com.ehviewer.core.source.SourceId
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 12-17 00:54:45 闪退：HtmangaList 的分页合并未按 id 去重，
 * LazyVerticalGrid(key = { it.id }) 遇到重复 gid 414077 直接抛 IllegalArgumentException。
 */
class HtmangaListMergeTest {
    private fun gallery(id: String, title: String = "title-$id") = SourceGallery(
        source = SourceId.HTMANGA,
        id = id,
        title = title,
    )

    @Test
    fun repeatedIdAtPageBoundaryKeepsOnlyFirstOccurrence() {
        val page0 = listOf(gallery("414076"), gallery("414077", "first-seen"))
        val page1 = listOf(gallery("414077", "shifted-duplicate"), gallery("414078"))
        val merged = mergeHtmangaPage(page0, page1, reset = false)
        assertEquals(listOf("414076", "414077", "414078"), merged.map { it.id })
        assertEquals("first-seen", merged.first { it.id == "414077" }.title)
        assertEquals(merged.size, merged.map { it.id }.toSet().size)
    }

    @Test
    fun duplicateIdsInsideOnePageAreRemoved() {
        val incoming = listOf(gallery("414077"), gallery("414077"), gallery("414078"))
        assertEquals(listOf("414077", "414078"), mergeHtmangaPage(emptyList(), incoming, reset = true).map { it.id })
    }

    @Test
    fun reloadReplacesInsteadOfAppending() {
        val merged = mergeHtmangaPage(listOf(gallery("414077")), listOf(gallery("414080")), reset = true)
        assertEquals(listOf("414080"), merged.map { it.id })
    }
}
