package com.ehviewer.core.source.search

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * 换源重搜的查询映射（core 版，iOS 直接用）。
 *
 * 用例和 Android 的 `QueryMappingTest` 一一对应——那边按 SiteKey、这边按 SourceId，
 * 规则必须完全一致，所以断言也照抄；两边都改的时候要一起过。
 * 重点不在「能搜」，而在**什么时候必须说「不支持」而不是返回空列表**。
 */
class QueryMappingTest {

    private fun map(
        raw: String,
        target: ResearchSource,
        origin: ResearchSource = ResearchSource.HITOMI,
    ): MappedQuery = QueryMapping.map(raw, target, origin)

    // 1. E 站的命名空间 + 多词值必须带引号，否则被当成「female 只能搜标题」
    @Test
    fun ehQuotesMultiWordTagValue() {
        val result = map("female:sole female", ResearchSource.EH)
        assertEquals("female:\"sole female\"", result.text)
        assertEquals(true, result.canSearch)
        assertEquals(emptyList<String>(), result.notices)
    }

    // 2. E 站同样吃负词和语言过滤；单词值不用加引号
    @Test
    fun ehKeepsNegativeTermsAndLanguage() {
        assertEquals("big breasts -ahegao", map("big breasts -ahegao", ResearchSource.EH).text)
        assertEquals("language:chinese", map("language:chinese", ResearchSource.EH).text)
        assertEquals("artist:fei", map("artist:fei", ResearchSource.EH).text)
    }

    // 3. hitomi 也是原文直传，解析交给 core
    @Test
    fun hitomiPassesQueryThrough() {
        val result = map("artist:fei", ResearchSource.HITOMI, origin = ResearchSource.EH)
        assertEquals("artist:fei", result.text)
        assertEquals(true, result.canSearch)
    }

    // 4. nhentai 不支持的命名空间（female: 是 E/H 的语法）：降级成裸词，并明确提示
    @Test
    fun nhentaiDegradesNamespace() {
        val result = map("female:sole female", ResearchSource.NHENTAI)
        assertEquals("sole female", result.text)
        assertEquals(1, result.notices.size)
        assertTrue(result.notices.first().contains("female:"))
        assertTrue(result.notices.first().contains("sole female"))
        assertNull(result.unsupported)
    }

    // 5. 多个不支持的命名空间降级时各自给提示，但搜索词只拼一遍
    @Test
    fun nhentaiDegradesMultipleNamespaces() {
        val result = map("female:big series:fei", ResearchSource.NHENTAI)
        assertEquals("big fei", result.text)
        assertEquals(2, result.notices.size)
        assertTrue(result.notices.any { it.contains("female:") })
        assertTrue(result.notices.any { it.contains("series:") })
    }

    // 6. nhentai 搜索接口原生吃 language:（详情页 language 标签点击也走这条）
    @Test
    fun nhentaiAcceptsLanguageFilter() {
        val result = map("language:chinese", ResearchSource.NHENTAI)
        assertEquals("language:chinese", result.text)
        assertEquals(true, result.canSearch)
        assertNull(result.unsupported)
        assertEquals(emptyList<String>(), result.notices)
    }

    // 7. 语言和其他词混在一起时照常组合；不要把语言丢掉或判成不支持
    @Test
    fun nhentaiAcceptsLanguageWithOtherTerms() {
        val result = map("big breasts language:chinese", ResearchSource.NHENTAI)
        assertEquals("big breasts language:chinese", result.text)
        assertEquals(true, result.canSearch)
        assertNull(result.unsupported)
        assertEquals(emptyList<String>(), result.notices)
    }

