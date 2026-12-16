package com.hippo.ehviewer.ui.screen.category

import com.ehviewer.core.model.SiteKey
import com.hippo.ehviewer.client.EhTagDatabase
import com.hippo.ehviewer.nhentai.NhentaiApi
import com.hippo.ehviewer.picacg.PicacgRepository
import com.hippo.ehviewer.ui.destinations.HtmangaListScreenDestination
import com.hippo.ehviewer.ui.destinations.JmListScreenDestination
import com.hippo.ehviewer.ui.destinations.NhentaiListScreenDestination
import com.hippo.ehviewer.ui.destinations.PicacgListScreenDestination
import com.hippo.ehviewer.ui.destinations.SourceResearchScreenDestination
import com.hippo.ehviewer.ui.screen.htmanga.HTMANGA_MODE_CATEGORY
import com.hippo.ehviewer.ui.screen.htmanga.HtmangaListArgs
import com.hippo.ehviewer.ui.screen.nhentai.NhentaiListArgs
import com.hippo.ehviewer.ui.screen.picacg.PICACG_MODE_CATEGORY
import com.hippo.ehviewer.ui.screen.picacg.PicacgListArgs
import com.hippo.ehviewer.ui.screen.research.SearchFilterOptions
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import kotlin.random.Random
import kotlinx.coroutines.CancellationException

/**
 * 「分类」页的六源统一数据入口（2026-12-16）。
 *
 * 页面只认这一套：
 * - [CategoryCatalogLoader.load] 拿某个源的 [CategoryGroup] 列表（分组 + 标签）；
 * - 每个 [CategoryTag] 自带 [CategoryTarget]，点的时候交给 [openCategoryTag]，UI 不碰各页参数；
 * - 拿不到的源返回空组并带 [CategoryCatalog.note] 说明，不拿假数据凑（hitomi、未登录哔咔等）。
 *
 * 来源分工（对照表见 docs/CATEGORY-SOURCES.md）：
 * - E 站：`EhTagDatabase`（EhTagTranslation，9 个 namespace 各随机 20 个）+ 语言组；
 * - nhentai：`/api/v2/tags/tag` 热门标签（前 60）+ 3 个语言组；
 * - 禁漫：PicaComic 同款 5 组（「成人A漫」走分类参数 c=，其余组走关键词搜索）；
 * - 哔咔：登录后 `/categories` 真实分类；未登录给静态 40 个分类名并标 [CategoryCatalog.requiresLogin]；
 * - 绅士漫画：站点分组（只列 2026-12-16 实测有效的分类 id；Pica 的韩漫 19/20/21 已 404 不接）；
 * - hitomi：没有全局标签目录，空组 + note。
 */
data class CategoryTag(
    val label: String,
    val target: CategoryTarget,
)

/** 点标签之后去哪：每一种都对应一个已有页面，不新造列表页。 */
sealed interface CategoryTarget {
    /** E 站标签 / nhentai 语言 → 该源搜索结果页（only 模式，只搜这一家）。 */
    data class Search(val source: String, val query: String) : CategoryTarget

    /** 禁漫分类（c=）或关键词搜索 → JmListScreen。 */
    data class JmList(val query: String = "", val category: String = "", val order: String = "") : CategoryTarget

    /** nhentai 标签 → NhentaiListScreen(MODE_TAGGED, tagId) 连续翻页。 */
    data class NhentaiTag(val tagId: Long, val tagName: String) : CategoryTarget

    /**
     * nhentai 查询（分类页的 `language:chinese`）→ NhentaiListScreen 带 initialQuery。
     *
     * 不走 `Search`：换源搜索的 QueryMapping 把 nhentai 的 `language:` 判成不支持（旧口径），
     * 走列表页自己的 `NhentaiApi.search` 才真的能按语言列。
     */
    data class NhentaiQuery(val query: String) : CategoryTarget

    /** 哔咔分类名 → PicacgListScreen(MODE_CATEGORY)，进来就带这个分类。 */
    data class PicacgCategory(val category: String) : CategoryTarget

    /** 绅士漫画分类 id → HtmangaListScreen(MODE_CATEGORY, category=id)。 */
    data class HtmangaCategory(val categoryId: Int) : CategoryTarget
}

data class CategoryGroup(
    val title: String,
    val tags: List<CategoryTag>,
)

data class CategoryCatalog(
    val source: String,
    val groups: List<CategoryGroup>,
    /** 这个源的分类结果需要登录（哔咔未登录时是静态分类名，点进去会出登录门）。 */
    val requiresLogin: Boolean = false,
    /** 空组/降级时的说明，UI 按 note 显示空态或提示；正常时 null。 */
    val note: String? = null,
)

