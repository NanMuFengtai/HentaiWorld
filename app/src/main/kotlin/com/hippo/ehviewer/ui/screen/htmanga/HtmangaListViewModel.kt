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
import com.hippo.ehviewer.htmanga.HtmangaRepository
import com.hippo.ehviewer.htmanga.htmangaErrorText
import com.hippo.ehviewer.htmanga.mergeCollectionPages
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
 * 绅士漫画列表页：最新 / 分类 / 搜索共用。
 *
 * 分类是站点固定的几项（同人誌·漢化 之类），直接摆在列表顶部当 chips，不用进设置。
 */
class HtmangaListViewModel(private val args: HtmangaListArgs) : ViewModel() {

    var items by mutableStateOf<List<SourceGallery>>(emptyList())
        private set

    var loading by mutableStateOf(false)
        private set

    var error by mutableStateOf<String?>(null)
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

    fun ensureLoaded() {
        if (started) return
        started = true
        reload()
    }

    fun reload() {
        job?.cancel()
        items = emptyList()
        page = 0
        hasMore = false
        error = null
        fetch(next = 0)
    }

    fun loadMore() {
        if (loading || !hasMore) return
        fetch(next = page + 1)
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

    private fun fetch(next: Int) {
        if (loading) return
        loading = true
        job = viewModelScope.launch {
            try {
                val result = HtmangaRepository.list(buildQuery(next))
                items = mergeHtmangaPage(items, result.galleries, reset = next == 0)
                page = next
                hasMore = result.hasMore
                error = null
                AppLog.i(TAG, "page $next loaded ${result.galleries.size} more=${result.hasMore}")
                enrichCollectionsInBackground(result.galleries)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Throwable) {
                error = htmangaErrorText(e)
                AppLog.w(TAG, "page $next failed", e)
            } finally {
                loading = false
            }
        }
    }

    /**
     * 合集本在列表里只带话数、不带总页数；先出列表再后台补。
     * 补到的页数按 id 合并回当前列表，拿不到就保持原样（UI 展示话数，不显示 0P）。
     */
    private fun enrichCollectionsInBackground(galleries: List<SourceGallery>) {
        if (galleries.none { it.pageCount <= 0 && (it.chapterCount ?: 0) > 0 }) return
        viewModelScope.launch {
            // 首屏已先出；这里只是后台补页，可以等慢请求回写当前列表，别只停在「N 话」
            val enriched = HtmangaRepository.enrichCollectionPages(galleries, budgetMs = COLLECTION_ENRICH_WAIT_MS)
            items = mergeCollectionPages(items, enriched)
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