    // 7b. nhentai 自己的命名空间保留，不拆成裸词也不误报不支持
    @Test
    fun nhentaiKeepsNativeNamespaces() {
        listOf(
            "tag:nakadashi",
            "artist:fei",
            "parody:touhou",
            "group:foo",
            "category:doujinshi",
        ).forEach { raw ->
            val result = map(raw, ResearchSource.NHENTAI)
            assertEquals(raw, result.text)
            assertNull(result.unsupported)
            assertEquals(emptyList<String>(), result.notices)
        }
        assertEquals(
            "character:hakurei reimu",
            map("character:hakurei reimu", ResearchSource.NHENTAI).text,
        )
    }

    // 8. nhentai 不支持 -排除
    @Test
    fun nhentaiRejectsNegativeTerms() {
        val result = map("big -ahegao", ResearchSource.NHENTAI)
        assertEquals(UnsupportedCode.NEGATIVE_TERM, result.unsupported?.code)
        assertTrue(result.unsupported?.detail.orEmpty().contains("ahegao"))
    }

    // 9. 纯数字是本源的 id，换到别的源要提示而不是拿 id 去搜
    @Test
    fun galleryIdIsUnsupportedOnOtherSource() {
        val result = map("4380650", ResearchSource.EH, origin = ResearchSource.HITOMI)
        assertEquals(UnsupportedCode.GALLERY_ID, result.unsupported?.code)
        assertTrue(result.unsupported?.message.orEmpty().contains("hitomi"))
    }

    // 10. 回到本源时编号仍是编号，交回原来的详情入口
    @Test
    fun galleryIdStaysOnSameSource() {
        val result = map("4380650", ResearchSource.HITOMI, origin = ResearchSource.HITOMI)
        assertEquals(4380650L, result.galleryId)
        assertEquals("4380650", result.text)
        assertEquals(true, result.canSearch)
    }

    // 11. 空查询
    @Test
    fun emptyQueryIsUnsupported() {
        assertEquals(UnsupportedCode.EMPTY_QUERY, map("   ", ResearchSource.EH).unsupported?.code)
    }

    // 12. 普通词四个源都直接搜，不产生任何提示
    @Test
    fun plainWordsNeedNoNotice() {
        ResearchSource.entries.forEach { source ->
            val result = map("big breasts", source, origin = source)
            assertEquals("big breasts", result.text)
            assertEquals(emptyList<String>(), result.notices)
            assertNull(result.unsupported)
        }
    }

    // 13. `_` 当空格：降级到 nhentai 时也要翻成空格
    @Test
    fun underscoreBecomesSpaceOnNhentai() {
        assertEquals("big breasts", map("big_breasts", ResearchSource.NHENTAI).text)
    }

    // 14. 只有命名空间没有值：不是合法语法，按普通词原文搜
    @Test
    fun namespaceWithoutValueIsPlainTerm() {
        val plain = map("female:", ResearchSource.NHENTAI)
        assertEquals("female:", plain.text)
    }

    // 15. 绅士漫画只有关键词搜索：命名空间降级成裸词并提示
    @Test
    fun htmangaDegradesNamespace() {
        val result = map("female:sole female", ResearchSource.HTMANGA, origin = ResearchSource.HITOMI)
        assertEquals("sole female", result.text)
        assertEquals(1, result.notices.size)
        assertTrue(result.notices.first().contains("绅士漫画"))
        assertTrue(result.notices.first().contains("sole female"))
        assertNull(result.unsupported)
    }

    // 16. 绅士漫画没有语言过滤和排除词，明说不支持而不是给空结果
    @Test
    fun htmangaRejectsLanguageAndNegative() {
        val language = map("language:chinese", ResearchSource.HTMANGA, origin = ResearchSource.HITOMI)
        assertEquals(UnsupportedCode.LANGUAGE_FILTER, language.unsupported?.code)

        val negative = map("big -ahegao", ResearchSource.HTMANGA, origin = ResearchSource.HITOMI)
        assertEquals(UnsupportedCode.NEGATIVE_TERM, negative.unsupported?.code)
    }

