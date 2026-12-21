package com.hippo.ehviewer.ui.screen.research

import com.ehviewer.core.model.SiteKey
import com.ehviewer.core.source.QueryMode
import com.ehviewer.core.source.SourceGallery
import com.ehviewer.core.source.SourceQuery
import com.ehviewer.core.source.search.QueryMapping
import com.hippo.ehviewer.block.AutoBlockMatcher
import com.hippo.ehviewer.block.AutoBlockStore
import com.hippo.ehviewer.block.filterAutoBlocked
import com.hippo.ehviewer.client.EhEngine
import com.hippo.ehviewer.client.data.ListUrlBuilder
import com.hippo.ehviewer.client.data.ListUrlBuilder.Companion.MODE_NORMAL
import com.hippo.ehviewer.hitomi.HitomiRepository
import com.hippo.ehviewer.hitomi.hitomiErrorText
import com.hippo.ehviewer.htmanga.HtmangaRepository
import com.hippo.ehviewer.htmanga.htmangaErrorText
import com.hippo.ehviewer.nhentai.NhentaiApi
import com.hippo.ehviewer.picacg.PicacgRepository
import com.hippo.ehviewer.picacg.picacgErrorText
import com.hippo.ehviewer.ui.main.AdvanceTable
import com.hippo.ehviewer.util.AppLog
import com.hippo.ehviewer.util.LogPolicy
import io.ktor.http.URLBuilder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeout

/** 单源一页搜索结果。`page` 是 0 基页号，[nextUrl] 只给 E 站这种拿 URL 翻页的源用。 */
data class SourceSearchPage(
    val source: ResearchSource,
    val items: List<ResearchItem>,
    val hasMore: Boolean,
    val nextUrl: String? = null,
    val page: Int = 0,
)

/** 「单源取一页」的缝：生产各源自己实现，单测塞假的。 */
interface SourceSearchHandler {
    /**
     * @param filter 搜索页选的目标/排序/筛选；null 表示按默认（换源重搜那套行为不变）。
     * 每个源自己决定哪几项有用——不支持的项直接忽略，不要报错（比如绅士漫画没有排序）。
     */
    suspend fun fetch(
        mapping: MappedQuery,
        page: Int,
        nextUrl: String?,
        filter: SearchFilter?,
    ): SourceSearchPage
}

/**
 * 全源搜索里一个源的结局。
 *
 * [page] 和 [error] 二选一：有结果就没错误，失败就只有错误文案（文案口径和换源页一致）。
 * 支持不了的查询（比如 E 站不认的语法）给一页空结果，不是错误——页面要能区分「没搜到」和「搜挂了」。
 */
data class SourceSearchOutcome(
    val source: ResearchSource,
    val page: SourceSearchPage? = null,
    val error: String? = null,
    /** 这一个源是自己超时了（不是请求失败）——页面顶部要单独提示一句「某源超时，其它源照常」。 */
    val timedOut: Boolean = false,
) {
    val items: List<ResearchItem> get() = page?.items.orEmpty()
}

/**
 * 一个搜索框搜全部源的后端。
 *
 * 三件事在这里收口，页面只管画：
 * 1. **每源一个 job**：`supervisorScope` + `async`，一家抛异常不影响别家（异常在 async 内就地转成
 *    [SourceSearchOutcome.error]）；
 * 2. **E 站限流**：并发的 EH 请求共用一个 [Semaphore]，上限默认 3，超了排队而不是打出 509；
 *    失败（非取消）退避 [retryDelayMs] 毫秒后重试一次，还失败就交给上层显示错误；
 * 3. **不串味**：结果 key 用 `"$siteKey:$id"`（见 [ResearchItem.key]），两站同 id 也是两条。
 *
 * 换源页（[SourceResearchViewModel]）和新的「搜全部」页面都走这一份取数代码，不再各写一遍。
 */
