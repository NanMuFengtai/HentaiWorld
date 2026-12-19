package com.hippo.ehviewer.ui.tools

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp

/** 行内片段：粗体、行内代码与 http(s) 链接（区间左闭右开，UTF-16 下标）。 */
data class MarkdownSpan(
    val start: Int,
    val end: Int,
    val bold: Boolean = false,
    val code: Boolean = false,
    val link: String? = null,
)

data class MarkdownInline(
    val text: String,
    val spans: List<MarkdownSpan> = emptyList(),
)

sealed interface MarkdownBlock {
    data class Heading(val level: Int, val text: MarkdownInline) : MarkdownBlock
    data class ListItem(val depth: Int, val marker: String, val text: MarkdownInline) : MarkdownBlock
    data class Paragraph(val text: MarkdownInline) : MarkdownBlock
    data class Quote(val text: MarkdownInline) : MarkdownBlock
}

/**
 * Release 说明用的 Markdown 小解析器（不引第三方库）。
 *
 * 只认发布说明实际用到的子集：`#` 标题（2～6 级）、`-` / `*` 无序列表（含嵌套缩进）、
 * `1.` 有序列表、段落、`>` 引用块、`**粗体**`、`` `行内代码` ``、`[文字](http(s)://...)` 链接；分隔线直接忽略。
 * 解析是纯函数，页面只负责把 [MarkdownBlock] 画出来。
 */
object ReleaseNotesMarkdown {
    // ATX 标题的 `#` 后必须有空白；行尾闭合 `#` 只有前面有空白才剥（`### 支持 C#` 保留 C#）。
    private val HeadingRegex = Regex("^(#{1,6})[ \\t]+(.+?)(?:[ \\t]+#+)?[ \\t]*$")
    private val UnorderedRegex = Regex("^([ \\t]*)[-*+]\\s+(.+)$")
    private val OrderedRegex = Regex("^([ \\t]*)(\\d+)[.)]\\s+(.+)$")
    private val QuoteRegex = Regex("^[ \\t]*>[ \\t]?(.*)$")

    // 只认确实像发布标题的首标题：HentaiWorld X.Y.Z（可带构建号）或 x.y.z（可带 (构建号)）。
    private val VersionHeadingRegex = Regex(
        "(?i)^(?:hentaiworld\\s+v?\\d+\\.\\d+(?:\\.\\d+)?\\b" +
            "|v?\\d+\\.\\d+\\.\\d+\\s*[（(]\\d+[)）]\\s*$" +
            "|v?\\d+\\.\\d+\\.\\d+\\s*$)",
    )

    fun parse(source: String): List<MarkdownBlock> {
        val lines = source.replace("\r\n", "\n").replace('\r', '\n').split('\n')
        val blocks = mutableListOf<MarkdownBlock>()
        val paragraph = StringBuilder()
        val quote = StringBuilder()

        fun flushParagraph() {
            val text = paragraph.toString().trim()
            if (text.isNotEmpty()) blocks += MarkdownBlock.Paragraph(parseInline(text))
            paragraph.setLength(0)
        }

        fun flushQuote() {
            val text = quote.toString().trim()
            if (text.isNotEmpty()) blocks += MarkdownBlock.Quote(parseInline(text))
            quote.setLength(0)
        }

        for (raw in lines) {
            val line = raw.trimEnd()
            val trimmed = line.trim()
            if (trimmed.isEmpty()) {
                flushParagraph()
                flushQuote()
                continue
            }
            if (trimmed == "---" || trimmed == "***" || trimmed == "___") {
                flushParagraph()
                flushQuote()
                continue
            }
            val quoted = QuoteRegex.matchEntire(line)
            if (quoted != null) {
                flushParagraph()
                val content = quoted.groupValues[1].trim()
                if (content.isEmpty()) {
                    flushQuote()
                } else {
                    if (quote.isNotEmpty()) quote.append('\n')
                    quote.append(content)
                }
                continue
            }
            flushQuote()
            val heading = HeadingRegex.matchEntire(trimmed)
            if (heading != null) {
                flushParagraph()
                blocks += MarkdownBlock.Heading(
                    level = heading.groupValues[1].length,
                    text = parseInline(heading.groupValues[2].trim()),
                )
                continue
            }
            val unordered = UnorderedRegex.matchEntire(line)
            if (unordered != null) {
                flushParagraph()
                blocks += MarkdownBlock.ListItem(
                    depth = indentDepth(unordered.groupValues[1]),
                    marker = "•",
                    text = parseInline(unordered.groupValues[2].trim()),
                )
                continue
            }
            val ordered = OrderedRegex.matchEntire(line)
            if (ordered != null) {
                flushParagraph()
                blocks += MarkdownBlock.ListItem(
                    depth = indentDepth(ordered.groupValues[1]),
                    marker = "${ordered.groupValues[2]}.",
                    text = parseInline(ordered.groupValues[3].trim()),
                )
                continue
            }
            if (paragraph.isNotEmpty()) paragraph.append('\n')
            paragraph.append(trimmed)
        }
        flushParagraph()
        flushQuote()
        return blocks
    }

