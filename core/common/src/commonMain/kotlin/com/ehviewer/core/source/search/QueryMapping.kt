package com.ehviewer.core.source.search

import com.ehviewer.core.source.SourceId

/**
 * 换源重搜支持的源，顺序就是 chip 的顺序。
 *
 * 为什么放在 core：映射只跟「这个站的搜索语法吃什么」有关，和 UI 无关。
 * Android 侧原来的副本在 `app/.../research/QueryMapping.kt`（按 SiteKey），
 * iOS 这边按 [SourceId] 走同一份规则；两边合流后 Android 那份可以删掉。
 */
enum class ResearchSource(val sourceId: SourceId, val label: String, val displayName: String) {
    EH(SourceId.EH, "E", "E-Hentai"),
    NHENTAI(SourceId.NHENTAI, "N", "nhentai"),
    HITOMI(SourceId.HITOMI, "H", "hitomi"),

    /** 绅士漫画（wnacg）：HTML 源，只有关键词搜索，没有命名空间语法。 */
    HTMANGA(SourceId.HTMANGA, "漫", "绅士漫画"),

    /**
     * 哔咔（picacg）：接口搜索只有关键词，没有 `female:`/`language:` 这类语法。
     * 必须登录（没登录时列表和搜索都 401），换源过去会提示去登录而不是空列表。
     */
    PICACG(SourceId.PICACG, "哔", "哔咔"),
    ;

    companion object {
        /** 站点不支持换源（比如禁漫没进这套映射）时返回 null。 */
        fun of(sourceId: SourceId): ResearchSource? = entries.firstOrNull { it.sourceId == sourceId }
    }
}

/** 映射不了的原因。UI 按这个给文案，不靠字符串匹配。 */
enum class UnsupportedCode {
    /** 目标源没有语言过滤（绅士漫画 / 哔咔）。 */
    LANGUAGE_FILTER,

    /** 目标源不支持 `-排除`。 */
    NEGATIVE_TERM,

    /** 纯数字编号只在来源源已知（属于这套换源枚举）时按编号处理。 */
    GALLERY_ID,

    /** 映射之后什么都不剩。 */
    EMPTY_QUERY,
}

data class UnsupportedQuery(
    val code: UnsupportedCode,
    /** 原始查询或出问题的片段，直接在文案里引用。 */
    val detail: String,
    /** 给人看的解释。 */
    val message: String,
)

/**
 * 一个源这次的搜索怎么发。
 *
 * [text] 是真正送给该源搜索框/接口的字符串；[notices] 是「能搜但被降级了」的提示，
 * 和 [unsupported] 是两回事：不支持时**不要**返回空列表假装没结果。
 */
data class MappedQuery(
    val source: ResearchSource,
    val text: String = "",
    val galleryId: Long? = null,
    val notices: List<String> = emptyList(),
    val unsupported: UnsupportedQuery? = null,
) {
    val canSearch: Boolean get() = unsupported == null
}

/**
 * 换源重搜的查询映射（纯函数）。
 *
 * 各源的语法能力差别很大：
 * - E/H 原生吃 `female:` / `artist:` / `language:` 和 `-排除`，原文直传；
 * - nhentai 搜索接口原生吃 `tag:` / `artist:` / `parody:` / `character:` / `group:` /
 *   `category:` / `language:`：保留命名空间并清洗值（不加引号，查询语法自己识别整段值）；
 *   其它命名空间降级成裸词并明示，`-排除`直接判不支持；
 * - 绅士漫画同 nhentai 的关键词分支，但文案说「语法」而不是「过滤」；
 * - 哔咔（picacg）同样只吃关键词：没有语言索引、不吃负词，命名空间降级成裸词；
 * - 纯数字编号（5～10 位）只在来源属于本映射、且换到别的源时按编号提示；来源未知
 *   （origin=null，例如禁漫）时按普通关键词搜索，不把标签/标题里的数字误判成画廊编号。
 *
 * 不支持的判断先于任何网络请求，所以「不支持」永远不会表现成「没找到」。
 * [origin] 传 null 表示来源站不在这套映射里（比如禁漫），此时不做画廊编号语义。
 */
