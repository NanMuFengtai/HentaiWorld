package com.hippo.ehviewer.ui.screen.detail

import com.ehviewer.core.model.SiteKey
import org.junit.Assert.assertEquals
import org.junit.Test

/** 详情标签/作者 → 统一结果页查询构造：各源保留自己认得的命名空间，关键词源用裸名。 */
class DetailTagQueryTest {

    @Test
    fun `hitomi tag and author keep namespace and clean display name`() {
        assertEquals(
            DetailTagSearchQuery("female:big breasts", "big breasts"),
            detailTagSearchQuery(SiteKey.HITOMI, "female", " big breasts "),
        )
        assertEquals(
            DetailTagSearchQuery("artist:some name", "some name"),
            detailTagSearchQuery(SiteKey.HITOMI, "artist", "some name"),
        )
        assertEquals(
            DetailTagSearchQuery("tag:sole male", "sole male"),
            detailTagSearchQuery(SiteKey.HITOMI, null, "sole male"),
        )
    }

    @Test
    fun `nhentai uses namespace except category and language`() {
        assertEquals(
            DetailTagSearchQuery("parody:blue archive", "blue archive"),
            detailTagSearchQuery(SiteKey.NHENTAI, "parody", "blue archive"),
        )
        assertEquals(
            DetailTagSearchQuery("artist:fei", "fei"),
            detailTagSearchQuery(SiteKey.NHENTAI, "artist", "fei"),
        )
        assertEquals(
            DetailTagSearchQuery("big breasts", "big breasts"),
            detailTagSearchQuery(SiteKey.NHENTAI, "category", "big breasts"),
        )
        assertEquals(
            DetailTagSearchQuery("english", "english"),
            detailTagSearchQuery(SiteKey.NHENTAI, "language", "english"),
        )
        assertEquals(
            DetailTagSearchQuery("x", "x"),
            detailTagSearchQuery(SiteKey.NHENTAI, null, "x"),
        )
    }

    @Test
    fun `keyword only sources use bare name`() {
        for (site in listOf(SiteKey.HTMANGA, SiteKey.JM, SiteKey.PICACG, SiteKey.EH)) {
            assertEquals(
                "site=$site",
                DetailTagSearchQuery("韩漫", "韩漫"),
                detailTagSearchQuery(site, "tag", " 韩漫 "),
            )
        }
    }
}
