package com.hippo.ehviewer.ui.screen.htmanga

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ehviewer.core.source.QueryMode
import com.ehviewer.core.source.SourceGallery
import com.ehviewer.core.source.SourceQuery
import com.ehviewer.core.source.SourceTag
import com.hippo.ehviewer.block.AutoBlockStore
import com.hippo.ehviewer.htmanga.HtmangaRepository
import com.hippo.ehviewer.htmanga.htmangaErrorText
import com.hippo.ehviewer.htmanga.mergeCollectionPages
import com.hippo.ehviewer.ui.common.AutoBlockFeed
import com.hippo.ehviewer.ui.common.UiError
import com.hippo.ehviewer.ui.common.shouldContinueAfterFilteredPage
import com.hippo.ehviewer.ui.common.shouldContinueFromCurrentList
import com.hippo.ehviewer.ui.common.toUiError
import com.hippo.ehviewer.ui.screen.htmangaAutoBlockTags
import com.hippo.ehviewer.ui.screen.htmangaAutoBlockTitle
import com.hippo.ehviewer.util.AppLog
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private const val TAG = "HtmangaList"
private const val COLLECTION_ENRICH_WAIT_MS = 10_000L

/**
 * 列表分页合并：按作品 id 去重（保留首次出现的位置）。
 * wnacg 翻页是 offset 分页，两次请求之间若站点有新投稿，上一页末尾会重复出现在下一页开头；
 * 未去重会让 LazyVerticalGrid 的 key = { it.id } 冲突直接崩（12-17 00:54:45，key 414077）。
 */
internal fun mergeHtmangaPage(
    current: List<SourceGallery>,
    incoming: List<SourceGallery>,
    reset: Boolean,
): List<SourceGallery> = (if (reset) incoming else current + incoming).distinctBy { it.id }

/**
 * 列表请求代次门：reload/切换条件后旧请求即使晚到也不能改列表或清掉新请求的 loading。
 * [begin] 开新代次并接管 loading；旧代次的 [finish] 返回 false，只有最新代次能收尾。
 */
internal class HtmangaListRequestGate {
    private var generation = 0L
    private var loadingGeneration = 0L

    val isLoading: Boolean
        get() = loadingGeneration != 0L && loadingGeneration == generation

    fun begin(): Long {
        generation += 1
        loadingGeneration = generation
        return generation
    }

    fun isCurrent(token: Long): Boolean = token == generation

    /** 返回 true 表示这次完成属于最新请求，调用方应把 loading 置回 false。 */
    fun finish(token: Long): Boolean {
        if (token != generation || loadingGeneration != token) return false
        loadingGeneration = 0L
        return true
    }
}

/**
 * 绅士漫画列表页：最新 / 分类 / 搜索共用。
 *
 * 分类是站点固定的几项（同人誌·漢化 之类），直接摆在列表顶部当 chips，不用进设置。
 */
class HtmangaListViewModel(private val args: HtmangaListArgs) : ViewModel() {

    var items by mutableStateOf<List<SourceGallery>>(emptyList())
        private set

    var loading by mutableStateOf(false)
        private set

    var error by mutableStateOf<UiError?>(null)
        private set

    var hasMore by mutableStateOf(false)
        private set

    var category by mutableIntStateOf(args.category)
        private set

    var appliedQuery by mutableStateOf("")
        private set

    var page by mutableIntStateOf(0)
        private set

    private var started = false
    private var job: Job? = null
    private var listVersion = 0L
    private var filterContinuationPending = false
    private val requestGate = HtmangaListRequestGate()
    private val blockFeed = AutoBlockFeed(::htmangaAutoBlockTitle, ::htmangaAutoBlockTags).apply {
        updateRules(AutoBlockStore.rules.value)
    }

    init {
        viewModelScope.launch {
            AutoBlockStore.rules.collect { rules ->
                items = blockFeed.updateRules(rules)
            }
        }
    }

    fun ensureLoaded() {
        if (started) return
        started = true
        reload()
    }

