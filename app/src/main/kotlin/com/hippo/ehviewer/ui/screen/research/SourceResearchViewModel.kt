package com.hippo.ehviewer.ui.screen.research

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ehviewer.core.source.search.QueryMapping
import com.ehviewer.core.util.withIOContext
import com.hippo.ehviewer.block.AutoBlockStore
import com.hippo.ehviewer.block.filterAutoBlocked
import com.hippo.ehviewer.jm.JmApi
import com.hippo.ehviewer.jm.JmSearchCode
import com.hippo.ehviewer.jm.toAlbumItem
import com.hippo.ehviewer.ui.common.UiError
import com.hippo.ehviewer.ui.common.toUiError
import com.hippo.ehviewer.util.AppLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch

private const val TAG = "SourceResearch"

/**
 * 统一后的列表卡片。三个源的数据模型差得远，这里只留 UI 真正要画的东西，
 * 外加一份 [payload]（E 的 GalleryInfo / nhentai 的 GalleryItem / hitomi 的 SourceGallery），
 * 点开时据此跳各自详情页。
 */
data class ResearchItem(
    val source: ResearchSource,
    val id: String,
    val title: String,
    val pages: Int,
    val language: String?,
    val payload: Any,
    /** 合集本的话数（目前只有绅士漫画的合集列表条目有）；单本为 null。 */
    val chapterCount: Int? = null,
) {
    /** 两站同 id 不会撞 key。 */
    val key: String get() = "${source.siteKey}:$id"
}

/**
 * 禁漫（jm）在「全部源」结果里的那一段。
 *
 * 不走 [ResearchSource]：那个枚举在 core/common，加一项会牵动 iOS 侧的穷尽 when，
 * 而 iOS 12-10 起停工。所以禁漫单独一个状态，照样并发、照样按段显示。
 */
class JmSearchState {
    var items by mutableStateOf<List<com.hippo.ehviewer.jm.JmApi.AlbumItem>>(emptyList())
        internal set
    var loading by mutableStateOf(false)
        internal set

    /** 第一页失败；只有 items 为空时使用。 */
    var firstError by mutableStateOf<UiError?>(null)
        internal set

    /** 追加下一页失败；已有 items 原样保留。 */
    var pageError by mutableStateOf<UiError?>(null)
        internal set
    var loaded by mutableStateOf(false)
        internal set

    /** 是否已经发起过至少一次请求：切回禁漫视图不自动重拉失败的首屏。 */
    var attempted by mutableStateOf(false)
        internal set

    /** 已加载到第几页（1 基）与还有没有下一页；禁漫也参与滚动到底自动翻页。 */
    var page by mutableIntStateOf(0)
        internal set
    var hasMore by mutableStateOf(false)
        internal set

    /** 已取得的原始条目数（自动屏蔽过滤前）；过滤后仍按原始总量判断是否还有下一页。 */
    internal var rawLoaded = 0

    /** 自动屏蔽把本批页面都滤空、已达单次续取上限但仍有下一页；等用户显式继续。 */
    var pendingContinuation by mutableStateOf(false)
        internal set
    var timedOut by mutableStateOf(false)
        internal set

    /**
     * 首屏按编号查专辑时请求本身失败（网络/接口异常），不是「专辑不存在」。
     * 回退关键词搜索可能为空且 firstError 为 null，顶栏重试要靠它重新尝试编号查询。
     * 新一轮 reset 会清掉。
     */
    var albumLookupFailed by mutableStateOf(false)
        internal set

    /** 「只看禁漫」视图自己的滚动位置。 */
    var scrollIndex by mutableIntStateOf(0)
    var scrollOffset by mutableIntStateOf(0)

    internal var requestId = 0
}

/** 单个源在这次搜索里的状态（列表、页码、滚动位置、映射结果）。 */
class SourceListState(val source: ResearchSource) {
    var items by mutableStateOf<List<ResearchItem>>(emptyList())
        private set
    var loading by mutableStateOf(false)
        internal set