/** 分类页统一入口：给一个源（SiteKey），拿这个源的分类分组。 */
object CategoryCatalogLoader {
    suspend fun load(source: String): CategoryCatalog = when (source) {
        SiteKey.EH -> ehCatalog()
        SiteKey.NHENTAI -> nhentaiCatalog()
        SiteKey.JM -> CategoryCatalog(SiteKey.JM, jmCategoryGroups())
        SiteKey.PICACG -> picacgCatalog()
        SiteKey.HTMANGA -> CategoryCatalog(SiteKey.HTMANGA, HTMANGA_CATEGORY_GROUPS)
        SiteKey.HITOMI -> CategoryCatalog(
            SiteKey.HITOMI,
            groups = emptyList(),
            note = "hitomi 没有全局分类/标签目录，标签只能从详情页里点",
        )
        else -> CategoryCatalog(source, groups = emptyList(), note = "这个源没有分类页")
    }
}

/** 点一个标签：按 [CategoryTag.target] 打开该源对应的已有页面。 */
fun DestinationsNavigator.openCategoryTag(tag: CategoryTag) {
    when (val target = tag.target) {
        is CategoryTarget.Search -> navigate(
            SourceResearchScreenDestination(source = target.source, query = target.query, only = true),
        )
        is CategoryTarget.JmList -> navigate(
            JmListScreenDestination(query = target.query, order = target.order, category = target.category),
        )
        is CategoryTarget.NhentaiTag -> navigate(
            NhentaiListScreenDestination(
                NhentaiListArgs(
                    mode = NhentaiApi.MODE_TAGGED,
                    tagId = target.tagId,
                    tagName = target.tagName,
                ),
            ),
        )
        is CategoryTarget.NhentaiQuery -> navigate(
            NhentaiListScreenDestination(
                NhentaiListArgs(mode = NhentaiApi.MODE_SEARCH, initialQuery = target.query),
            ),
        )
        is CategoryTarget.PicacgCategory -> navigate(
            PicacgListScreenDestination(
                PicacgListArgs(mode = PICACG_MODE_CATEGORY, category = target.category),
            ),
        )
        is CategoryTarget.HtmangaCategory -> navigate(
            HtmangaListScreenDestination(
                HtmangaListArgs(mode = HTMANGA_MODE_CATEGORY, category = target.categoryId),
            ),
        )
    }
}

// ---------------- E 站 ----------------

/**
 * E 站标签 namespace → 分组标题（顺序同 PicaComic 原版：男/女/原作/角色/…）。
 * 值是 E 站搜索语法里的 namespace 名，直接拼 `namespace:tag`。
 */
internal val EH_CATEGORY_NAMESPACES: List<Pair<String, String>> = listOf(
    "male" to "男性",
    "female" to "女性",
    "parody" to "原作",
    "character" to "角色",
    "mixed" to "混合",
    "artist" to "画师",
    "group" to "社团",
    "cosplayer" to "Cosplayer",
    "other" to "其他",
)

/** 每组展示多少个 E 站标签（同 PicaComic 原版的 20）。 */
internal const val EH_TAGS_PER_GROUP = 20

/** 语言组：E 站语言是 `language:<tag>` 关键词，走该源搜索。 */
internal fun ehLanguageGroup(): CategoryGroup = CategoryGroup(
    title = "语言",
    tags = SearchFilterOptions.EH_LANGUAGES.map { (label, tag) ->
        CategoryTag(label, CategoryTarget.Search(SiteKey.EH, "language:$tag"))
    },
)

/** E 站标签搜索语法：带空格的标签要加引号（`female:"big breasts"`），同 PicaComic。 */
internal fun ehTagQuery(namespace: String, tag: String): String {
    val value = if (' ' in tag) "\"$tag\"" else tag
    return "$namespace:$value"
}

/**
 * EhTagTranslation 快照（namespace → 原标签 → 中文名）→ 分组。
 *
 * 每个 namespace 随机取 [perGroup] 个（跟原版「每组随机 20 + 可刷新」一致）；
 * 显示中文名（查不到就显示原标签），搜索仍用原标签。
 */
internal fun ehTagGroups(
    snapshot: Map<String, Map<String, String>>,
    random: Random = Random.Default,
    perGroup: Int = EH_TAGS_PER_GROUP,
): List<CategoryGroup> = EH_CATEGORY_NAMESPACES.mapNotNull { (namespace, title) ->
    val tags = snapshot[namespace]?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
    val keys = tags.keys.toList()
    val picked = if (keys.size <= perGroup) keys else keys.shuffled(random).take(perGroup)
    CategoryGroup(
        title = title,
        tags = picked.map { tag ->
            val translated = tags[tag]?.trim().orEmpty()
            CategoryTag(
                label = translated.ifEmpty { tag },
                target = CategoryTarget.Search(SiteKey.EH, ehTagQuery(namespace, tag)),
            )
        },
    )
}