    fun reload() {
        listVersion += 1
        startRequest(next = 0, reset = true)
    }

    fun loadMore() {
        if (loading || !hasMore) return
        startRequest(next = page + 1, reset = false)
    }

    /** 下拉刷新：可见项被规则滤空但原始项仍有下一页时，从当前进度有界续载；否则正常重载。 */
    fun refreshOrContinue() {
        if (loading) return
        if (shouldContinueFromCurrentList(items.size, blockFeed.rawItems.size, hasMore && error == null, filterContinuationPending)) {
            loadMore()
        } else {
            reload()
        }
    }

    fun search(text: String) {
        appliedQuery = text.trim()
        reload()
    }

    fun chooseCategory(id: Int) {
        if (id == category) return
        category = id
        appliedQuery = ""
        reload()
    }

    private fun startRequest(next: Int, reset: Boolean) {
        // 先把旧请求取消，再由代次门接管 loading：旧任务的 finally 只能收尾自己那一代，
        // 不会吞掉 reload 后立刻发出的新请求（首屏加载中切分类/重搜时尤其明显）。
        job?.cancel()
        val token = requestGate.begin()
        if (reset) {
            blockFeed.clear()
            items = emptyList()
            page = 0
            hasMore = false
            error = null
            filterContinuationPending = false
        }
        error = null
        loading = true
        job = viewModelScope.launch {
            var current = next
            try {
                var continued = 0
                while (true) {
                    val result = HtmangaRepository.list(buildQuery(current))
                    if (!requestGate.isCurrent(token)) return@launch
                    val incomingVisible = blockFeed.visibleCountIn(result.galleries)
                    val mergedRaw = mergeHtmangaPage(blockFeed.rawItems, result.galleries, reset = current == 0)
                    items = blockFeed.updateRaw(mergedRaw)
                    page = current
                    hasMore = result.hasMore
                    error = null
                    AppLog.i(TAG, "page $current loaded ${result.galleries.size} more=${result.hasMore}")
                    enrichCollectionsInBackground(result.galleries, listVersion)
                    val canContinue = shouldContinueAfterFilteredPage(incomingVisible, result.hasMore, continued)
                    filterContinuationPending = incomingVisible == 0 && result.hasMore && !canContinue
                    if (!canContinue) break
                    continued += 1
                    current += 1
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Throwable) {
                if (!requestGate.isCurrent(token)) return@launch
                error = e.toUiError(htmangaErrorText(e))
                AppLog.w(TAG, "page $current failed", e)
            } finally {
                if (requestGate.finish(token)) {
                    loading = false
                }
            }
        }
    }

    /**
     * 合集本在列表里只带话数、不带总页数；先出列表再后台补。
     * 补到的页数按 id 合并回当前列表，拿不到就保持原样（UI 展示话数，不显示 0P）。
     */
    private fun enrichCollectionsInBackground(galleries: List<SourceGallery>, version: Long) {
        if (version != listVersion) return
        if (galleries.none { it.pageCount <= 0 && (it.chapterCount ?: 0) > 0 }) return
        viewModelScope.launch {
            // 首屏已先出；这里只是后台补页，可以等慢请求回写当前列表，别只停在「N 话」
            val enriched = HtmangaRepository.enrichCollectionPages(galleries, budgetMs = COLLECTION_ENRICH_WAIT_MS)
            if (version != listVersion) return@launch
            items = blockFeed.updateRaw(mergeCollectionPages(blockFeed.rawItems, enriched))
        }
    }

    private fun buildQuery(next: Int): SourceQuery = when {
        appliedQuery.isNotBlank() -> SourceQuery(
            mode = QueryMode.SEARCH,
            text = appliedQuery,
            page = next,
        )
        category >= 0 -> SourceQuery(
            mode = QueryMode.TAGS,
            tags = listOf(SourceTag("cate", category.toString())),
            page = next,
        )
        else -> SourceQuery(mode = QueryMode.LATEST, page = next)
    }
}