object QueryMapping {

    fun map(raw: String, target: ResearchSource, origin: ResearchSource? = null): MappedQuery {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            return MappedQuery(
                source = target,
                unsupported = UnsupportedQuery(UnsupportedCode.EMPTY_QUERY, trimmed, "搜索词是空的"),
            )
        }

        if (origin != null) {
            SearchTermParser.looksLikeGalleryId(trimmed)?.let { id ->
                if (target == origin) {
                    // 回到本源的编号：还是按 id 直达详情，交回原来的入口处理
                    return MappedQuery(source = target, text = trimmed, galleryId = id, notices = emptyList())
                }
                return MappedQuery(
                    source = target,
                    unsupported = UnsupportedQuery(
                        UnsupportedCode.GALLERY_ID,
                        trimmed,
                        "编号 $id 只在${origin.displayName}有效，换源不能拿它当搜索词",
                    ),
                )
            }
        }

        val terms = SearchTermParser.parse(trimmed)
        return when (target) {
            ResearchSource.EH -> mapToEh(terms)
            ResearchSource.HITOMI -> mapToHitomi(terms, trimmed)
            ResearchSource.NHENTAI -> mapToNhentai(terms, trimmed)
            ResearchSource.HTMANGA -> mapToHtmanga(terms, trimmed)
            ResearchSource.PICACG -> mapToPicacg(terms, trimmed)
        }
    }

    /**
     * E 站的搜索语法宽松但不接受「命名空间 + 多词值」不加引号：
     * `female:sole female` 会被判成「female 只能按标题搜」，必须写成 `female:"sole female"`。
     * 其余照原文给，E 自己吃负词和 language:。
     */
    private fun mapToEh(terms: SearchTerms): MappedQuery {
        val parts = mutableListOf<String>()
        terms.positive.forEach { parts += ehTerm(it) }
        terms.negative.forEach { parts += "-" + ehTerm(it) }
        terms.language?.let { parts += "language:$it" }
        return MappedQuery(source = ResearchSource.EH, text = parts.joinToString(" "))
    }

    private fun ehTerm(term: String): String {
        val colon = term.indexOf(':')
        if (colon <= 0) return term
        val namespace = term.substring(0, colon)
        if (namespace !in SearchTermParser.NAMESPACES) return term
        val value = term.substring(colon + 1)
        // 只有多词值才需要引号；单词值原样更接近用户输入
        return if (value.contains(' ') && !value.startsWith("\"")) "$namespace:\"$value\"" else term
    }

    /** hitomi 的 `HitomiIndex.NAMESPACES`：这些命名空间可直接走它的搜索索引，其余降级关键词。 */
    private val HITOMI_TAG_NAMESPACES = setOf(
        "tag",
        "artist",
        "female",
        "male",
        "series",
        "parody",
        "character",
        "group",
    )

    /**
     * 把标签形式拆成 `namespace to value`；`female:` 这种没有值的残缺写法返回 null，按普通词处理。
     */
    private fun tagNamespace(term: String): Pair<String, String>? {
        val colon = term.indexOf(':')
        if (colon <= 0 || colon >= term.length - 1) return null
        val namespace = term.substring(0, colon).trim()
        if (namespace !in SearchTermParser.NAMESPACES) return null
        val value = term.substring(colon + 1)
        if (value.isBlank()) return null
        return namespace to value
    }

    /**
     * E-Hentai 标签值可能带引号和 `$` 精确匹配尾缀（如 `"blue archive$"`）；
     * 降级到其它源/关键词前去掉分隔符，保留标签原文。
     */
    private fun cleanTagValue(value: String): String {
        var cleaned = value.trim()
        if (cleaned.length >= 2 && cleaned.startsWith("\"") && cleaned.endsWith("\"")) {
            cleaned = cleaned.substring(1, cleaned.length - 1).trim()
        }
        return cleaned.trimEnd('$').trim()
    }

    /**
     * hitomi：支持命名空间的标签保留 `ns:value`（去掉 E 站的引号/`$`），
     * 不支持的命名空间（如 cosplayer/uploader）降级为关键词并提示，不能把 `$` 原样丢过去。
     */
    private fun mapToHitomi(terms: SearchTerms, raw: String): MappedQuery {
        val parts = mutableListOf<String>()
        val degraded = mutableListOf<String>()
        terms.positive.forEach { term ->
            val tag = tagNamespace(term)
            when {
                tag != null && tag.first in HITOMI_TAG_NAMESPACES -> {
                    val value = cleanTagValue(tag.second)
                    if (value.isNotBlank()) parts += "${tag.first}:$value"
                }
                tag != null -> {
                    val value = cleanTagValue(tag.second)
                    if (value.isNotBlank()) {
                        degraded += tag.first
                        parts += value
                    }
                }
                term.isNotBlank() -> parts += term
            }
        }
        terms.negative.forEach { term ->
            if (term.isNotBlank()) parts += "-$term"
        }
        terms.language?.let { parts += "language:$it" }
        val text = parts.joinToString(" ")
        if (text.isBlank()) {
            return MappedQuery(
                source = ResearchSource.HITOMI,
                unsupported = UnsupportedQuery(UnsupportedCode.EMPTY_QUERY, raw, "降级后没有可搜的关键词"),
            )
        }
        val notices = degraded.distinct().map { namespace ->
            "hitomi 不支持 $namespace: 语法，已按关键词「$text」搜索"
        }
        return MappedQuery(source = ResearchSource.HITOMI, text = text, notices = notices)
    }

    /**
     * 绅士漫画（wnacg）只有关键词搜索：它的「标签」就是作品信息里那几行文字，
     * 搜索框按标题/作者/标签一起匹配，没有 `female:` 这种语法，也没有语言过滤。
     */
    private fun mapToHtmanga(terms: SearchTerms, raw: String): MappedQuery {
        terms.language?.let {
            return MappedQuery(
                source = ResearchSource.HTMANGA,
                unsupported = UnsupportedQuery(
                    UnsupportedCode.LANGUAGE_FILTER,
                    it,
                    "绅士漫画没有 language: 过滤（语言只在分类里），换 E 或 H 试试",
                ),
            )
        }
        if (terms.negative.isNotEmpty()) {
            return MappedQuery(
                source = ResearchSource.HTMANGA,
                unsupported = UnsupportedQuery(
                    UnsupportedCode.NEGATIVE_TERM,
                    terms.negative.joinToString(" ") { "-$it" },
                    "绅士漫画不支持 -排除，换 E 或 H 试试",
                ),
            )
        }
        val degraded = mutableListOf<String>()
        val words = degradeNamespaces(terms, degraded)
        if (words.isEmpty()) {
            return MappedQuery(
                source = ResearchSource.HTMANGA,
                unsupported = UnsupportedQuery(UnsupportedCode.EMPTY_QUERY, raw, "降级后没有可搜的关键词"),
            )
        }
        val text = words.joinToString(" ")
        val notices = degraded.distinct().map { namespace ->
            "绅士漫画不支持 $namespace: 语法，已按关键词「$text」搜索"
        }
        return MappedQuery(source = ResearchSource.HTMANGA, text = text, notices = notices)
    }

    /** 把 `ns:value` 拆成 `value`，拆掉的命名空间记录进 [degraded]。 */
    private fun degradeNamespaces(
        terms: SearchTerms,
        degraded: MutableList<String>,
    ): List<String> = terms.positive.mapNotNull { term ->
        val tag = tagNamespace(term)
        if (tag != null) {
            val value = cleanTagValue(tag.second)
            if (value.isNotBlank()) {
                degraded += tag.first
                return@mapNotNull value
            }
            return@mapNotNull null
        }
        term.takeIf { it.isNotBlank() }
    }

    /**
     * 哔咔（picacg）只有关键词搜索：接口的 `keyword` 参数不接受 `female:` 这种命名空间，
     * 也没有语言过滤。所以
     * - `female:巨乳` → 降级成 `巨乳` 并明示（能搜，但不是精确标签）；
     * - `language:` / `-排除` → **判不支持**，不拿空列表冒充「没找到」。
     */
    private fun mapToPicacg(terms: SearchTerms, raw: String): MappedQuery {
        terms.language?.let {
            return MappedQuery(
                source = ResearchSource.PICACG,
                unsupported = UnsupportedQuery(
                    UnsupportedCode.LANGUAGE_FILTER,
                    it,
                    "哔咔没有 language: 过滤，换 E 或 H 试试",
                ),
            )
        }
        if (terms.negative.isNotEmpty()) {
            return MappedQuery(
                source = ResearchSource.PICACG,
                unsupported = UnsupportedQuery(
                    UnsupportedCode.NEGATIVE_TERM,
                    terms.negative.joinToString(" ") { "-$it" },
                    "哔咔不支持 -排除，换 E 或 H 试试",
                ),
            )
        }

        val degraded = mutableListOf<String>()
        val words = degradeNamespaces(terms, degraded)
        if (words.isEmpty()) {
            return MappedQuery(
                source = ResearchSource.PICACG,
                unsupported = UnsupportedQuery(UnsupportedCode.EMPTY_QUERY, raw, "降级后没有可搜的关键词"),
            )
        }
        val text = words.joinToString(" ")
        // 文案照码匠给的样子：说清「降级了」和「实际搜的是什么」
        val notices = degraded.distinct().map { namespace ->
            "哔咔不支持 $namespace: 语法，已按关键词「$text」搜索"
        }
        return MappedQuery(source = ResearchSource.PICACG, text = text, notices = notices)
    }

    /** nhentai v2 搜索接口原生识别的命名空间（详情页 `tag.type` 口径）；其它命名空间只能降级关键词。 */
    private val NHENTAI_TAG_NAMESPACES = setOf(
        "tag",
        "artist",
        "parody",
        "character",
        "group",
        "category",
    )

    /**
     * nhentai：它自己的详情标签（`tag:` / `artist:` / `parody:` / `character:` / `group:` /
     * `category:`）保留命名空间并清洗值，`language:` 也由搜索接口支持；
     * 多词值不在 `ns:` 后加引号（实测 `character:hakurei reimu` 有结果，
     * `character:"hakurei reimu"` 为 0），其它站的命名空间（如 E/H 的 `female:` / `male:`）
     * 仍降级成裸词并提示，`-排除`不支持。
     */
    private fun mapToNhentai(terms: SearchTerms, raw: String): MappedQuery {
        if (terms.negative.isNotEmpty()) {
            return MappedQuery(
                source = ResearchSource.NHENTAI,
                unsupported = UnsupportedQuery(
                    UnsupportedCode.NEGATIVE_TERM,
                    terms.negative.joinToString(" ") { "-$it" },
                    "nhentai 不支持 -排除，换 E 或 H 试试",
                ),
            )
        }

        val parts = mutableListOf<String>()
        val degraded = mutableListOf<String>()
        terms.positive.forEach { term ->
            val tag = tagNamespace(term)
            when {
                tag != null && tag.first in NHENTAI_TAG_NAMESPACES -> {
                    val value = cleanTagValue(tag.second)
                    if (value.isNotBlank()) parts += "${tag.first}:$value"
                }
                tag != null -> {
                    val value = cleanTagValue(tag.second)
                    if (value.isNotBlank()) {
                        degraded += tag.first
                        parts += value
                    }
                }
                term.isNotBlank() -> parts += term
            }
        }
        terms.language?.let { rawLanguage ->
            val language = cleanTagValue(rawLanguage)
            if (language.isNotBlank()) parts += "language:$language"
        }

        if (parts.isEmpty()) {
            return MappedQuery(
                source = ResearchSource.NHENTAI,
                unsupported = UnsupportedQuery(UnsupportedCode.EMPTY_QUERY, raw, "降级后没有可搜的关键词"),
            )
        }

        val text = parts.joinToString(" ")
        val notices = degraded.distinct().map { namespace ->
            "nhentai 不支持 $namespace: 过滤，已按关键词「$text」搜索"
        }
        return MappedQuery(source = ResearchSource.NHENTAI, text = text, notices = notices)
    }
}
