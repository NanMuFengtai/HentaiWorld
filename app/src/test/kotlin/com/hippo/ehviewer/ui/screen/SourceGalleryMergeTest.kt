package com.hippo.ehviewer.ui.screen

import com.ehviewer.core.source.SourceGallery
import com.ehviewer.core.source.SourceId
import org.junit.Assert.assertEquals
import org.junit.Test

/** hitomi / 哔咔列表分页合并：reset 自身去重，追加以已有 id 为准并保序。 */
class SourceGalleryMergeTest {
    private fun gallery(id: String, title: String = "title-$id") = SourceGallery(
        source = SourceId.HITOMI,
        id = id,
        title = title,
    )

    @Test
    fun repeatedIdAtPageBoundaryKeepsFirstOccurrence() {
        val page0 = listOf(gallery("101"), gallery("102", "first-seen"))
        val page1 = listOf(gallery("102", "shifted-duplicate"), gallery("103"))
        val merged = mergeSourceGalleryPage(page0, page1, reset = false)
        assertEquals(listOf("101", "102", "103"), merged.map { it.id })
        assertEquals("first-seen", merged.first { it.id == "102" }.title)
        assertEquals(merged.size, merged.map { it.id }.toSet().size)
    }

    @Test
    fun duplicateIdsInsideOnePageAreRemovedOnReset() {
        val incoming = listOf(gallery("102"), gallery("102"), gallery("103"))
        val merged = mergeSourceGalleryPage(listOf(gallery("101")), incoming, reset = true)
        assertEquals(listOf("102", "103"), merged.map { it.id })
    }

    @Test
    fun appendKeepsOrderAndSkipsExisting() {
        val current = listOf(gallery("101"), gallery("102"))
        val incoming = listOf(gallery("102"), gallery("104"), gallery("103"), gallery("104"))
        val merged = mergeSourceGalleryPage(current, incoming, reset = false)
        assertEquals(listOf("101", "102", "104", "103"), merged.map { it.id })
    }
}
