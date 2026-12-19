package com.hippo.ehviewer.jm

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 禁漫编号识别的口径（用户 12-17 录屏：搜 1363528 全源/禁漫单源都搜不到，
 * 但 JM1363528 确实存在）。
 */
class JmSearchCodeTest {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        explicitNulls = false
        coerceInputValues = true
    }

    @Test
    fun `1363528 解析成不带前缀的禁漫编号`() {
        val hit = JmSearchCode.parse("1363528")
        assertEquals(JmCodeHit(1363528L, explicit = false), hit)
    }

    @Test
    fun `jm 前缀大小写空格和前导零都认`() {
        listOf("jm1363528", "JM1363528", "Jm 1363528", "jm 001363528", "  jm1363528  ").forEach { text ->
            val hit = JmSearchCode.parse(text)
            assertEquals("input=$text", JmCodeHit(1363528L, explicit = true), hit)
        }
    }

    @Test
    fun `不是编号的词返回 null`() {
        listOf("", "   ", "jm", "JM", "青梅", "jm青梅", "1363528a", "1363528 青梅", "13635281234", "-1", "0").forEach { text ->
            assertNull("input=$text", JmSearchCode.parse(text))
        }
    }

    @Test
    fun `全源禁漫分段只对五位以上纯数字或 jm 前缀按编号查专辑`() {
        assertEquals(1363528L, JmSearchCode.albumIdForUnifiedSearch("1363528"))
        assertEquals(1363528L, JmSearchCode.albumIdForUnifiedSearch("JM1363528"))
        assertEquals(1363528L, JmSearchCode.albumIdForUnifiedSearch("jm 001363528"))
        assertEquals(1363528L, JmSearchCode.albumIdForUnifiedSearch("0001363528"))
        assertEquals(1363528L, JmSearchCode.albumIdForUnifiedSearch("jm0001363528"))
        assertEquals(1363528L, JmSearchCode.albumIdForUnifiedSearch("0000000001363528"))
        // 年份、短数字、普通关键词、十位数字都不当编号（避免把正常关键词搜索带偏）
        assertNull(JmSearchCode.albumIdForUnifiedSearch("2026"))
        assertNull(JmSearchCode.albumIdForUnifiedSearch("1234"))
        assertNull(JmSearchCode.albumIdForUnifiedSearch("青梅"))
        assertNull(JmSearchCode.albumIdForUnifiedSearch("1234567890"))
        assertNull(JmSearchCode.albumIdForUnifiedSearch("0001234567890"))
        assertNull(JmSearchCode.albumIdForUnifiedSearch("00000"))
        assertNull(JmSearchCode.albumIdForUnifiedSearch("00001234"))
    }

    @Test
    fun `详情专辑能压成带标题作者和封面的列表卡片`() {
        val album = json.decodeFromString<JmApi.Album>(
            """{"id":"1363528","name":"眼中青梅，忽已亭亭","author":["米蔵","某组"],"images":["a.jpg","b.jpg"],"total_photos":319,"tags":["纯爱"],"series":[]}""",
        )
        val item = album.toAlbumItem()
        assertEquals(1363528L, item.albumId)
        assertEquals("眼中青梅，忽已亭亭", item.name)
        assertEquals("米蔵 / 某组", item.author)
        assertEquals("a.jpg", item.image)
        assertEquals(319, album.pageCount)
        assertFalse(JmApi.run { item.isPlaceholder() })
    }

    @Test
    fun `详情接口返回空对象时不当作有效卡片`() {
        val album = json.decodeFromString<JmApi.Album>("{}")
        val item = album.toAlbumItem()
        assertEquals(0L, item.albumId)
        assertTrue(item.name.isEmpty())
        assertTrue(item.image.isEmpty())
        assertTrue(JmApi.run { item.isPlaceholder() })
    }
}
