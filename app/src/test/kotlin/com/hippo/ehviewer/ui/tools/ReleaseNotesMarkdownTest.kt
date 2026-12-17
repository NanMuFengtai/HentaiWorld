package com.hippo.ehviewer.ui.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseNotesMarkdownTest {

    private val sample = """
## HentaiWorld 1.0.242（10242）

### 本次改动

- **绅士漫画：解析不到图片修复**
  - 图片文件名规则放宽：支持 `220260731_001.jpg`、`01_1.webp`、`h001.jpg` 等形态。
  - 合集本按章节读取 `photos-item-aid-<章节>.html` 的图片清单。
- **禁漫编号搜索与搜索栏修复**
- 包含 1.0.236 的全部内容

### 安装

直接覆盖安装即可。

- 通用包：`HentaiWorld-1.0.242-10242.apk`
- sha256：`046e21fa`
    """.trimIndent()

    private fun MarkdownBlock.plainText(): String = when (this) {
        is MarkdownBlock.Heading -> text.text
        is MarkdownBlock.ListItem -> text.text
        is MarkdownBlock.Paragraph -> text.text
    }

    @Test
    fun `release 说明的标题层级按井号数量解析`() {
        val headings = ReleaseNotesMarkdown.parse(sample).filterIsInstance<MarkdownBlock.Heading>()
        assertEquals(listOf(2, 3, 3), headings.map { it.level })
        assertEquals(
            listOf("HentaiWorld 1.0.242（10242）", "本次改动", "安装"),
            headings.map { it.text.text },
        )
    }

    @Test
    fun `无序列表保留嵌套层级并解析粗体和行内代码`() {
        val items = ReleaseNotesMarkdown.parse(sample).filterIsInstance<MarkdownBlock.ListItem>()
        assertEquals(7, items.size)

        val first = items[0]
        assertEquals(0, first.depth)
        assertEquals("•", first.marker)
        assertEquals("绅士漫画：解析不到图片修复", first.text.text)
        assertTrue(first.text.spans.any { it.bold && it.start == 0 && it.end == first.text.text.length })

        val nested = items[1]
        assertEquals(1, nested.depth)
        assertTrue(nested.text.text.contains("220260731_001.jpg"))
        assertTrue(nested.text.spans.any { it.code })
        assertFalse(nested.text.text.contains("`"))
    }

    @Test
    fun `渲染出来的文本里不再出现 markdown 标记原文`() {
        val rendered = ReleaseNotesMarkdown.parse(sample).joinToString("\n") { it.plainText() }
        assertFalse(rendered.contains("##"))
        assertFalse(rendered.contains("**"))
        assertFalse(rendered.contains("`"))
        assertTrue(rendered.contains("HentaiWorld 1.0.242（10242）"))
    }

    @Test
    fun `行内代码和粗体的区间正确`() {
        val inline = ReleaseNotesMarkdown.parseInline("支持 `a.jpg` 与 **粗体 `x`** 结束")
        assertEquals("支持 a.jpg 与 粗体 x 结束", inline.text)
        val code = inline.spans.single { it.code && it.start == inline.text.indexOf("a.jpg") }
        assertTrue(code.end - code.start == "a.jpg".length)
        val xStart = inline.text.indexOf("x")
        assertTrue(inline.spans.any { it.code && it.start == xStart && it.end == xStart + 1 })
        assertTrue(inline.spans.any { it.bold && it.start == inline.text.indexOf("粗") && it.end == xStart + 1 })
    }

    @Test
    fun `有序列表和普通段落都能解析`() {
        val blocks = ReleaseNotesMarkdown.parse("1. 第一项\n2. 第二项\n\n第一行\n第二行\n\n第二段")
        val items = blocks.filterIsInstance<MarkdownBlock.ListItem>()
        assertEquals(listOf("1.", "2."), items.map { it.marker })
        assertEquals(listOf("第一项", "第二项"), items.map { it.text.text })
        val paragraphs = blocks.filterIsInstance<MarkdownBlock.Paragraph>()
        assertEquals(listOf("第一行\n第二行", "第二段"), paragraphs.map { it.text.text })
    }

    @Test
    fun `分隔线和空白行不会变成多出来的文字`() {
        val blocks = ReleaseNotesMarkdown.parse("## 标题\n\n---\n\n正文\n\n")
        assertEquals(2, blocks.size)
        assertTrue(blocks[0] is MarkdownBlock.Heading)
        assertEquals("正文", (blocks[1] as MarkdownBlock.Paragraph).text.text)
    }

    @Test
    fun `首个标题是版本号时在展示前跳过，避免和顶部版本行重复`() {
        val blocks = ReleaseNotesMarkdown.parse(sample)
        val visible = ReleaseNotesMarkdown.visibleBlocks(blocks)
        assertEquals("本次改动", (visible.first() as MarkdownBlock.Heading).text.text)
        assertTrue(visible.none { it is MarkdownBlock.Heading && it.text.text.contains("HentaiWorld 1.0.242") })

        val noVersionHeading = ReleaseNotesMarkdown.parse("### 本次改动\n\n- 内容")
        assertEquals(2, ReleaseNotesMarkdown.visibleBlocks(noVersionHeading).size)
    }

    @Test
    fun `井号后没有空白不算标题，行尾井号只有前面有空白才剥`() {
        val hashtag = ReleaseNotesMarkdown.parse("#hashtag")
        assertEquals(1, hashtag.size)
        assertTrue(hashtag[0] is MarkdownBlock.Paragraph)
        assertEquals("#hashtag", (hashtag[0] as MarkdownBlock.Paragraph).text.text)

        val csharp = ReleaseNotesMarkdown.parse("### 支持 C#")
        val csharpHeading = csharp.single() as MarkdownBlock.Heading
        assertEquals(3, csharpHeading.level)
        assertEquals("支持 C#", csharpHeading.text.text)

        val closed = ReleaseNotesMarkdown.parse("## 标题 ##").single() as MarkdownBlock.Heading
        assertEquals("标题", closed.text.text)
    }

    @Test
    fun `版本标题去重不误伤普通的小节编号`() {
        val section = ReleaseNotesMarkdown.parse("### 1.2 修复\n\n- 内容")
        assertEquals(2, ReleaseNotesMarkdown.visibleBlocks(section).size)
        assertEquals("1.2 修复", ((ReleaseNotesMarkdown.visibleBlocks(section).first()) as MarkdownBlock.Heading).text.text)

        val bare = ReleaseNotesMarkdown.parse("## 1.0.242\n\n- 内容")
        assertEquals("1.0.242", (bare.first() as MarkdownBlock.Heading).text.text)
        assertTrue(ReleaseNotesMarkdown.visibleBlocks(bare).first() is MarkdownBlock.ListItem)
    }

    @Test
    fun `未闭合标记按原文保留不丢字`() {
        val inline = ReleaseNotesMarkdown.parseInline("**未闭合 和 `代码 和 [文字](https://example.com)")
        assertEquals("**未闭合 和 `代码 和 [文字](https://example.com)", inline.text)
        assertTrue(inline.spans.isEmpty())

        val blocks = ReleaseNotesMarkdown.parse("**未闭合 段落")
        assertEquals("**未闭合 段落", (blocks.single() as MarkdownBlock.Paragraph).text.text)
    }

    @Test
    fun `空串 CRLF 与超长行都能解析`() {
        assertTrue(ReleaseNotesMarkdown.parse("").isEmpty())
        assertTrue(ReleaseNotesMarkdown.parse(" \r\n\t\r\n").isEmpty())
        assertTrue(ReleaseNotesMarkdown.visibleBlocks(emptyList()).isEmpty())

        val crlf = ReleaseNotesMarkdown.parse("## 标题\r\n\r\n### 支持 C#\r\n\r\n- 项\r\n")
        assertEquals(3, crlf.size)
        assertEquals("支持 C#", (crlf[1] as MarkdownBlock.Heading).text.text)
        assertEquals("项", (crlf[2] as MarkdownBlock.ListItem).text.text)

        val long = "x".repeat(20000) + " **粗体** " + "y".repeat(20000)
        val parsed = ReleaseNotesMarkdown.parse(long).single() as MarkdownBlock.Paragraph
        assertEquals("x".repeat(20000) + " 粗体 " + "y".repeat(20000), parsed.text.text)
        assertTrue(parsed.text.spans.single().bold)
    }
}