    /** 第一页请求失败；列表为空时展示整段错误。 */
    var firstError by mutableStateOf<UiError?>(null)
        internal set

    /** 后续分页失败；已有列表保留，段尾显示「下一页加载失败」。 */
    var pageError by mutableStateOf<UiError?>(null)
        internal set
    var hasMore by mutableStateOf(false)
        private set
    var loaded by mutableStateOf(false)
        internal set
    var mapping by mutableStateOf<MappedQuery?>(null)
        private set

    /** 这一个源是超时失败（不是普通报错），页面顶部要汇总提示。 */
    var timedOut by mutableStateOf(false)
        internal set

    var page by mutableIntStateOf(0)
        private set

    /** 自动屏蔽把本批页面都滤空、已达单次续取上限但仍有下一页；等用户显式继续。 */
    var pendingContinuation by mutableStateOf(false)
        internal set

    /** 单源视图的滚动位置（每个源独立保留）。 */
    var scrollIndex by mutableIntStateOf(0)
    var scrollOffset by mutableIntStateOf(0)

    internal var requestId = 0
    private var nextUrl: String? = null

    internal fun reset(mapping: MappedQuery) {
        this.mapping = mapping
        items = emptyList()
        page = 0
        hasMore = false
        pendingContinuation = false
        firstError = null
        pageError = null
        loaded = false
        nextUrl = null
        timedOut = false
    }

    internal fun apply(
        reset: Boolean,
        next: List<ResearchItem>,
        more: Boolean,
        url: String? = null,
        page: Int = if (reset) 0 else this.page + 1,
        pendingContinuation: Boolean = false,
    ) {
        // 分页边界/重复触发都会撞同一本：按 site:id 去重，保序，页面 key 也认这个口径
        items = if (reset) dedupeSearchItems(next) else mergeSearchPage(items, next)
        // page 必须对应最后实际取到的页（续取可能一次跨多页，不能固定 +1）。
        this.page = page
        hasMore = more
        nextUrl = url
        this.pendingContinuation = pendingContinuation
        loaded = true
        firstError = null
        pageError = null
        timedOut = false
    }

    internal fun nextPageUrl(): String? = nextUrl
}

/**
 * 换源重搜的页面状态。
 *
 * 每个源各存一份 [SourceListState]，切回原源时列表、页码、筛选和滚动位置都还在
 * （同一次搜索会话内有效，ViewModel 随结果页返回栈保留；进程重启丢弃）。
 * 换源本身按该源当前是否已有 mapping 决定要不要拉第一页，不重置已加载结果。
 * 不写 `Settings.contentSource`，退出本页回原站。
 */
