package com.hippo.ehviewer.ui.screen.category

import com.ehviewer.core.model.SiteKey
import com.ehviewer.core.source.htmanga.HtmangaEndpoints
import com.ehviewer.core.source.search.QueryMapping
import com.ehviewer.core.source.search.ResearchSource
import com.hippo.ehviewer.nhentai.NhentaiApi
import kotlin.random.Random
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 分类页数据入口（六源统一）：只测纯逻辑部分（分组构建/目标参数/静态表），不联网。
 *
 * 判据对齐 2026-12-16 实测（docs/CATEGORY-SOURCES.md）：
 * 禁漫分类参数与关键词都有效、绅士漫画只留有效分类 id、E 站标签加引号与中文名、nhentai 热门标签排序。
 */
class CategoryCatalogTest {

    // ---------- E 站 ----------

    @Test
    fun ehLanguageGroupUsesLanguageTagSearch() {
        val group = ehLanguageGroup()
        val chinese = group.tags.single { it.label == "中文" }
        val japanese = group.tags.single { it.label == "日文" }

        assertEquals(CategoryTarget.Search(SiteKey.EH, "language:chinese"), chinese.target)
        assertEquals(CategoryTarget.Search(SiteKey.EH, "language:japanese"), japanese.target)
    }

    @Test
    fun ehTagQueryQuotesTagsWithSpaces() {
        assertEquals("female:\"big breasts\"", ehTagQuery("female", "big breasts"))
        assertEquals("male:lolicon", ehTagQuery("male", "lolicon"))
        assertEquals("parody:\"original work\"", ehTagQuery("parody", "original work"))
    }

    @Test
    fun ehTagGroupsTranslateLabelAndKeepOriginalInSearchQuery() {
        val snapshot = mapOf(
            "female" to mapOf("big breasts" to "巨乳", "lolicon" to " "),
            "male" to mapOf("lolicon" to "萝莉控"),
        )

        val groups = ehTagGroups(snapshot, random = Random(1), perGroup = 20)

        assertEquals(listOf("男性", "女性"), groups.map { it.title })
        val bigBreasts = groups[1].tags.single { it.label == "巨乳" }
        assertEquals(CategoryTarget.Search(SiteKey.EH, "female:\"big breasts\""), bigBreasts.target)
        // 没有中文名就回退显示原标签，别显示空串
        val untranslated = groups[1].tags.single { it.label == "lolicon" }
        assertEquals(CategoryTarget.Search(SiteKey.EH, "female:lolicon"), untranslated.target)
    }

    @Test
    fun ehTagGroupsSampleCapAndIgnoreUnknownNamespaces() {
        val many = (1..50).associate { "tag $it" to "标签$it" }
        val snapshot = mapOf(
            "female" to many,
            "language" to mapOf("chinese" to "中文"), // 不在分类分组里
            "artist" to emptyMap<String, String>(),
        )

        val groups = ehTagGroups(snapshot, random = Random(7), perGroup = 20)

        assertEquals(listOf("女性"), groups.map { it.title })
        assertEquals(20, groups[0].tags.size)
        assertEquals(20, groups[0].tags.map { it.target }.toSet().size)
    }

    // ---------- nhentai ----------

    private fun nhTag(id: Long, name: String, count: Long, type: String = "tag") = NhentaiApi.Tag(id = id, type = type, name = name, count = count)

    @Test
    fun nhentaiTagGroupsSortByCountAndDropNonTags() {
        val tags = listOf(
            nhTag(2, "big breasts", 200),
            nhTag(3, "language", 999, type = "language"),
            nhTag(1, "sole female", 100),
            nhTag(4, "empty id", 500, type = "tag").copy(id = 0),
            nhTag(5, "", 800),
        )

        val groups = nhentaiTagGroups(tags, limit = 2)

        assertEquals(listOf("语言", "热门标签"), groups.map { it.title })
        assertEquals(
            listOf(
                CategoryTarget.NhentaiTag(2, "big breasts"),
                CategoryTarget.NhentaiTag(1, "sole female"),
            ),
            groups[1].tags.map { it.target },
        )
        // 语言走 nhentai 列表页自己的搜索（带 initialQuery），不走换源搜索映射
        assertEquals(
            CategoryTarget.NhentaiQuery("language:chinese"),
            groups[0].tags.single { it.label == "中文" }.target,
        )
    }

    @Test
    fun nhentaiTagGroupsWithoutTagsStillGivesLanguages() {
        val groups = nhentaiTagGroups(emptyList())

        assertEquals(listOf("语言"), groups.map { it.title })
        assertEquals(3, groups[0].tags.size)
    }