    private fun indentDepth(indent: String): Int {
        var spaces = 0
        for (ch in indent) {
            spaces += if (ch == '\t') 2 else 1
        }
        return (spaces / 2).coerceIn(0, 3)
    }

    fun parseInline(text: String): MarkdownInline {
        val out = StringBuilder()
        val spans = mutableListOf<MarkdownSpan>()
        parseInlineRange(text, 0, text.length, out, spans)
        return MarkdownInline(out.toString(), spans)
    }

    /**
     * 更新页 / 更新弹窗上方已经有一行版本号：说明的首个标题就是版本标题时跳过它，
     * 避免版本标题连出两次；以小节标题（如 `### 本次改动`、`### 1.2 修复`）开头时不动。
     */
    fun visibleBlocks(blocks: List<MarkdownBlock>): List<MarkdownBlock> {
        val first = blocks.firstOrNull() as? MarkdownBlock.Heading ?: return blocks
        return if (VersionHeadingRegex.containsMatchIn(first.text.text)) blocks.drop(1) else blocks
    }

    private fun parseInlineRange(
        src: String,
        start: Int,
        end: Int,
        out: StringBuilder,
        spans: MutableList<MarkdownSpan>,
    ) {
        var i = start
        while (i < end) {
            if (src.startsWith("**", i)) {
                val close = src.indexOf("**", i + 2).takeIf { it in (i + 2) until end } ?: -1
                if (close > i + 2) {
                    val segStart = out.length
                    parseInlineRange(src, i + 2, close, out, spans)
                    val segEnd = out.length
                    if (segEnd > segStart) {
                        spans += MarkdownSpan(segStart, segEnd, bold = true)
                    }
                    i = close + 2
                    continue
                }
            }
            if (src[i] == '`') {
                val close = src.indexOf('`', i + 1).takeIf { it in (i + 1) until end } ?: -1
                if (close > i + 1) {
                    val segStart = out.length
                    out.append(src, i + 1, close)
                    spans += MarkdownSpan(segStart, out.length, code = true)
                    i = close + 1
                    continue
                }
            }
            if (src[i] == '[') {
                val closeLabel = src.indexOf(']', i + 1).takeIf { it in (i + 1) until end } ?: -1
                if (closeLabel > i + 1 && closeLabel + 1 < end && src[closeLabel + 1] == '(') {
                    val closeUrl = findClosingParen(src, closeLabel + 2, end)
                    if (closeUrl > closeLabel + 2) {
                        val label = src.substring(i + 1, closeLabel)
                        val url = src.substring(closeLabel + 2, closeUrl).trim()
                        if (label.isNotBlank() && isLinkUrl(url)) {
                            val segStart = out.length
                            parseInlineRange(src, i + 1, closeLabel, out, spans)
                            val segEnd = out.length
                            if (segEnd > segStart) {
                                spans += MarkdownSpan(segStart, segEnd, link = url)
                            }
                            i = closeUrl + 1
                            continue
                        }
                    }
                }
            }
            out.append(src[i])
            i++
        }
    }