    // 17. 普通词直接搜
    @Test
    fun htmangaPlainWordsPassThrough() {
        val result = map("chinese", ResearchSource.HTMANGA, origin = ResearchSource.HITOMI)
        assertEquals("chinese", result.text)
        assertEquals(emptyList<String>(), result.notices)
    }

    // 18. 来源站不在这套映射里（禁漫）：纯数字按普通关键词搜，不误判成画廊编号
    @Test
    fun unknownOriginNumericIsKeywordNotGalleryId() {
        ResearchSource.entries.forEach { target ->
            val result = QueryMapping.map("4380650", target, origin = null)
            assertEquals("4380650", result.text)
            assertNull(result.galleryId)
            assertNull(result.unsupported)
            assertTrue(result.canSearch)
            assertEquals(emptyList<String>(), result.notices)
        }
    }

    // 哔咔（picacg）：只有关键词搜索。
    // 15. 普通词直传，不降级也不提示
    @Test
    fun picacgPassesPlainKeywordThrough() {
        val result = map("巨乳", ResearchSource.PICACG)
        assertEquals("巨乳", result.text)
        assertEquals(true, result.canSearch)
        assertEquals(emptyList<String>(), result.notices)
    }

    // 16. 命名空间降级成裸词，并且明示「降级了、实际搜的是什么」
    @Test
    fun picacgDegradesNamespaceWithNotice() {
        val result = map("female:巨乳", ResearchSource.PICACG)
        assertEquals("巨乳", result.text)
        assertEquals(true, result.canSearch)
        assertEquals(1, result.notices.size)
        assertTrue(result.notices[0].contains("哔咔不支持 female: 语法"), result.notices[0])
        assertTrue(result.notices[0].contains("巨乳"), result.notices[0])
    }

    // 17. language: 判不支持——不许发请求拿空列表冒充「没找到」
    @Test
    fun picacgRejectsLanguageFilter() {
        val result = map("language:chinese", ResearchSource.PICACG)
        assertEquals(false, result.canSearch)
        assertEquals(UnsupportedCode.LANGUAGE_FILTER, result.unsupported?.code)
        assertTrue(result.unsupported!!.message.contains("哔咔没有 language: 过滤"), result.unsupported!!.message)
    }

    // 18. -排除 判不支持
    @Test
    fun picacgRejectsNegativeTerm() {
        val result = map("巨乳 -ahegao", ResearchSource.PICACG)
        assertEquals(false, result.canSearch)
        assertEquals(UnsupportedCode.NEGATIVE_TERM, result.unsupported?.code)
        assertTrue(result.unsupported!!.message.contains("哔咔不支持 -排除"), result.unsupported!!.message)
    }

    // 19. 从别的源换过来时，纯数字编号只在原站有效
    @Test
    fun picacgRejectsGalleryIdFromOtherSource() {
        val result = QueryMapping.map("1234567", ResearchSource.PICACG, ResearchSource.EH)
        assertNull(result.galleryId)
        assertEquals(UnsupportedCode.GALLERY_ID, result.unsupported?.code)
    }

    // E-Hentai 标签（带引号和结尾 $）换到 nhentai 保留原生命名空间；换到关键词源则降级并提示
    @Test
    fun eTagValueIsCleanedForKeywordSources() {
        val raw = "parody:\"blue archive$\""
        val nhentai = map(raw, ResearchSource.NHENTAI, origin = ResearchSource.EH)
        assertEquals("parody:blue archive", nhentai.text)
        assertNull(nhentai.unsupported)
        assertEquals(emptyList<String>(), nhentai.notices)

        listOf(ResearchSource.HTMANGA, ResearchSource.PICACG).forEach { target ->
            val result = map(raw, target, origin = ResearchSource.EH)
            assertEquals("blue archive", result.text)
            assertNull(result.unsupported)
            assertEquals(1, result.notices.size)
            assertTrue(result.notices.first().contains("parody:"))
            assertTrue(result.notices.first().contains("blue archive"))
        }
        assertEquals("parody:blue archive", map("parody:blue archive$", ResearchSource.NHENTAI, origin = ResearchSource.EH).text)
        assertEquals("tag:blue archive", map("tag:\"blue archive$\"", ResearchSource.NHENTAI, origin = ResearchSource.EH).text)
        assertEquals("artist:blue archive", map("artist:\"blue archive$\"", ResearchSource.NHENTAI, origin = ResearchSource.EH).text)
        assertEquals("blue archive", map("tag:\"blue archive$\"", ResearchSource.HTMANGA, origin = ResearchSource.EH).text)
        assertEquals("blue archive", map("artist:\"blue archive$\"", ResearchSource.PICACG, origin = ResearchSource.EH).text)
    }