class SourceSearchApi internal constructor(
    private val handlers: Map<ResearchSource, SourceSearchHandler>,
    ehParallelism: Int = 3,
    private val retryDelayMs: Long = 700L,
    /** 单源超时：一个源卡住只让它那一段空着，别的源照常出结果。 */
    private val timeoutMs: Long = 8_000L,
) {

    private val ehLimiter = Semaphore(ehParallelism)

    /** 取某个源的一页。[page] 从 0 开始；翻页时把上一页的 [SourceSearchPage.nextUrl] 带回来。 */
    suspend fun fetchPage(
        source: ResearchSource,
        mapping: MappedQuery,
        page: Int,
        nextUrl: String? = null,
        filter: SearchFilter? = null,
    ): SourceSearchPage {
        val handler = handlers[source] ?: error("$source 没有注册搜索实现")
        // 请求参数留一行日志：搜索页换了排序，日志里能直接看到发出去的是什么，
        // 不用靠猜「是不是 UI 没把值传下来」
        AppLog.i(
            "SourceSearch",
            "fetch ${source.name} page=$page sort=${filter?.sort ?: "-"} " +
                "lang=${filter?.language ?: "-"} cats=${filter?.categories?.size ?: 0}",
        )
        // 每个源各记一条耗时：排查「某个源把整页拖慢」时，直接看这行谁慢，不用猜
        val startedAt = System.nanoTime()
        var outcome = "ok"
        try {
            if (source != ResearchSource.EH) {
                return withTimeout(timeoutMs) { handler.fetch(mapping, page, nextUrl, filter) }
            }
            return ehLimiter.withPermit {
                // 超时要包住「整条 EH 链路」（含一次退避重试），否则卡在重试里仍然是无限等
                withTimeout(timeoutMs) {
                    try {
                        handler.fetch(mapping, page, nextUrl, filter)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (first: Throwable) {
                        // E 站偶发 509/连接重置，等一会儿重一次就够；再退避下去用户已经走了
                        delay(retryDelayMs)
                        handler.fetch(mapping, page, nextUrl, filter)
                    }
                }
            }
        } catch (e: TimeoutCancellationException) {
            outcome = "TIMEOUT"
            throw e
        } catch (e: CancellationException) {
            outcome = "CANCELLED"
            throw e
        } catch (e: Throwable) {
            outcome = "FAIL ${e.javaClass.simpleName}"
            throw e
        } finally {
            AppLog.i(
                "SourceSearch",
                "${source.name} done ${(System.nanoTime() - startedAt) / 1_000_000}ms $outcome",
            )
        }
    }

    /**
     * 搜索页的统一入口：传 [SearchFilter] + 关键词，拿一页结果。
     *
     * UI 只需要这两个参数，不用知道每个源的排序值是 `mr` 还是 `popular-today`，
     * 也不用拼 URL。翻页时把上一页的 `nextUrl` 带回来（E 站用）。
     */
    suspend fun search(
        filter: SearchFilter,
        query: String,
        page: Int = 0,
        nextUrl: String? = null,
    ): SourceSearchPage {
        val source = researchSourceOfSiteKey(filter.target.ifEmpty { SiteKey.EH }) ?: ResearchSource.EH
        val mapping = QueryMapping.map(query, source, source)
        return fetchPage(source, mapping, page, nextUrl, filter)
    }

    /**
     * 一个查询并发打所有源（默认五家），返回顺序与 [sources] 一致。
     *
     * 单源失败只记在该源的 outcome 里；全部失败也不会抛给调用方。
     */
    suspend fun searchAll(
        query: String,
        origin: ResearchSource,
        sources: List<ResearchSource> = ResearchSource.entries,
        filter: SearchFilter? = null,
    ): List<SourceSearchOutcome> = supervisorScope {
        sources.map { source ->
            async {
                val mapping = QueryMapping.map(query, source, origin)
                if (!mapping.canSearch) {
                    // 不支持就不发请求：给一页空结果，绝不当成「网络错误」
                    return@async SourceSearchOutcome(
                        source = source,
                        page = SourceSearchPage(source = source, items = emptyList(), hasMore = false),
                    )
                }
                try {
                    SourceSearchOutcome(source = source, page = fetchPage(source, mapping, page = 0, filter = filter))
                } catch (e: TimeoutCancellationException) {
                    // 只让这一段失败，别把整页拖死
                    SourceSearchOutcome(
                        source = source,
                        error = "${source.displayName} 超时（${timeoutMs / 1000}s），其它源照常",
                        timedOut = true,
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    SourceSearchOutcome(source = source, error = sourceErrorText(source, e))
                }
            }
        }.awaitAll()
    }

    companion object {
        /** 生产用的一份（handler 都是无状态的）。 */
        val default: SourceSearchApi by lazy { SourceSearchApi(defaultHandlers()) }
    }
}

/** 各源错误文案口径：和研究页原来那套完全一致，别在这里另起一套。 */
fun sourceErrorText(source: ResearchSource, error: Throwable): String = when (source) {
    ResearchSource.EH -> error.message?.takeIf { it.isNotBlank() } ?: "E-Hentai 搜索失败"
    ResearchSource.NHENTAI -> error.message?.takeIf { it.isNotBlank() } ?: "nhentai 搜索失败"
    ResearchSource.HITOMI -> hitomiErrorText(error)
    ResearchSource.HTMANGA -> htmangaErrorText(error)
    ResearchSource.PICACG -> picacgErrorText(error)
}

private const val SEARCH_PAGE_SIZE = 25

/**
 * 把搜索页的筛选翻译成 [ListUrlBuilder] 的字段。
 *
 * 单独抽出来是为了能单测：`build()` 会去读 Android 全局设置（域名/登录态），
 * 纯 JVM 测试里跑不了；而「UI 的值有没有落到字段上」正是最容易出错的一段。
 * 字段 → URL 参数（`f_cats` / `f_srdd` / `f_spf` / `f_spt` / `f_sto`）由既有的
 * [ListUrlBuilder] 负责，那个每个列表页都在用。
 */
internal fun ehSearchUrlBuilder(text: String, filter: SearchFilter?): ListUrlBuilder {
    val language = filter?.language?.trim().orEmpty()
    val index = SearchFilterOptions.ehLanguageIndex(language)
    // 「日文」在 S_LANG_TAGS 里没有（那张表是给画廊语言识别用的），查表得 -1；
    // 直接当没选会把筛选静默丢掉，这里改把 language:japanese 拼进关键词（E 站搜索认）。
    val prefixInKeyword = index < 0 && language in SearchFilterOptions.LANGUAGE_TAGS
    return ListUrlBuilder(
        mode = MODE_NORMAL,
        keyword = if (prefixInKeyword) "language:$language $text".trim() else text,
        category = SearchFilterOptions.ehCategoryMask(filter?.categories.orEmpty()),
        language = index,
        minRating = filter?.minStars ?: -1,
        pageFrom = filter?.pagesFrom ?: -1,
        pageTo = filter?.pagesTo ?: -1,
        // 「浏览已删除的画廊」在 E 站就是 advanced search 的 f_sto
        advanceSearch = if (filter?.includeDeleted == true) AdvanceTable.STO else -1,
    )
}

/** E 站搜索 URL 的唯一拼装点（真机 logcat 里有 `EH url=` 一行可对）。 */
internal fun ehSearchUrl(text: String, filter: SearchFilter?): String = ehSearchUrlBuilder(text, filter).build()

/**
 * E 站翻页 URL：在原始搜索 URL（保留筛选、语言、高级搜索参数）上追加 `next=<token>`。
 *
 * 解析器给的 `result.next` 只是数字分页 token（如 `4320968`），不是可直接请求的 URL；
 * 直接交给 [EhEngine.getGalleryList] 会被当成 `http://4320968`，被 Android 明文策略拦掉。
 */
internal fun ehNextPageUrl(baseUrl: String, nextToken: String): String {
    val token = nextToken.trim()
    if (token.isEmpty()) return baseUrl
    return URLBuilder(baseUrl).apply {
        parameters.remove("next")
        parameters.append("next", token)
    }.buildString()
}

/**
 * nhentai 搜索查询：语言是查询语法里的 `language:<tag>` 前缀，不是独立参数。
 *
 * 选中文就发 `language:chinese love`。只拼 [SearchFilterOptions.LANGUAGE_TAGS] 里的值；
 * 用户自己已经写了 `language:` 就不重复加。
 */
internal fun nhentaiSearchQuery(text: String, language: String?): String {
    val tag = language?.trim().orEmpty()
    if (tag !in SearchFilterOptions.LANGUAGE_TAGS) return text
    if ("language:" in text) return text
    return "language:$tag $text".trim()
}

private fun defaultHandlers(): Map<ResearchSource, SourceSearchHandler> = mapOf(
    ResearchSource.EH to EhSearchHandler,
    ResearchSource.NHENTAI to NhentaiSearchHandler,
    ResearchSource.HITOMI to HitomiSearchHandler,
    ResearchSource.HTMANGA to HtmangaSearchHandler,
    ResearchSource.PICACG to PicacgSearchHandler,
)

private object EhSearchHandler : SourceSearchHandler {
    override suspend fun fetch(
        mapping: MappedQuery,
        page: Int,
        nextUrl: String?,
        filter: SearchFilter?,
    ): SourceSearchPage {
        // 第一页按原查询 + 筛选构造；后续页用上一页给出的完整 URL（里面带 next token）。
        // 页面结果里的 next 是数字 token，必须回到原查询 URL 上追加 next=，不能当 URL 直接请求。
        val baseUrl = ehSearchUrl(mapping.text, filter)
        val url = when {
            nextUrl.isNullOrBlank() -> baseUrl
            nextUrl.startsWith("http://") || nextUrl.startsWith("https://") -> nextUrl
            // 兜底：调用方若把裸 token 当 nextUrl 传进来，也按原查询 URL 补成合法地址。
            else -> ehNextPageUrl(baseUrl, nextUrl)
        }
        // 只留来源和长度+短哈希，不把 f_search 搜索词/查询参数写进日志
        AppLog.i("SourceSearch", "EH ${LogPolicy.originOf(baseUrl)} url=${LogPolicy.digest(url)}")
        // E 站列表在 getGalleryList 里已按同一份自动屏蔽规则过滤，这里不再重复过滤。
        val result = EhEngine.getGalleryList(url)
        val items = result.galleryInfoList.map { info ->
            ResearchItem(
                source = ResearchSource.EH,
                id = info.gid.toString(),
                title = info.title ?: info.titleJpn.orEmpty(),
                pages = info.pages,
                language = info.simpleLanguage,
                payload = info,
            )
        }
        val nextToken = result.next?.trim()?.takeIf { it.isNotEmpty() }
        return SourceSearchPage(
            source = ResearchSource.EH,
            items = items,
            hasMore = nextToken != null,
            nextUrl = nextToken?.let { ehNextPageUrl(baseUrl, it) },
            page = page,
        )
    }
}

private object NhentaiSearchHandler : SourceSearchHandler {
    override suspend fun fetch(
        mapping: MappedQuery,
        page: Int,
        nextUrl: String?,
        filter: SearchFilter?,
    ): SourceSearchPage {
        // 统一 0 基页号，nhentai 接口是 1 基
        val apiPage = page + 1
        // v2 接口直接吃 popular-today / popular-week / popular-month（2026-12-13 实测）
        val query = nhentaiSearchQuery(mapping.text, filter?.language)
        AppLog.i(
            "SourceSearch",
            "NHENTAI query=${LogPolicy.digest(query)} sort=${filter?.sort ?: NhentaiApi.SORT_DATE}",
        )
        val paged = NhentaiApi.search(query, apiPage, sort = filter?.sort ?: NhentaiApi.SORT_DATE)
        // nhentai 列表只有标题，没有标签数据：标签规则在这里不命中。
        val visible = filterAutoBlocked(
            paged.result,
            AutoBlockStore.snapshot(),
            title = { it.title },
            tags = { emptyList() },
        )
        val items = visible.map { item ->
            ResearchItem(
                source = ResearchSource.NHENTAI,
                id = item.id.toString(),
                title = item.title,
                pages = item.num_pages,
                language = null,
                payload = item,
            )
        }
        return SourceSearchPage(
            source = ResearchSource.NHENTAI,
            items = items,
            hasMore = apiPage < paged.num_pages,
            page = page,
        )
    }
}

private object HitomiSearchHandler : SourceSearchHandler {
    override suspend fun fetch(
        mapping: MappedQuery,
        page: Int,
        nextUrl: String?,
        filter: SearchFilter?,
    ): SourceSearchPage {
        val result = HitomiRepository.source().list(
            SourceQuery(
                mode = QueryMode.SEARCH,
                text = mapping.text,
                language = filter?.language?.takeIf { it.isNotBlank() } ?: "all",
                page = page,
                pageSize = SEARCH_PAGE_SIZE,
            ),
        )
        val visible = filterAutoBlocked(
            result.galleries,
            AutoBlockStore.snapshot(),
            title = { it.title },
            tags = { AutoBlockMatcher.tagStrings(it.tags) },
        )
        val items = visible.map { gallery: SourceGallery ->
            ResearchItem(
                source = ResearchSource.HITOMI,
                id = gallery.id,
                title = gallery.title,
                pages = gallery.pageCount,
                language = gallery.language,
                payload = gallery,
            )
        }
        return SourceSearchPage(
            source = ResearchSource.HITOMI,
            items = items,
            hasMore = result.hasMore,
            page = page,
        )
    }
}

private object HtmangaSearchHandler : SourceSearchHandler {
    override suspend fun fetch(
        mapping: MappedQuery,
        page: Int,
        nextUrl: String?,
        filter: SearchFilter?,
    ): SourceSearchPage {
        // 绅士漫画没有排序、没有语言筛选：filter 里的东西一律忽略（UI 对这根源不显示筛选区）
        val result = HtmangaRepository.list(
            SourceQuery(mode = QueryMode.SEARCH, text = mapping.text, page = page, pageSize = SEARCH_PAGE_SIZE),
        )
        // 合集列表只给「N 话」，这里限时补一次总页数；没补到就留 pages=0 + chapterCount，UI 显示话数
        val galleries = HtmangaRepository.enrichCollectionPages(result.galleries)
        // 绅士漫画列表没有标签，不为了标签规则额外请求详情；标题规则照常生效。
        val visible = filterAutoBlocked(
            galleries,
            AutoBlockStore.snapshot(),
            title = { it.title },
            tags = { emptyList() },
        )
        val items = visible.map { gallery ->
            ResearchItem(
                source = ResearchSource.HTMANGA,
                id = gallery.id,
                title = gallery.title,
                pages = gallery.pageCount,
                language = gallery.language,
                payload = gallery,
                chapterCount = gallery.chapterCount,
            )
        }
        return SourceSearchPage(
            source = ResearchSource.HTMANGA,
            items = items,
            hasMore = result.hasMore,
            page = page,
        )
    }
}

private object PicacgSearchHandler : SourceSearchHandler {
    override suspend fun fetch(
        mapping: MappedQuery,
        page: Int,
        nextUrl: String?,
        filter: SearchFilter?,
    ): SourceSearchPage {
        // 没登录时 source 会抛 Unauthorized，文案由 picacgErrorText 给「去登录」那句
        // 排序是源实例级参数：搜索页选了别的排序要临时造一个源，别改全局那个
        val result = PicacgRepository.sourceForSort(filter?.sort).list(
            SourceQuery(mode = QueryMode.SEARCH, text = mapping.text, page = page, pageSize = SEARCH_PAGE_SIZE),
        )
        val visible = filterAutoBlocked(
            result.galleries,
            AutoBlockStore.snapshot(),
            title = { it.title },
            tags = { AutoBlockMatcher.tagStrings(it.tags) },
        )
        val items = visible.map { gallery ->
            ResearchItem(
                source = ResearchSource.PICACG,
                id = gallery.id,
                title = gallery.title,
                pages = gallery.pageCount,
                language = gallery.language,
                payload = gallery,
            )
        }
        return SourceSearchPage(
            source = ResearchSource.PICACG,
            items = items,
            hasMore = result.hasMore,
            page = page,
        )
    }
}

/**
 * 分页合并：按 `site:id` 去重、**保留首次出现的顺序**。
 *
 * 两个场景都会撞：分页边界上同一本既在上页末尾又在下页开头；同一个查询被触发两次，
 * 第二页和已有的第一批重叠。页面上的 key 也是这个口径，所以这里直接用 [ResearchItem.key]。
 */
fun mergeSearchPage(existing: List<ResearchItem>, next: List<ResearchItem>): List<ResearchItem> {
    if (next.isEmpty()) return existing
    if (existing.isEmpty()) return dedupeSearchItems(next)
    val seen = HashSet<String>(existing.size + next.size)
    existing.forEach { seen.add(it.key) }
    val merged = ArrayList<ResearchItem>(existing.size + next.size)
    merged.addAll(existing)
    next.forEach { item ->
        if (seen.add(item.key)) merged.add(item)
    }
    return merged
}

/** 一页内部的去重（源站自己也可能在同一页里重复给同一本）。 */
fun dedupeSearchItems(items: List<ResearchItem>): List<ResearchItem> {
    if (items.size < 2) return items
    val seen = HashSet<String>(items.size)
    return items.filter { seen.add(it.key) }
}
