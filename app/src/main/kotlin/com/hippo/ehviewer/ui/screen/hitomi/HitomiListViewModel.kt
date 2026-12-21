package com.hippo.ehviewer.ui.screen.hitomi

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ehviewer.core.source.PopularPeriod
import com.ehviewer.core.source.QueryMode
import com.ehviewer.core.source.SourceGallery
import com.ehviewer.core.source.SourceQuery
import com.ehviewer.core.source.SourceTag
import com.hippo.ehviewer.block.AutoBlockStore
import com.hippo.ehviewer.hitomi.HitomiRepository
import com.hippo.ehviewer.hitomi.hitomiErrorText
import com.hippo.ehviewer.ui.common.AutoBlockFeed
import com.hippo.ehviewer.ui.common.ListRequestGate
import com.hippo.ehviewer.ui.common.UiError
import com.hippo.ehviewer.ui.common.shouldContinueAfterFilteredPage
import com.hippo.ehviewer.ui.common.shouldContinueFromCurrentList
import com.hippo.ehviewer.ui.common.toUiError
import com.hippo.ehviewer.ui.screen.hitomiAutoBlockTags
import com.hippo.ehviewer.ui.screen.hitomiAutoBlockTitle
import com.hippo.ehviewer.ui.screen.mergeSourceGalleryPage
import com.hippo.ehviewer.util.AppLog
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private const val TAG = "HitomiList"

/**
 * hitomi 列表页状态：最新 / 热门 / 标签 / 搜索共用。
 *
 * 放在 ViewModel 里跟导航记录走，点进详情再返回不会重拉第一页。
 */
class HitomiListViewModel(private val args: HitomiListArgs) : ViewModel() {

    var items by mutableStateOf<List<SourceGallery>>(emptyList())
        private set

    var loading by mutableStateOf(false)
        private set

    var error by mutableStateOf<UiError?>(null)
        private set

    var hasMore by mutableStateOf(false)
        private set

    var period by mutableStateOf(args.period)
        private set

    var query by mutableStateOf(args.initialQuery)
        private set

    /** 已经搜过的关键词；空串表示不是搜索态。 */
    var appliedQuery by mutableStateOf("")
        private set

    var page by mutableIntStateOf(0)
        private set

    private var started = false
    private var job: Job? = null
    private val requestGate = ListRequestGate()
    private var filterContinuationPending = false
    private val blockFeed = AutoBlockFeed(::hitomiAutoBlockTitle, ::hitomiAutoBlockTags).apply {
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
        fetch(startNext = 0, reset = true)
    }

    fun loadMore() {
        if (loading || !hasMore) return
        fetch(startNext = page + 1, reset = false)
    }

    /** 下拉刷新：可见项被规则滤空但原始项仍有下一页时，从当前进度有界续载；否则正常重载。 */
    fun refreshOrContinue() {
        if (loading) return
        if (shouldContinueFromCurrentList(items.size, blockFeed.rawItems.size, hasMore && error == null, filterContinuationPending)) {
            fetch(startNext = page + 1, reset = false)
        } else {
            reload()
        }
    }

    fun search(text: String) {
        val trimmed = text.trim()
        appliedQuery = trimmed
        if (trimmed.isBlank() && args.mode != HITOMI_MODE_POPULAR) return
        reload()
    }

    fun choosePeriod(value: String) {
        if (value == period) return
        period = value
        reload()
    }

    private fun fetch(startNext: Int, reset: Boolean) {
        job?.cancel()
        val token = requestGate.begin()
        if (reset) {
            blockFeed.clear()
            items = emptyList()
            page = 0
            hasMore = false
            filterContinuationPending = false
        }
        loading = true
        error = null
        job = viewModelScope.launch {
            var next = startNext
            try {
                var continued = 0
                while (true) {
                    if (!requestGate.isCurrent(token)) return@launch
                    com.hippo.ehviewer.ui.main.sectionRequest(if (args.mode == HITOMI_MODE_POPULAR) "hitomi-popular" else "hitomi-home", next + 1)
                    val result = HitomiRepository.source().list(buildQuery(next))
                    if (!requestGate.isCurrent(token)) return@launch
                    val incomingVisible = blockFeed.visibleCountIn(result.galleries)
                    val mergedRaw = mergeSourceGalleryPage(blockFeed.rawItems, result.galleries, reset = next == 0)
                    items = blockFeed.updateRaw(mergedRaw)
                    page = next
                    hasMore = result.hasMore
                    error = null
                    AppLog.i(TAG, "page $next loaded ${result.galleries.size} more=${result.hasMore}")
                    val canContinue = shouldContinueAfterFilteredPage(incomingVisible, result.hasMore, continued)
                    filterContinuationPending = incomingVisible == 0 && result.hasMore && !canContinue
                    if (!canContinue) break
                    continued += 1
                    next += 1
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Throwable) {
                if (!requestGate.isCurrent(token)) return@launch
                error = e.toUiError(hitomiErrorText(e))
                AppLog.w(TAG, "page $next failed", e)
            } finally {
                if (requestGate.finish(token)) {
                    loading = false
                }
            }
        }
    }

    private fun buildQuery(next: Int): SourceQuery = when {
        appliedQuery.isNotBlank() -> SourceQuery(
            mode = QueryMode.SEARCH,
            text = appliedQuery,
            page = next,
        )
        args.mode == HITOMI_MODE_TAGS && args.tagName.isNotBlank() -> SourceQuery(
            mode = QueryMode.TAGS,
            tags = listOf(SourceTag(args.tagNamespace.ifBlank { "tag" }, args.tagName)),
            page = next,
        )
        args.mode == HITOMI_MODE_POPULAR -> SourceQuery(
            mode = QueryMode.POPULAR,
            period = popularPeriod(period),
            page = next,
        )
        else -> SourceQuery(mode = QueryMode.LATEST, page = next)
    }

    private fun popularPeriod(value: String): PopularPeriod = when (value) {
        "week" -> PopularPeriod.WEEK
        "month" -> PopularPeriod.MONTH
        "year" -> PopularPeriod.YEAR
        else -> PopularPeriod.TODAY
    }
}