    // E 站目标保留精确标签语法；hitomi 支持的命名空间保留并清值，不支持的降级关键词
    @Test
    fun eTagKeepsExactSyntaxOnEhAndUsesHitomiNamespaces() {
        val raw = "parody:\"blue archive$\""
        val eh = map(raw, ResearchSource.EH, origin = ResearchSource.EH)
        assertEquals(raw, eh.text)
        assertNull(eh.unsupported)
        assertEquals(emptyList<String>(), eh.notices)

        val hitomi = map(raw, ResearchSource.HITOMI, origin = ResearchSource.EH)
        assertEquals("parody:blue archive", hitomi.text)
        assertNull(hitomi.unsupported)
        assertEquals(emptyList<String>(), hitomi.notices)

        val hitomiPlain = map("cosplayer:\"blue archive$\"", ResearchSource.HITOMI, origin = ResearchSource.EH)
        assertEquals("blue archive", hitomiPlain.text)
        assertEquals(1, hitomiPlain.notices.size)
        assertTrue(hitomiPlain.notices.first().contains("cosplayer:"))
        assertEquals(
            "cosplayer:\"blue archive$\"",
            map("cosplayer:\"blue archive$\"", ResearchSource.EH, origin = ResearchSource.EH).text,
        )
    }

    // hitomi 详情原生标签（female:/tag:/artist:/多词值）换到五个目标的矩阵
    @Test
    fun hitomiSourceTagMatrixAcrossTargets() {
        val origin = ResearchSource.HITOMI
        data class Case(
            val raw: String,
            val eh: String,
            val nhentai: String,
            val nhentaiDegraded: Boolean,
            val hitomi: String,
            val keyword: String,
        )
        listOf(
            Case("female:nakadashi", "female:nakadashi", "nakadashi", true, "female:nakadashi", "nakadashi"),
            Case("tag:nakadashi", "tag:nakadashi", "tag:nakadashi", false, "tag:nakadashi", "nakadashi"),
            Case("artist:fei", "artist:fei", "artist:fei", false, "artist:fei", "fei"),
            Case(
                "female:big breasts",
                "female:\"big breasts\"",
                "big breasts",
                true,
                "female:big breasts",
                "big breasts",
            ),
        ).forEach { c ->
            val eh = map(c.raw, ResearchSource.EH, origin)
            assertEquals(c.eh, eh.text, c.raw)
            assertNull(eh.unsupported, c.raw)
            assertEquals(emptyList<String>(), eh.notices, c.raw)

            val nhentai = map(c.raw, ResearchSource.NHENTAI, origin)
            assertEquals(c.nhentai, nhentai.text, c.raw)
            assertNull(nhentai.unsupported, c.raw)
            assertEquals(if (c.nhentaiDegraded) 1 else 0, nhentai.notices.size, c.raw)

            val hitomi = map(c.raw, ResearchSource.HITOMI, origin)
            assertEquals(c.hitomi, hitomi.text, c.raw)
            assertNull(hitomi.unsupported, c.raw)
            assertEquals(emptyList<String>(), hitomi.notices, c.raw)

            listOf(ResearchSource.HTMANGA, ResearchSource.PICACG).forEach { target ->
                val degraded = map(c.raw, target, origin)
                assertEquals(c.keyword, degraded.text, "${c.raw} -> $target")
                assertNull(degraded.unsupported, "${c.raw} -> $target")
                assertEquals(1, degraded.notices.size, "${c.raw} -> $target")
            }
        }
    }