class SourceResearchViewModel(
    val origin: ResearchSource?,
    val query: String,
    /** 搜索页选了单源：只搜这一家，不铺开「全部源」。 */
    private val onlyOrigin: Boolean = false,
    /** 搜索页带进来的排序/筛选：进页面就按它拉，不再等 UI 调 applyFilter。 */
    initialFilter: SearchFilter? = null,
    /** 编辑结果页时保持「只看禁漫」视图。 */
    private val startJmOnly: Boolean = false,
) : ViewModel() {

    var current by mutableStateOf(origin ?: ResearchSource.EH)
        private set

    private val states = ResearchSource.entries.associateWith { SourceListState(it) }

    /** 「全部源」聚合视图：一次把五家都拉一遍，结果按源分段显示。 */
    var showAll by mutableStateOf(false)
        private set

    /** 顶栏点了「禁漫」：只看禁漫这一段，和 [showAll] / 单源互斥。 */
    var showJmOnly by mutableStateOf(false)
        private set
    private val jobs = mutableMapOf<ResearchSource, Job>()
    private var jmJob: Job? = null

    /** 禁漫那一段（见 [JmSearchState]）。 */
    val jm = JmSearchState()

    /** 「全部源」折叠的「其他来源」是否展开；重新加载不清掉。 */
    var otherSourcesExpanded by mutableStateOf(false)

    /** 「全部源」视图自己的滚动位置。 */
    var allScrollIndex by mutableIntStateOf(0)
    var allScrollOffset by mutableIntStateOf(0)

    /**
     * 搜索页这边的排序/筛选（用户 12-13 要的那套「目标 → 排序/筛选」）。
     *
     * 只影响请求参数，不影响源的选择：选了哪个源由 [current] / [showAll] 决定。
     * UI 改了筛选就调 [applyFilter]，这里会把已有结果清掉重拉，避免新旧参数混在一页里。
     */
    var filter by mutableStateOf<SearchFilter?>(initialFilter)
        private set

    private var started = false

    /** 页面每次进入组合只启动一次：从详情/阅读器返回不重跑加载、不丢已取结果。 */
    fun stateOf(source: ResearchSource = current): SourceListState = states.getValue(source)

    /** 页面每次进入组合只启动一次：从详情/阅读器返回不重跑加载、不丢已取结果。 */
    fun ensureStarted() {
        if (started) return
        started = true
        when {
            startJmOnly -> {
                showAll = false
                showJmOnly = true
                if (!jm.attempted && !jm.loading) loadJm()
            }
            onlyOrigin -> loadOnly()
            else -> loadAll()
        }
    }

    /** 应用新的排序/筛选：全部已加载的段都重置，按新参数重拉。 */
    fun applyFilter(newFilter: SearchFilter) {
        filter = newFilter
        when {
            showJmOnly -> if (!jm.loading) loadJm()
            showAll -> {
                ResearchSource.entries.forEach { load(it, reset = true) }
                if (!jm.loading) loadJm()
            }
            else -> load(current, reset = true)
        }
    }

    /** 清除当前搜索的排序/筛选，保留关键词和目标。 */
    fun clearFilters() {
        if (filter == null) return
        filter = null
        when {
            showJmOnly -> if (!jm.loading) loadJm()
            showAll -> {
                ResearchSource.entries.forEach { load(it, reset = true) }
                if (!jm.loading) loadJm()
            }
            else -> load(current, reset = true)
        }
    }

    /** 有源超时了（页面顶部提示一句，不挡住其它源的结果）。 */
    val timeoutNotice: String?
        get() {
            val names = ResearchSource.entries
                .filter { stateOf(it).timedOut }
                .map { it.displayName }
                .toMutableList()
            if (jm.timedOut) names.add("禁漫")
            return names.takeIf { it.isNotEmpty() }?.joinToString("、")?.let { "$it 超时，其它源结果照常显示" }
        }

    fun ensureLoaded() {
        if (stateOf(current).mapping != null) return
        load(current, reset = true)
    }

    /** 只搜当前这一个源（搜索页目标选单源时走这条）；已有 mapping 不重置。 */
    fun loadOnly() {
        showAll = false
        showJmOnly = false
        if (stateOf(current).mapping == null) load(current, reset = true)
    }

    /** 点「全部」：五个源各自按需拉第一页；已有结果/失败状态原样保留，不重拉。 */
    fun loadAll() {
        showAll = true
        showJmOnly = false
        ResearchSource.entries.forEach { source ->
            if (stateOf(source).mapping == null) load(source, reset = true)
        }
        if (!jm.attempted && !jm.loading) loadJm()
    }

    /** 禁漫第一页（重置，用户明确重试时用）。 */
    fun loadJm() = loadJmPage(page = 1, reset = true)

    /** 禁漫翻页：滚动到底时调，和五个源互不阻塞；分页失败后不自动重发。 */
    fun loadMoreJm() {
        if (!shouldAutoLoadMore(
                jm.loaded,
                jm.loading,
                jm.hasMore,
                jm.pageError?.message,
                canSearch = true,
                pendingContinuation = jm.pendingContinuation,
            )
        ) {
            return
        }
        loadJmPage(page = jm.page + 1, reset = false)
    }

    /** 禁漫自动屏蔽续取到上限后，点「继续加载」从保留的页码取下一批（仍最多 4 页）。 */
    fun continuePendingJm() {
        if (!jm.pendingContinuation || jm.loading) return
        loadJmPage(page = jm.page + 1, reset = false)
    }

    /** 点段尾「重试本页」：只重发失败的那一页。 */
    fun retryFailedPageJm() {
        if (!shouldRetryFailedPage(jm.loaded, jm.loading, jm.items.isNotEmpty(), jm.pageError?.message)) return
        loadJmPage(page = jm.page + 1, reset = false)
    }

    private fun loadJmPage(page: Int, reset: Boolean) {
        if (!reset && jm.loading) return
        if (reset) {
            jmJob?.cancel()
            jm.items = emptyList()
            jm.page = 0
            jm.hasMore = false
            jm.rawLoaded = 0
            jm.pendingContinuation = false
            jm.loaded = false
            jm.firstError = null
            jm.pageError = null
            jm.timedOut = false
            jm.albumLookupFailed = false
        }
        val token = ++jm.requestId
        jm.attempted = true
        jm.loading = true
        if (!reset) jm.pageError = null
        val queryText = query
        val order = filter?.sort?.takeIf { it.isNotBlank() } ?: JmApi.ORDER_LATEST
        jmJob = viewModelScope.launch {
            try {
                if (reset) {
                    resolveJmAlbumByCode(token)?.let { item ->
                        if (token != jm.requestId) return@launch
                        jm.items = listOf(item)
                        jm.page = 1
                        jm.hasMore = false
                        jm.pendingContinuation = false
                        jm.loaded = true
                        jm.timedOut = false
                        jm.firstError = null
                        jm.pageError = null
                        AppLog.i(TAG, "jm album id=${item.albumId} resolved")
                        return@launch
                    }
                    if (token != jm.requestId) return@launch
                }
                val priorRawLoaded = if (reset) 0 else jm.rawLoaded
                val outcome = withIOContext {
                    fetchJmWithContinuation(
                        startPage = page,
                        alreadyRawLoaded = priorRawLoaded,
                        rules = AutoBlockStore.snapshot(),
                        fetch = { currentPage ->
                            JmApi.list(
                                page = currentPage,
                                order = order,
                                query = queryText,
                            )
                        },
                    )
                }
                if (token != jm.requestId) return@launch
                val visibleContent = outcome.items
                jm.rawLoaded = outcome.rawLoaded
                jm.items = if (reset) {
                    visibleContent.distinctBy { it.albumId }
                } else {
                    val seen = jm.items.mapTo(HashSet()) { it.albumId }
                    jm.items + visibleContent.filter { seen.add(it.albumId) }
                }
                jm.page = outcome.page
                jm.hasMore = outcome.hasMore
                jm.pendingContinuation = outcome.pendingContinuation
                jm.loaded = true
                jm.firstError = null
                jm.pageError = null
                jm.timedOut = false
                AppLog.i(TAG, "jm page ${outcome.page} loaded raw=${outcome.rawLoaded} visible=${visibleContent.size} more=${outcome.hasMore}")
            } catch (e: TimeoutCancellationException) {
                if (token != jm.requestId) return@launch
                val error = UiError("禁漫超时（8s），其它源照常")
                if (errorIsFirstPage(reset)) {
                    jm.firstError = error
                    jm.loaded = false
                } else {
                    jm.pageError = error
                }
                jm.timedOut = true
                AppLog.w(TAG, "jm page $page timeout")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                if (token != jm.requestId) return@launch
                val error = e.toUiError(e.message?.takeIf { it.isNotBlank() } ?: "禁漫搜索失败")
                if (errorIsFirstPage(reset)) {
                    jm.firstError = error
                    jm.loaded = false
                } else {
                    jm.pageError = error
                }
                AppLog.w(TAG, "jm fetch failed", e)
            } finally {
                if (token == jm.requestId) jm.loading = false
            }
        }
    }

    /**
     * 「全部源」里搜编号时禁漫这一段先按专辑 id 查详情，查到就出这一张卡。
     *
     * 查不到（专辑不存在 / 接口失败）返回 null，由调用方回退普通关键词搜索——
     * 纯数字不一定是禁漫编号，不能因为查不到专辑就直接判「没找到」。
     */
    private suspend fun resolveJmAlbumByCode(token: Int): JmApi.AlbumItem? {
        val albumId = JmSearchCode.albumIdForUnifiedSearch(query) ?: return null
        val album = try {
            withIOContext { JmApi.album(albumId) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            if (token == jm.requestId) jm.albumLookupFailed = true
            AppLog.w(TAG, "jm album $albumId lookup failed: ${e.message}")
            return null
        }
        val item = album.toAlbumItem()
        val visible = filterAutoBlocked(
            listOf(item),
            AutoBlockStore.snapshot(),
            title = { it.name },
            tags = { emptyList() },
        )
        return visible.firstOrNull()?.takeIf { it.albumId == albumId && !JmApi.run { it.isPlaceholder() } }
    }

    fun showSingle(source: ResearchSource = current) {
        showAll = false
        showJmOnly = false
        if (source != current) {
            current = source
        }
        if (shouldLoadOnSwitch(stateOf(source).mapping != null, stateOf(source).loading)) {
            load(source, reset = true)
        }
    }

    /** 顶栏点「禁漫」：只看禁漫，已有结果/失败状态原样展示，第一次才拉。 */
    fun switchToJm() {
        showAll = false
        showJmOnly = true
        if (!jm.attempted && !jm.loading) loadJm()
    }

    /** 聚合视图里某个源失败，单独重拉这一家第一页。 */
    fun reload(source: ResearchSource) = load(source, reset = true)

    /** 禁漫第一页失败时单独重试（不动其它源）。 */
    fun reloadJm() {
        if (!jm.loading) loadJm()
    }

    /**
     * 换源：不做跨源 500ms 去抖（那样快速点两个合法源会整个吞掉）。
     * 每个源各有独立状态，切走再回来不丢；只对从没发过请求的源发起加载。
     */
    fun switchTo(source: ResearchSource) {
        showAll = false
        showJmOnly = false
        current = source
        if (shouldLoadOnSwitch(stateOf(source).mapping != null, stateOf(source).loading)) {
            load(source, reset = true)
        }
    }

    /** 顶栏刷新/重试：只重发当前视图涉及的源；有分页失败时只重试失败页。 */
    fun retry() {
        if (showJmOnly) {
            if (jm.loading) return
            if (jm.items.isNotEmpty() && jm.pageError != null) retryFailedPageJm() else loadJm()
            return
        }
        if (!showAll) {
            val state = stateOf(current)
            if (state.loading) return
            if (state.items.isNotEmpty() && state.pageError != null) {
                retryFailedPage(current)
            } else {
                load(current, reset = true)
            }
            return
        }
        ResearchSource.entries.forEach { source ->
            val state = stateOf(source)
            if (state.loading) return@forEach
            when {
                state.firstError != null || state.mapping == null -> load(source, reset = true)
                state.items.isNotEmpty() && state.pageError != null -> retryFailedPage(source)
            }
        }
        if (!jm.loading) {
            when {
                jm.items.isNotEmpty() && jm.pageError != null -> retryFailedPageJm()
                shouldRetryJmOnAllRetry(jm.firstError?.message, jm.attempted, jm.albumLookupFailed) -> loadJm()
            }
        }
    }

    fun loadMore() = loadMore(current)

    /** 聚合视图里每一段各自到底各自翻页，互不阻塞；分页失败后等用户明确重试。 */
    fun loadMore(source: ResearchSource) {
        val state = stateOf(source)
        if (!shouldAutoLoadMore(
                loaded = state.loaded,
                loading = state.loading,
                hasMore = state.hasMore,
                pageError = state.pageError?.message,
                canSearch = state.mapping?.canSearch == true,
                pendingContinuation = state.pendingContinuation,
            )
        ) {
            return
        }
        load(source, reset = false)
    }

    /** 自动屏蔽续取到上限后，点「继续加载」从保留的游标取下一批（仍最多 4 页）。 */
    fun continuePending(source: ResearchSource) {
        val state = stateOf(source)
        if (!state.pendingContinuation || state.loading) return
        load(source, reset = false)
    }

    /** 点段尾「重试本页」：只重发失败的那一页，不重置已加载内容。 */
    fun retryFailedPage(source: ResearchSource) {
        val state = stateOf(source)
        if (!shouldRetryFailedPage(state.loaded, state.loading, state.items.isNotEmpty(), state.pageError?.message)) return
        load(source, reset = false)
    }

    private fun load(source: ResearchSource, reset: Boolean) {
        val state = stateOf(source)
        if (reset) {
            jobs[source]?.cancel()
        } else if (!state.loaded) {
            return
        }
        if (!reset && state.loading) return

        if (reset) {
            val mapping = QueryMapping.map(query, source, origin)
            state.reset(mapping)
            if (!mapping.canSearch) {
                // 不支持就不发请求：绝不拿空列表冒充「没找到」；同时让旧请求作废
                state.requestId += 1
                state.loaded = true
                state.loading = false
                return
            }
        }

        val token = ++state.requestId
        state.loading = true
        if (!reset) state.pageError = null
        jobs[source] = viewModelScope.launch {
            try {
                withIOContext { fetch(source, state, reset, token) }
            } catch (e: TimeoutCancellationException) {
                if (token != state.requestId) return@launch
                // 超时只让这一段失败，别的源照常；分页超时保留已有结果
                val error = UiError("${source.displayName} 超时（8s），其它源照常")
                if (errorIsFirstPage(reset)) {
                    state.firstError = error
                    state.loaded = false
                } else {
                    state.pageError = error
                }
                state.timedOut = true
                AppLog.w(TAG, "$source page timeout")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                if (token != state.requestId) return@launch
                val error = e.toUiError(sourceErrorText(source, e))
                if (errorIsFirstPage(reset)) {
                    state.firstError = error
                    state.loaded = false
                } else {
                    state.pageError = error
                }
                AppLog.w(TAG, "$source fetch failed", e)
            } finally {
                if (token == state.requestId) state.loading = false
            }
        }
    }

    /** 取一页交给 [SourceSearchApi]：换源页和「搜全部」页共用同一份单源取数代码。 */
    private suspend fun fetch(source: ResearchSource, state: SourceListState, reset: Boolean, token: Int) {
        val mapping = state.mapping ?: return
        val startPage = if (reset) 0 else state.page + 1
        val startNextUrl = if (reset) null else state.nextPageUrl()
        val outcome = fetchResearchWithContinuation(startPage, startNextUrl) { page, nextUrl ->
            SourceSearchApi.default.fetchPage(source, mapping, page, nextUrl, filter)
        }
        // 过滤/重搜/取消后旧请求回来也不许覆盖新状态
        if (token != state.requestId) return
        state.apply(
            reset = reset,
            next = outcome.items,
            more = outcome.hasMore,
            url = outcome.nextUrl,
            page = outcome.page,
            pendingContinuation = outcome.pendingContinuation,
        )
        AppLog.i(TAG, "$source page ${outcome.page} loaded ${outcome.items.size} more=${outcome.hasMore} pending=${outcome.pendingContinuation}")
    }
}