private suspend fun ehCatalog(): CategoryCatalog {
    // 标签库在启动时已经后台更新；这里没就绪就再催一次，先给语言组别让页面空着
    if (!EhTagDatabase.initialized) EhTagDatabase.launchUpdate()
    val snapshot = EhTagDatabase.snapshotByNamespace()
    val groups = buildList {
        add(ehLanguageGroup())
        if (snapshot != null) addAll(ehTagGroups(snapshot))
    }
    val note = if (snapshot == null) "E 站标签库还没加载好，先显示语言分组；联网后重新打开本页即可" else null
    return CategoryCatalog(SiteKey.EH, groups, note = note)
}

// ---------------- nhentai ----------------

/** 原版 nhentai 分类页只列这 3 种语言；nhentai 搜索语法是 `language:<tag>`（走列表页搜索，不走换源映射）。 */
internal val NHENTAI_CATEGORY_LANGUAGES: List<Pair<String, String>> = listOf(
    "中文" to "chinese",
    "日本語" to "japanese",
    "English" to "english",
)

internal fun nhentaiLanguageGroup(): CategoryGroup = CategoryGroup(
    title = "语言",
    tags = NHENTAI_CATEGORY_LANGUAGES.map { (label, tag) ->
        CategoryTag(label, CategoryTarget.NhentaiQuery("language:$tag"))
    },
)

/** 热门标签前 [limit] 个（服务端按作品数降序）；标签点进去走 NhentaiListScreen 的标签列表页。 */
internal fun nhentaiTagGroups(tags: List<NhentaiApi.Tag>, limit: Int = 60): List<CategoryGroup> {
    val hot = tags
        .filter { it.type == "tag" && it.name.isNotBlank() && it.id > 0 }
        .sortedByDescending { it.count }
        .take(limit)
        .map { CategoryTag(it.name, CategoryTarget.NhentaiTag(it.id, it.name)) }
    return listOfNotNull(
        nhentaiLanguageGroup(),
        hot.takeIf { it.isNotEmpty() }?.let { CategoryGroup("热门标签", it) },
    )
}

private suspend fun nhentaiCatalog(): CategoryCatalog {
    val tags = try {
        NhentaiApi.tags("tag", page = 1, perPage = 100).result
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        return CategoryCatalog(
            SiteKey.NHENTAI,
            groups = listOf(nhentaiLanguageGroup()),
            note = "标签列表加载失败：${e.message ?: e.javaClass.simpleName}",
        )
    }
    return CategoryCatalog(SiteKey.NHENTAI, nhentaiTagGroups(tags))
}

// ---------------- 禁漫 ----------------

/**
 * 「成人A漫」分组：走分类参数 `c=`（2026-12-16 实测全部有效，含 meiman / another_cosplay / 禁漫漢化組）。
 * 对应 PicaComic v4.2.11 的 jmCategory。
 */
internal val JM_CATEGORY_TAGS: List<Pair<String, String>> = listOf(
    "最新A漫" to "0",
    "同人" to "doujin",
    "單本" to "single",
    "短篇" to "short",
    "其他類" to "another",
    "韓漫" to "hanman",
    "美漫" to "meiman",
    "Cosplay" to "another_cosplay",
    "3D" to "3D",
    "禁漫漢化組" to "禁漫漢化組",
)

/**
 * 其余分组：走禁漫关键词搜索（`search_query=`）。
 * 全部词 2026-12-16 实测 total > 0（见 docs/CATEGORY-SOURCES.md）。
 */
internal val JM_SEARCH_GROUPS: List<Pair<String, List<String>>> = listOf(
    "主題A漫" to listOf(
        "無修正", "劇情向", "青年漫", "校服", "純愛", "人妻", "教師", "百合", "Yaoi", "性轉", "NTR",
        "女裝", "癡女", "全彩", "女性向", "完結", "禁漫漢化組",
    ),
    "角色扮演" to listOf(
        "御姐", "熟女", "巨乳", "貧乳", "女性支配", "教師", "女僕", "護士", "泳裝", "眼鏡", "連褲襪",
        "其他制服", "兔女郎",
    ),
    "特殊PLAY" to listOf(
        "群交", "足交", "束縛", "肛交", "阿黑顏", "藥物", "扶他", "調教", "野外露出", "催眠", "自慰",
        "觸手", "獸交", "亞人", "怪物女孩", "皮物", "ryona", "騎大車",
    ),
    "其它" to listOf(
        "CG",
        "重口",
        "獵奇",
        "非H",
        "血腥暴力",
        "站長推薦",
    ),
)