    @Test
    fun ehSearchQueriesSurviveQueryMappingButNhentaiLanguageDoesNot() {
        // E 站标签/语言走 Search(target=EH) → SourceResearchScreen；换源映射必须原样放过
        val ehTag = QueryMapping.map(ehTagQuery("female", "big breasts"), ResearchSource.EH, ResearchSource.EH)
        assertTrue(ehTag.canSearch)
        assertEquals("female:\"big breasts\"", ehTag.text)
        val ehLang = QueryMapping.map("language:chinese", ResearchSource.EH, ResearchSource.EH)
        assertEquals("language:chinese", ehLang.text)

        // nhentai 的 language: 被旧换源映射判成不支持（core 的口径，本次不动 core），
        // 所以 nhentai 语言标签必须走 NhentaiQuery → 列表页自己的搜索
        val nhLang = QueryMapping.map("language:chinese", ResearchSource.NHENTAI, ResearchSource.NHENTAI)
        assertFalse("core 换源映射仍拒绝 nhentai language:，若哪天支持了这里可以改回 Search", nhLang.canSearch)
    }

    // ---------- 禁漫 ----------

    @Test
    fun jmCategoryGroupsUseProbedCodesAndKeywords() {
        val groups = jmCategoryGroups()

        assertEquals(listOf("成人A漫", "主題A漫", "角色扮演", "特殊PLAY", "其它"), groups.map { it.title })
        val adult = groups[0].tags
        // 2026-12-16 实测有效的分类参数（含 Pica 的 meiman / another_cosplay / 禁漫漢化組）
        assertEquals(
            CategoryTarget.JmList(category = "doujin"),
            adult.single { it.label == "同人" }.target,
        )
        assertEquals(CategoryTarget.JmList(category = "meiman"), adult.single { it.label == "美漫" }.target)
        assertEquals(
            CategoryTarget.JmList(category = "another_cosplay"),
            adult.single { it.label == "Cosplay" }.target,
        )
        assertEquals(
            CategoryTarget.JmList(category = "禁漫漢化組"),
            adult.single { it.label == "禁漫漢化組" }.target,
        )
        // 搜索类分组：目标是关键词搜索，不混进 category
        val theme = groups[1].tags
        assertEquals(CategoryTarget.JmList(query = "純愛"), theme.single { it.label == "純愛" }.target)
        assertTrue("同组内去重（Pica 原表 純愛 写了两次）", theme.count { it.label == "純愛" } == 1)
        assertTrue("每个标签都要有去处", groups.flatMap { it.tags }.all { it.target is CategoryTarget.JmList })
    }

    // ---------- 哔咔 ----------

    @Test
    fun picacgFallbackHas40DistinctCategories() {
        assertEquals(40, PICACG_FALLBACK_CATEGORIES.size)
        assertEquals(40, PICACG_FALLBACK_CATEGORIES.toSet().size)

        val groups = picacgGroups(listOf(" 大家都在看 ", "大家都在看", "", "NTR"))
        assertEquals(1, groups.size)
        assertEquals(listOf("大家都在看", "NTR"), groups[0].tags.map { it.label })
        assertEquals(CategoryTarget.PicacgCategory("NTR"), groups[0].tags[1].target)
    }

    // ---------- 绅士漫画 ----------

    @Test
    fun htmangaGroupsOnlyReferenceExistingCategories() {
        val knownIds = HtmangaEndpoints.categories.map { it.id }.toSet()
        assertEquals(
            "父类 5/6/7 必须进分类表（HtmangaSource.categoryId 按这张表校验）",
            true,
            knownIds.containsAll(setOf(5, 6, 7)),
        )
        val used = HTMANGA_CATEGORY_GROUPS.flatMap { g -> g.tags.map { (it.target as CategoryTarget.HtmangaCategory).categoryId } }
        assertTrue("所有分类 id 都能被 HtmangaEndpoints 认出来，实际差的=${used - knownIds}", knownIds.containsAll(used))
        // Pica 的韩漫分类在站点已 404（2026-12-16 实测），不列
        assertFalse(used.any { it in setOf(19, 20, 21) })
        assertEquals(listOf("同人誌", "單行本", "雜誌&短篇", "其他"), HTMANGA_CATEGORY_GROUPS.map { it.title })
    }

    // ---------- 统一入口 ----------

    @Test
    fun hitomiAndHtmangaAndJmLoadThroughUnifiedEntry() = runBlocking {
        val hitomi = CategoryCatalogLoader.load(SiteKey.HITOMI)
        assertTrue(hitomi.groups.isEmpty())
        assertNotNull("hitomi 没有标签目录，要带说明别让 UI 空着", hitomi.note)

        val htmanga = CategoryCatalogLoader.load(SiteKey.HTMANGA)
        assertEquals(4, htmanga.groups.size)

        val jm = CategoryCatalogLoader.load(SiteKey.JM)
        assertEquals(5, jm.groups.size)

        val unknown = CategoryCatalogLoader.load("nope")
        assertTrue(unknown.groups.isEmpty())
        assertNotNull(unknown.note)
    }
}