    // nhentai 详情原生标签（tag/artist/parody/character/group/category/language）换到五个目标的矩阵
    @Test
    fun nhentaiSourceTagMatrixAcrossTargets() {
        val origin = ResearchSource.NHENTAI
        data class Case(
            val raw: String,
            val nhentai: String,
            val eh: String,
            val hitomi: String,
            val hitomiDegraded: Boolean,
            val keyword: String,
            val languageUnsupported: Boolean = false,
        )
        listOf(
            Case("tag:nakadashi", "tag:nakadashi", "tag:nakadashi", "tag:nakadashi", false, "nakadashi"),
            Case("artist:fei", "artist:fei", "artist:fei", "artist:fei", false, "fei"),
            Case("parody:touhou", "parody:touhou", "parody:touhou", "parody:touhou", false, "touhou"),
            Case(
                "character:hakurei reimu",
                "character:hakurei reimu",
                "character:\"hakurei reimu\"",
                "character:hakurei reimu",
                false,
                "hakurei reimu",
            ),
            Case("group:foo", "group:foo", "group:foo", "group:foo", false, "foo"),
            Case("category:doujinshi", "category:doujinshi", "category:doujinshi", "doujinshi", true, "doujinshi"),
            Case("language:chinese", "language:chinese", "language:chinese", "language:chinese", false, "", true),
        ).forEach { c ->
            val nhentai = map(c.raw, ResearchSource.NHENTAI, origin)
            assertEquals(c.nhentai, nhentai.text, c.raw)
            assertNull(nhentai.unsupported, c.raw)
            assertEquals(emptyList<String>(), nhentai.notices, c.raw)

            val eh = map(c.raw, ResearchSource.EH, origin)
            assertEquals(c.eh, eh.text, c.raw)
            assertNull(eh.unsupported, c.raw)
            assertEquals(emptyList<String>(), eh.notices, c.raw)

            val hitomi = map(c.raw, ResearchSource.HITOMI, origin)
            assertEquals(c.hitomi, hitomi.text, c.raw)
            assertNull(hitomi.unsupported, c.raw)
            assertEquals(if (c.hitomiDegraded) 1 else 0, hitomi.notices.size, c.raw)

            listOf(ResearchSource.HTMANGA, ResearchSource.PICACG).forEach { target ->
                val degraded = map(c.raw, target, origin)
                if (c.languageUnsupported) {
                    assertEquals(UnsupportedCode.LANGUAGE_FILTER, degraded.unsupported?.code, "${c.raw} -> $target")
                } else {
                    assertEquals(c.keyword, degraded.text, "${c.raw} -> $target")
                    assertNull(degraded.unsupported, "${c.raw} -> $target")
                    assertEquals(1, degraded.notices.size, "${c.raw} -> $target")
                }
            }
        }
    }

    // 禁漫/绅士漫画/哔咔的普通标签文字（含中文、纯数字）在来源未知时都按关键词搜
    @Test
    fun plainKeywordsFromUnknownOriginSearchAllTargetsAsKeywords() {
        listOf("nakadashi", "中文标签", "1234567").forEach { raw ->
            ResearchSource.entries.forEach { target ->
                val result = QueryMapping.map(raw, target, origin = null)
                assertEquals(raw, result.text, "$raw -> $target")
                assertNull(result.galleryId, "$raw -> $target")
                assertNull(result.unsupported, "$raw -> $target")
                assertTrue(result.canSearch, "$raw -> $target")
                assertEquals(emptyList<String>(), result.notices, "$raw -> $target")
            }
        }
    }
}
