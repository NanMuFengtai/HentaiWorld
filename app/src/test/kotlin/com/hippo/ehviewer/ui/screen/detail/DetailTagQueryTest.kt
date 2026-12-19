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
    fun `nhentai keeps every native namespace without quotes`() {
        val native = listOf(
            "tag" to "big breasts",
            "artist" to "fei",
            "parody" to "blue archive",
            "character" to "hakurei reimu",
            "group" to "foo",
            "category" to "doujinshi",
            "language" to "chinese",
        )
        native.forEach { (namespace, name) ->
            assertEquals(
                "namespace=$namespace",
                DetailTagSearchQuery("$namespace:$name", name),
                detailTagSearchQuery(SiteKey.NHENTAI, " $namespace ", " $name "),
            )
        }
        assertEquals(
            DetailTagSearchQuery("x", "x"),
            detailTagSearchQuery(SiteKey.NHENTAI, null, "x"),
        )
        assertEquals(
            DetailTagSearchQuery("x", "x"),
            detailTagSearchQuery(SiteKey.NHENTAI, " ", "x"),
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

    @Test
    fun `blank name never produces a dangling namespace`() {
        for (site in listOf(SiteKey.HITOMI, SiteKey.NHENTAI, SiteKey.HTMANGA, SiteKey.JM, SiteKey.PICACG)) {
            assertEquals(
                "site=$site",
                DetailTagSearchQuery("", ""),
                detailTagSearchQuery(site, "artist", "   "),
            )
        }
    }
}
