package com.hippo.ehviewer.ui.screen.research

import com.ehviewer.core.model.SiteKey
import com.ehviewer.core.source.search.QueryMapping
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Android 侧只剩薄包装（[ResearchSource.siteKey] / [researchSourceOfSiteKey]），
 * 规则本体在 core 的 [QueryMapping]，由 core 的 QueryMappingTest 覆盖。
 *
 * 这里只钉两件事：站点键和枚举的对应关系没漂，以及页面调用点确实拿到了 core 的规则。
 */
internal class ResearchSourcesTest {

    @Test
    fun siteKeyMatchesSiteKeyConstants() {
        assertEquals(SiteKey.EH, ResearchSource.EH.siteKey)
        assertEquals(SiteKey.NHENTAI, ResearchSource.NHENTAI.siteKey)
        assertEquals(SiteKey.HITOMI, ResearchSource.HITOMI.siteKey)
        assertEquals(SiteKey.HTMANGA, ResearchSource.HTMANGA.siteKey)
        assertEquals(SiteKey.PICACG, ResearchSource.PICACG.siteKey)
        assertEquals(ResearchSource.entries.size, ResearchSource.entries.map { it.siteKey }.toSet().size)
    }

    @Test
    fun siteKeyRoundTripsAndUnknownSiteIsNull() {
        for (source in ResearchSource.entries) {
            assertEquals(source, researchSourceOfSiteKey(source.siteKey))
        }
        // 禁漫等不在换源枚举里的站点：保留「来源未知」语义，让纯数字按关键词走
        assertNull(researchSourceOfSiteKey(SiteKey.JM))
        assertNull(researchSourceOfSiteKey("unknown"))
    }

    @Test
    fun mappingIsCoreRules() {
        // E 站：多词命名空间值要加引号（core 的规则，app 不许再实现一遍）
        assertEquals(
            "female:\"sole female\"",
            QueryMapping.map("female:sole female", ResearchSource.EH, ResearchSource.HITOMI).text,
        )

        // 绅士漫画：命名空间降级成关键词并给提示
        val htmanga = QueryMapping.map("female:巨乳", ResearchSource.HTMANGA, ResearchSource.EH)
        assertEquals("巨乳", htmanga.text)
        assertEquals(1, htmanga.notices.size)

        // nhentai 搜索接口原生吃 language:，保留；绅士漫画没有语言过滤：判不支持
        val nhentaiLang = QueryMapping.map("language:chinese", ResearchSource.NHENTAI, ResearchSource.EH)
        assertEquals("language:chinese", nhentaiLang.text)
        assertNull(nhentaiLang.unsupported)
        assertEquals(
            UnsupportedCode.LANGUAGE_FILTER,
            QueryMapping.map("language:chinese", ResearchSource.HTMANGA, ResearchSource.EH).unsupported?.code,
        )

        // 哔咔：命名空间降级 + 语言过滤不支持（第五个 chip）
        val picacg = QueryMapping.map("female:巨乳", ResearchSource.PICACG, ResearchSource.EH)
        assertEquals("巨乳", picacg.text)
        assertEquals(1, picacg.notices.size)
        assertEquals("哔咔", ResearchSource.PICACG.displayName)
        assertEquals(
            UnsupportedCode.LANGUAGE_FILTER,
            QueryMapping.map("language:chinese", ResearchSource.PICACG, ResearchSource.EH).unsupported?.code,
        )

        // 编号换源：不支持，且文案里点名来源站
        val byId = QueryMapping.map("1234567", ResearchSource.HITOMI, ResearchSource.EH)
        assertNull(byId.galleryId)
        assertNotNull(byId.unsupported)

        // 来源未知（禁漫路线回落）：纯数字不被当画廊编号，五个源都按关键词搜
        val fromJm = QueryMapping.map("1234567", ResearchSource.HITOMI, origin = null)
        assertEquals("1234567", fromJm.text)
        assertNull(fromJm.galleryId)
        assertNull(fromJm.unsupported)
    }
}
