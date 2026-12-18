package com.hippo.ehviewer.download.source

import com.ehviewer.core.model.SiteKey
import com.ehviewer.core.source.SourceGallery
import com.ehviewer.core.source.SourceId
import com.ehviewer.core.source.SourceImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SourceGalleryEntityTest {
    @Test
    fun `来源封面 URL 写入 GALLERIES 的 THUMB`() {
        val coverUrl = "https://tn.hitomi.la/abc.webp"
        val gallery = SourceGallery(
            source = SourceId.HITOMI,
            id = "4414034",
            title = "测试",
            cover = SourceImage(urls = listOf(coverUrl), headers = mapOf("referer" to "https://hitomi.la/")),
        )
        val entity = sourceGalleryEntity(SiteKey.HITOMI, gallery, pages = 6)
        assertEquals(coverUrl, entity?.thumbKey)
    }

    @Test
    fun `没有封面时 THUMB 保持为空`() {
        val gallery = SourceGallery(
            source = SourceId.HTMANGA,
            id = "404191",
            title = "测试",
            cover = null,
        )
        assertNull(sourceGalleryEntity(SiteKey.HTMANGA, gallery, pages = 50)?.thumbKey)
    }
}
