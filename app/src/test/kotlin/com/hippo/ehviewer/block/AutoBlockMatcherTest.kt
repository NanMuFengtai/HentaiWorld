package com.hippo.ehviewer.block

import com.ehviewer.core.source.SourceTag
import com.hippo.ehviewer.jm.JmApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoBlockMatcherTest {

    @Test
    fun titleMatchIsCaseSensitiveLiteralSubstring() {
        val rule = AutoBlockRule("abc", matchTitle = true, matchTag = false)
        assertTrue(AutoBlockMatcher.matches(rule, "xxabcxx", emptyList()))
        assertFalse(AutoBlockMatcher.matches(rule, "xxABCxx", emptyList()))
        assertFalse(AutoBlockMatcher.matches(rule, "ab", emptyList()))
        // 正则元字符按字面处理，不是模式
        val literal = AutoBlockRule("a.c", matchTitle = true, matchTag = false)
        assertTrue(AutoBlockMatcher.matches(literal, "xxa.cxx", emptyList()))
        assertFalse(AutoBlockMatcher.matches(literal, "xxabcxx", emptyList()))
    }

    @Test
    fun tagMatchIsExactWithOptionalNamespace() {
        val bare = AutoBlockRule("ai", matchTitle = false, matchTag = true)
        assertTrue(AutoBlockMatcher.matches(bare, "", listOf("female:ai")))
        assertTrue(AutoBlockMatcher.matches(bare, "", listOf("ai")))
        assertFalse(AutoBlockMatcher.matches(bare, "", listOf("female:ai2")))
        assertFalse(AutoBlockMatcher.matches(bare, "", listOf("ai:extra")))
        assertFalse(AutoBlockMatcher.matches(bare, "", listOf("female:AI")))

        val namespaced = AutoBlockRule("female:ai", matchTitle = false, matchTag = true)
        assertTrue(AutoBlockMatcher.matches(namespaced, "", listOf("female:ai")))
        assertFalse(AutoBlockMatcher.matches(namespaced, "", listOf("male:ai")))
        assertFalse(AutoBlockMatcher.matches(namespaced, "", listOf("ai")))
        assertFalse(AutoBlockMatcher.matches(namespaced, "", listOf("female:ai:extra")))
        assertFalse(AutoBlockMatcher.matches(namespaced, "", listOf("female:AI")))
    }

    @Test
    fun bothFlagsUseOrSemantics() {
        val rule = AutoBlockRule("secret", matchTitle = true, matchTag = true)
        assertTrue(AutoBlockMatcher.matches(rule, "my secret file", emptyList()))
        assertTrue(AutoBlockMatcher.matches(rule, "unrelated", listOf("tag:secret")))
        assertFalse(AutoBlockMatcher.matches(rule, "unrelated", listOf("tag:other")))
        assertFalse(AutoBlockMatcher.matches(rule, "", emptyList()))
    }

    @Test
    fun blankAndDisabledRulesNeverMatch() {
        assertFalse(AutoBlockMatcher.matches(AutoBlockRule("", true, true), "anything", listOf("x")))
        assertFalse(AutoBlockMatcher.matches(AutoBlockRule("   ", true, true), "anything", listOf("x")))
        assertFalse(AutoBlockMatcher.matches(AutoBlockRule("abc", false, false), "abc", listOf("abc")))
        assertFalse(AutoBlockMatcher.matchesAny(emptyList(), "abc", listOf("abc")))
    }

    @Test
    fun tagStringsUseNamespacePrefixOrBareName() {
        assertEquals(
            listOf("female:ai", "ai", "tag:big breasts", "female:"),
            AutoBlockMatcher.tagStrings(
                listOf(
                    SourceTag("female", "ai"),
                    SourceTag("", "ai"),
                    SourceTag("tag", "big breasts"),
                    SourceTag("female", ""),
                ),
            ),
        )
    }

    @Test
    fun filterHelperPreservesOrderAndHandlesTitleOnlySources() {
        data class Item(val title: String, val tags: List<String>)
        val items = listOf(
            Item("safe one", emptyList()),
            Item("blocked title", emptyList()),
            Item("has tag", listOf("female:ai")),
            Item("safe two", emptyList()),
        )
        val rules = listOf(
            AutoBlockRule("blocked", matchTitle = true, matchTag = false),
            AutoBlockRule("female:ai", matchTitle = false, matchTag = true),
        )
        val visible = filterAutoBlocked(items, rules, { it.title }, { it.tags })
        assertEquals(listOf("safe one", "safe two"), visible.map { it.title })
        assertSame(items, filterAutoBlocked(items, emptyList(), { it.title }, { it.tags }))

        // nhentai / JM / 绅士漫画列表无标签：只勾标签的规则不应误伤；标题规则照常命中。
        val albums = listOf(
            JmApi.AlbumItem(id = "1", name = "blocked album"),
            JmApi.AlbumItem(id = "2", name = "safe album"),
        )
        val tagOnly = listOf(AutoBlockRule("blocked", matchTitle = false, matchTag = true))
        val titleRule = listOf(AutoBlockRule("blocked", matchTitle = true, matchTag = false))
        assertEquals(2, filterAutoBlocked(albums, tagOnly, { it.name }, { emptyList() }).size)
        assertEquals(listOf("2"), filterAutoBlocked(albums, titleRule, { it.name }, { emptyList() }).map { it.id })
    }
}
