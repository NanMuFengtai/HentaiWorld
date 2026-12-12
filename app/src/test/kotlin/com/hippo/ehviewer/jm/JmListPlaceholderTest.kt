package com.hippo.ehviewer.jm

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 禁漫列表的占位条目过滤（12-12 用户截图：列表里一排「zq」+ 占位图，点进去是 JM0 / 0 页）。
 *
 * 实测到的占位条目：id 有效（如 1497970）、name 是短串、`image` 与 `author` 都是空串。
 * 看着像真实作品但也可能名字就叫 zq 的，所以判据只看 image+author 同时为空，再叠加 id 有效。
 */
class JmListPlaceholderTest {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        explicitNulls = false
        coerceInputValues = true
    }

    private fun parse(text: String): JmApi.Page = json.decodeFromString<JmApi.Page>(text)

    private fun JmApi.Page.clean(): JmApi.Page = JmApi.run { withoutPlaceholders() }

    @Test
    fun `id 为 0 的占位被丢掉，顺序不变`() {
        val page = parse(
            """{"total":3,"content":[
                {"id":"123","name":"正常一","image":"a.jpg","author":"作者一"},
                {"id":"0","name":"zq","image":"","author":""},
                {"id":"456","name":"正常二","image":"b.jpg","author":"作者二"}]}""",
        )
        val cleaned = page.clean()
        assertEquals(listOf(123L, 456L), cleaned.content.map { it.albumId })
        assertEquals("正常一", cleaned.content.first().name)
    }

    @Test
    fun `id 有效但封面和作者都空的占位条目也丢掉`() {
        // 12-12 实测：id=1497970、name=zq、image=""、author=""，点进去是「JM0 / 0 页」
        val page = parse(
            """{"total":3,"content":[
                {"id":"1497970","name":"zq","image":"","author":""},
                {"id":"1497969","name":"zq","image":"","author":""},
                {"id":"1136963","name":"正常","image":"cover.jpg","author":"作者"}]}""",
        )
        assertEquals(listOf(1136963L), page.clean().content.map { it.albumId })
    }

    @Test
    fun `只有封面为空或只有作者为空时不丢`() {
        val page = parse(
            """{"total":2,"content":[
                {"id":"11","name":"无封面但有作者","image":"","author":"某人"},
                {"id":"12","name":"有封面没作者","image":"c.jpg","author":""}]}""",
        )
        assertEquals(listOf(11L, 12L), page.clean().content.map { it.albumId })
    }

    @Test
    fun `id 缺失或空串同样算占位`() {
        val page = parse(
            """{"total":3,"content":[
                {"name":"没 id","image":"c.jpg","author":"x"},
                {"id":"","name":"空 id","image":"c.jpg","author":"x"},
                {"id":"789","name":"正常","image":"c.jpg","author":"x"}]}""",
        )
        assertEquals(listOf(789L), page.clean().content.map { it.albumId })
    }

    @Test
    fun `一整页都是占位时给空列表，不抛也不崩`() {
        val page = parse(
            """{"total":2,"content":[
                {"id":"0","name":"zq","image":"","author":""},
                {"id":"0","name":"zq","image":"","author":""}]}""",
        )
        val cleaned = page.clean()
        assertTrue(cleaned.content.isEmpty())
    }

    @Test
    fun `没有占位时原样返回，total 与 search_query 都不动`() {
        val page = parse(
            """{"search_query":"love","total":42,"content":[
                {"id":"9","name":"x","image":"c.jpg","author":"y"}]}""",
        )
        val cleaned = page.clean()
        assertEquals(42, cleaned.total)
        assertEquals("love", cleaned.search_query)
        assertEquals(1, cleaned.content.size)
    }
}