    /** 只把带主机名的 http/https 地址当作可点链接；其它 scheme 或畸形写法保留原文。 */
    private fun isLinkUrl(url: String): Boolean {
        val lower = url.lowercase()
        val afterScheme = when {
            lower.startsWith("https://") -> url.substring(8)
            lower.startsWith("http://") -> url.substring(7)
            else -> return false
        }
        if (afterScheme.isEmpty() || afterScheme.any { it.isWhitespace() }) return false
        val authority = afterScheme
            .substringBefore('/')
            .substringBefore('?')
            .substringBefore('#')
        return authority.isNotEmpty() && !authority.startsWith(':')
    }

    /** 找与 `(` 配对的 `)`（URL 内允许成对括号，如 `...(bar)`）；找不到返回 -1。 */
    private fun findClosingParen(src: String, start: Int, end: Int): Int {
        var depth = 0
        var i = start
        while (i < end) {
            when (src[i]) {
                '(' -> depth++
                ')' -> if (depth == 0) return i else depth--
            }
            i++
        }
        return -1
    }
}

private fun MarkdownInline.toAnnotatedString(codeBackground: Color, linkColor: Color): AnnotatedString = buildAnnotatedString {
    append(text)
    spans.forEach { span ->
        if (span.bold || span.code) {
            addStyle(
                SpanStyle(
                    fontWeight = if (span.bold) FontWeight.SemiBold else null,
                    fontFamily = if (span.code) FontFamily.Monospace else null,
                    background = if (span.code) codeBackground else Color.Unspecified,
                ),
                span.start,
                span.end,
            )
        }
        span.link?.let { url ->
            addLink(
                LinkAnnotation.Url(
                    url = url,
                    styles = TextLinkStyles(
                        style = SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline),
                    ),
                ),
                span.start,
                span.end,
            )
        }
    }
}

/**
 * 把 Release 说明按 Markdown 小语集渲染出来：更新页和关于页的更新弹窗共用这一份。
 * 自身不带滚动；调用方已有滚动容器（更新页整页滚动、弹窗内容 Column 可滚动）。
 */
@Composable
fun ReleaseNotes(text: String, modifier: Modifier = Modifier) {
    val blocks = remember(text) { ReleaseNotesMarkdown.visibleBlocks(ReleaseNotesMarkdown.parse(text)) }
    val codeBackground = MaterialTheme.colorScheme.surfaceContainerHighest
    val linkColor = MaterialTheme.colorScheme.primary
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        blocks.forEach { block ->
            when (block) {
                is MarkdownBlock.Heading -> Text(
                    text = block.text.toAnnotatedString(codeBackground, linkColor),
                    style = when (block.level) {
                        1 -> MaterialTheme.typography.titleLarge
                        2 -> MaterialTheme.typography.titleMedium
                        3 -> MaterialTheme.typography.titleSmall
                        else -> MaterialTheme.typography.labelLarge
                    },
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                is MarkdownBlock.ListItem -> Row(
                    modifier = Modifier.padding(start = (block.depth * 14).dp),
                ) {
                    Text(
                        text = block.marker,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = block.text.toAnnotatedString(codeBackground, linkColor),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                is MarkdownBlock.Paragraph -> Text(
                    text = block.text.toAnnotatedString(codeBackground, linkColor),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                is MarkdownBlock.Quote -> Row(
                    modifier = Modifier.height(IntrinsicSize.Min),
                ) {
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .fillMaxHeight()
                            .background(MaterialTheme.colorScheme.outlineVariant),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = block.text.toAnnotatedString(codeBackground, linkColor),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