internal fun jmCategoryGroups(): List<CategoryGroup> = buildList {
    add(
        CategoryGroup(
            title = "成人A漫",
            tags = JM_CATEGORY_TAGS.map { (label, code) ->
                CategoryTag(label, CategoryTarget.JmList(category = code))
            },
        ),
    )
    JM_SEARCH_GROUPS.forEach { (title, keywords) ->
        add(
            CategoryGroup(
                title = title,
                tags = keywords.distinct().map { keyword ->
                    CategoryTag(keyword, CategoryTarget.JmList(query = keyword))
                },
            ),
        )
    }
}

// ---------------- 哔咔 ----------------

/**
 * PicaComic v4.2.11 哔咔分类页的 40 个静态分类名。
 * 仅作为未登录/接口失败时的降级清单（页面标 requiresLogin，点进去由列表页出登录门）。
 */
internal val PICACG_FALLBACK_CATEGORIES: List<String> = listOf(
    "大家都在看", "大濕推薦", "那年今天", "官方都在看", "嗶咔漢化", "全彩", "長篇", "同人", "短篇",
    "圓神領域", "碧藍幻想", "CG雜圖", "英語 ENG", "生肉", "純愛", "百合花園", "耽美花園", "偽娘哲學",
    "後宮閃光", "扶他樂園", "單行本", "姐姐系", "妹妹系", "SM", "性轉換", "足の恋", "人妻", "NTR",
    "強暴", "非人類", "艦隊收藏", "Love Live", "SAO 刀劍神域", "Fate", "東方", "WEBTOON", "禁書目錄",
    "歐美", "Cosplay", "重口地帶",
)

internal fun picacgGroups(categories: List<String>): List<CategoryGroup> {
    val names = categories.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    return if (names.isEmpty()) {
        emptyList()
    } else {
        listOf(CategoryGroup("分类", names.map { CategoryTag(it, CategoryTarget.PicacgCategory(it)) }))
    }
}

private suspend fun picacgCatalog(): CategoryCatalog {
    if (!PicacgRepository.signedIn()) {
        return CategoryCatalog(
            source = SiteKey.PICACG,
            groups = picacgGroups(PICACG_FALLBACK_CATEGORIES),
            requiresLogin = true,
            note = "哔咔分类需要登录后加载；点标签进去会先提示登录",
        )
    }
    val categories = try {
        PicacgRepository.source().categories()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        return CategoryCatalog(
            source = SiteKey.PICACG,
            groups = picacgGroups(PICACG_FALLBACK_CATEGORIES),
            note = "分类列表拉取失败（${e.message ?: e.javaClass.simpleName}），先列站点分类名",
        )
    }
    val groups = picacgGroups(categories)
    return if (groups.isEmpty()) {
        CategoryCatalog(
            source = SiteKey.PICACG,
            groups = picacgGroups(PICACG_FALLBACK_CATEGORIES),
            note = "服务端没返回分类，先列站点分类名",
        )
    } else {
        CategoryCatalog(SiteKey.PICACG, groups)
    }
}

// ---------------- 绅士漫画 ----------------

/**
 * 绅士漫画分组（2026-12-16 实抓 `albums-index-cate-<id>.html` 全部 200 有列表）。
 * 父类 5/6/7 已在 `HtmangaEndpoints.categories` 里补齐；PicaComic 的韩漫 19/20/21 已 404，不列。
 */
internal val HTMANGA_CATEGORY_GROUPS: List<CategoryGroup> = listOf(
    "同人誌" to listOf(
        5 to "同人誌",
        1 to "漢化",
        12 to "日語",
        16 to "English",
        2 to "CG畫集",
        22 to "3D漫畫",
        3 to "Cosplay",
    ),
    "單行本" to listOf(
        6 to "單行本",
        9 to "漢化",
        13 to "日語",
        17 to "English",
    ),
    "雜誌&短篇" to listOf(
        7 to "雜誌&短篇",
        10 to "漢化",
        14 to "日語",
        18 to "English",
    ),
    "其他" to listOf(
        37 to "AI圖集",
    ),
).map { (title, items) ->
    CategoryGroup(
        title = title,
        tags = items.map { (id, label) ->
            CategoryTag(label, CategoryTarget.HtmangaCategory(id))
        },
    )
}
