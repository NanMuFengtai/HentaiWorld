package com.hippo.ehviewer.ui.screen.research

import com.ehviewer.core.model.GalleryInfo
import com.ehviewer.core.model.SiteKey
import com.hippo.ehviewer.client.EhUtils
import com.hippo.ehviewer.jm.JmApi
import com.hippo.ehviewer.nhentai.NhentaiApi

/**
 * 搜索页交给后端的全部筛选条件。
 *
 * 用户（12-13）要的是照 PicaComic 的搜索页：先选源，再选这个源的排序/筛选，最后搜。
 * UI 只负责把用户点的东西塞进这个类，**不要在页面里拼 URL 或参数名**——
 * 每个源怎么翻译成请求参数，都在各自的 handler 里做（见 [SourceSearchApi]）。
 *
 * - [target]：`SiteKey` 口径；`""` 表示「全部源」，走 [SourceSearchApi.searchAll]。
 * - [sort]：各源自己的排序值（见 [SearchFilterOptions.sortOf]），null 用源默认。
 * - [categories]：只对 E 站有意义，值是 [SearchFilterOptions.ehCategories] 的 key。
 * - [language]：语言标签（`chinese` / `japanese` …），E / nhentai / hitomi 支持。
 * - [minStars] / [pagesFrom] / [pagesTo] / [includeDeleted]：目前只有 E 站长表单支持。
 */
data class SearchFilter(
    val target: String = SiteKey.EH,
    val sort: String? = null,
    val categories: Set<String> = emptySet(),
    val language: String? = null,
    val minStars: Int? = null,
    val pagesFrom: Int? = null,
    val pagesTo: Int? = null,
    val includeDeleted: Boolean = false,
) {
    /** 「全部源」：跨源结果页用。 */
    val isAllSources: Boolean get() = target.isEmpty()

    /** 除了目标源之外，是否真的设了至少一个筛选条件。 */
    val hasActiveFilters: Boolean
        get() = sort != null || categories.isNotEmpty() || language != null ||
            minStars != null || pagesFrom != null || pagesTo != null || includeDeleted
}

/**
 * 每个源在搜索页里能提供的排序/筛选选项。
 *
 * 这张表就是给 UI 画 chips 用的唯一来源：**别在页面里再抄一份**，
 * 否则以后补一个排序，两处又会漂。
 */
object SearchFilterOptions {

    /** 排序：值直接就是请求参数值。绅士漫画 / hitomi 搜索没有排序，返回空表。 */
    fun sortOf(target: String): List<Pair<String, String>> = when (target) {
        SiteKey.NHENTAI -> NhentaiApi.searchSorts
        SiteKey.JM -> JmApi.orders
        SiteKey.PICACG -> PicacgSorts.options
        else -> emptyList()
    }

    /** E 站的分类（多选）。key 进 [SearchFilter.categories]，位掩码用来拼 `f_cats`。 */
    val ehCategories: List<Triple<String, String, Int>> = listOf(
        Triple("Misc", "misc", EhUtils.MISC),
        Triple("Doujinshi", "doujinshi", EhUtils.DOUJINSHI),
        Triple("Manga", "manga", EhUtils.MANGA),
        Triple("Artist CG", "artistcg", EhUtils.ARTIST_CG),
        Triple("Game CG", "gamecg", EhUtils.GAME_CG),
        Triple("Image Set", "imageset", EhUtils.IMAGE_SET),
        Triple("Cosplay", "cosplay", EhUtils.COSPLAY),
        Triple("Asian Porn", "asianporn", EhUtils.ASIAN_PORN),
        Triple("Non-H", "nonh", EhUtils.NON_H),
        Triple("Western", "western", EhUtils.WESTERN),
    )

    /** 支持语言筛选的源；值是标签名（拼 `language:<值>` 那一套）。 */
    fun languagesOf(target: String): List<Pair<String, String>> = when (target) {
        SiteKey.EH, SiteKey.NHENTAI -> EH_LANGUAGES
        SiteKey.HITOMI -> HITOMI_LANGUAGES
        else -> emptyList()
    }

    /**
     * 各站共用的语言标签。E 站拼 `language:<tag>`，nhentai 走它自己的 `language:` 索引，
     * hitomi 用自己的两字母码（见 [hitomiLanguages]）。
     */
    val EH_LANGUAGES: List<Pair<String, String>> = listOf(
        "中文" to "chinese",
        "英文" to "english",
        "日文" to "japanese",
        "韩文" to "korean",
        "西班牙文" to "spanish",
        "法文" to "french",
        "德文" to "german",
        "俄文" to "russian",
        "葡萄牙文" to "portuguese",
        "泰文" to "thai",
        "越南文" to "vietnamese",
        "意大利文" to "italian",
        "波兰文" to "polish",
        "荷兰文" to "dutch",
    )

    /**
     * 上面这些选项的站点标签值（`chinese` / `japanese` …）。
     *
     * 各站的语言前缀只认这一份表里的值：UI 选出来的就是它，拼 `language:<tag>` 前再核一遍，
     * 不把任意字符串塞进查询里。
     */
    val LANGUAGE_TAGS: Set<String> = EH_LANGUAGES.mapTo(HashSet()) { it.second }

    /** hitomi 的语言码 → 中文名（值直接进 `SourceQuery.language`）。 */
    val HITOMI_LANGUAGES: List<Pair<String, String>> = listOf(
        "全部" to "all",
        "中文" to "chinese",
        "英文" to "english",
        "日文" to "japanese",
        "韩文" to "korean",
        "西班牙文" to "spanish",
        "法文" to "french",
        "德文" to "german",
        "俄文" to "russian",
    )

    /** E 站的分类 key ≈ 位掩码；一个都没选返回 [EhUtils.NONE]。 */
    fun ehCategoryMask(keys: Set<String>): Int {
        if (keys.isEmpty()) return EhUtils.NONE
        return ehCategories.filter { it.second in keys }.fold(0) { acc, item -> acc or item.third }
    }

    /**
     * 语言标签 → E 站 `ListUrlBuilder.language` 要的索引。
     *
     * E 站的约定不是传语言名，而是传 `GalleryInfo.S_LANG_TAGS`（`language:chinese`）的下标，
     * `ListUrlBuilder` 会把它拼成关键词前缀；传错索引会搜到别的语言，所以这里查表，不手算。
     *
     * 注意这张表里**没有 `language:japanese`**（它是给画廊语言识别用的），
     * 选「日文」会查回 -1——调用方要自己把 `language:japanese` 拼进关键词，别当成「没选语言」丢掉。
     */
    fun ehLanguageIndex(language: String?): Int {
        val tag = language?.trim()?.takeIf { it.isNotEmpty() } ?: return -1
        return GalleryInfo.S_LANG_TAGS.indexOf("language:$tag")
    }
}

/** 哔咔的排序值（`sort` 参数，PicacgSource 构造时传）。 */
object PicacgSorts {
    val options = listOf(
        "新到旧" to "dd",
        "旧到新" to "da",
        "最多喜欢" to "ld",
        "最多指名" to "vd",
    )
}
