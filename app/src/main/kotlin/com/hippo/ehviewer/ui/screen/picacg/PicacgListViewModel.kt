package com.hippo.ehviewer.ui.screen.picacg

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
import com.hippo.ehviewer.picacg.PicacgRepository
import com.hippo.ehviewer.picacg.picacgErrorText
import com.hippo.ehviewer.ui.common.AutoBlockFeed
import com.hippo.ehviewer.ui.common.ListRequestGate
import com.hippo.ehviewer.ui.common.UiError
import com.hippo.ehviewer.ui.common.shouldContinueAfterFilteredPage
import com.hippo.ehviewer.ui.common.shouldContinueFromCurrentList
import com.hippo.ehviewer.ui.common.toUiError
import com.hippo.ehviewer.ui.screen.mergeSourceGalleryPage
import com.hippo.ehviewer.ui.screen.picacgAutoBlockTags
import com.hippo.ehviewer.ui.screen.picacgAutoBlockTitle
import com.hippo.ehviewer.util.AppLog
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

const val PICACG_MODE_LATEST = "latest"
const val PICACG_MODE_POPULAR = "popular"
const val PICACG_MODE_CATEGORY = "category"

/** 网络收藏列表：走 core 的 `favorites(page)`，和最新/热门/分类同一个页面骨架。 */
const val PICACG_MODE_FAVORITES = "favorites"

/** 自动屏蔽只作用于发现类列表；哔咔的网络收藏必须原样显示。 */
internal fun picacgAutoBlockEnabled(mode: String): Boolean = mode != PICACG_MODE_FAVORITES

@Serializable
data class PicacgListArgs(
    val mode: String = PICACG_MODE_LATEST,
    val period: String = "today",
    val initialQuery: String = "",
    /** 分类页点标签带过来的分类名（c= 参数）；空串时页面自己取服务端分类表第一项。 */
    val category: String = "",
)

private const val TAG = "PicacgList"

/**
 * 从别的页面回到这个列表时，要不要重新拉一遍。
 *
 * 收藏列表必须重拉：用户可能刚在详情页把某本移出收藏，返回时那一条应该消失。
 * 其它模式（最新/热门/分类）不重拉——每次返回都刷一遍既浪费又会把滚动位置顶掉。
 *
 * 登录态由未登录变已登录时，任何模式都要重拉。
 */
internal fun picacgShouldReloadOnResume(mode: String, signedIn: Boolean, loginChanged: Boolean): Boolean = when {
    !signedIn -> false
    loginChanged -> true
    else -> mode == PICACG_MODE_FAVORITES
}

/**
 * 哔咔列表页状态：最新 / 热门 / 分类 / 收藏 / 搜索。
 *
 * 哔咔必须登录，所以进页面先确认登录态：没登录不请求，直接显示「去登录」，
 * 而不是拿一张空列表让用户以为源坏了。
 */
class PicacgListViewModel(private val args: PicacgListArgs) : ViewModel() {

    var items by mutableStateOf<List<SourceGallery>>(emptyList())
        private set

    var loading by mutableStateOf(false)
        private set

    var error by mutableStateOf<UiError?>(null)
        private set

    var hasMore by mutableStateOf(false)
        private set

    var signedIn by mutableStateOf(PicacgRepository.signedIn())
        private set

    var period by mutableStateOf(args.period)
        private set

    var category by mutableStateOf(args.category)
        private set

    var categories by mutableStateOf<List<String>>(emptyList())
        private set

    var appliedQuery by mutableStateOf("")
        private set

    var page by mutableIntStateOf(0)
        private set

    private var started = false
    private var job: Job? = null
    private val requestGate = ListRequestGate()
    private var filterContinuationPending = false
    private val autoBlockEnabled = picacgAutoBlockEnabled(args.mode)
    private val blockFeed = AutoBlockFeed(
        ::picacgAutoBlockTitle,
        ::picacgAutoBlockTags,
        enabled = autoBlockEnabled,
    ).apply {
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
        viewModelScope.launch {
            // 冷启动直接进源：token 只在内存里，先尝试用存的账号恢复，再判断登录态
            PicacgRepository.restoreIfNeeded()
            syncLogin()
            if (!signedIn) return@launch
            if (args.mode != PICACG_MODE_FAVORITES) loadCategoriesIfNeeded()
            reload()
        }
    }

    /** 从账号页回来时刷新：刚登录的话直接把列表拉起来。 */
    fun onResume() {
        val now = PicacgRepository.signedIn()
        val loginChanged = now != signedIn
        signedIn = now
        if (!picacgShouldReloadOnResume(args.mode, now, loginChanged)) return
        if (args.mode != PICACG_MODE_FAVORITES) loadCategoriesIfNeeded()
        reload()
    }

    private fun syncLogin() {
        signedIn = PicacgRepository.signedIn()
    }

    fun reload() {
        if (!PicacgRepository.signedIn()) {
            syncLogin()
            return
        }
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
        appliedQuery = text.trim()
        category = ""
        reload()
    }

    fun choosePeriod(value: String) {
        if (value == period) return
        period = value
        appliedQuery = ""
        reload()
    }

    fun chooseCategory(value: String) {
        if (value == category) return
        category = value
        appliedQuery = ""
        reload()
    }

    private fun loadCategoriesIfNeeded() {
        if (categories.isNotEmpty()) return
        viewModelScope.launch {
            com.hippo.ehviewer.ui.main.sectionRequest("picacg-category", 1)
            runCatching { PicacgRepository.source().categories() }
                .onSuccess {
                    categories = it
                    if (category.isBlank()) category = it.firstOrNull().orEmpty()
                }
                .onFailure { AppLog.w(TAG, "分类加载失败", it) }
        }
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
                val section = when (args.mode) {
                    PICACG_MODE_FAVORITES -> "picacg-favorites"
                    PICACG_MODE_POPULAR -> "picacg-popular"
                    PICACG_MODE_CATEGORY -> "picacg-category"
                    else -> "picacg-home"
                }
                var continued = 0
                while (true) {
                    if (!requestGate.isCurrent(token)) return@launch
                    com.hippo.ehviewer.ui.main.sectionRequest(section, next + 1)
                    val result = if (args.mode == PICACG_MODE_FAVORITES) {
                        PicacgRepository.source().favorites(next)
                    } else {
                        PicacgRepository.source().list(buildQuery(next))
                    }
                    if (!requestGate.isCurrent(token)) return@launch
                    val incomingVisible = blockFeed.visibleCountIn(result.galleries)
                    val mergedRaw = mergeSourceGalleryPage(blockFeed.rawItems, result.galleries, reset = next == 0)
                    items = blockFeed.updateRaw(mergedRaw)
                    page = next
                    hasMore = result.hasMore
                    error = null
                    AppLog.i(TAG, "page $next loaded ${result.galleries.size} more=${result.hasMore}")
                    val canContinue = autoBlockEnabled &&
                        shouldContinueAfterFilteredPage(incomingVisible, result.hasMore, continued)
                    filterContinuationPending = autoBlockEnabled &&
                        incomingVisible == 0 && result.hasMore && !canContinue
                    if (!canContinue) break
                    continued += 1
                    next += 1
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Throwable) {
                if (!requestGate.isCurrent(token)) return@launch
                error = e.toUiError(picacgErrorText(e))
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
        args.mode == PICACG_MODE_POPULAR && category.isBlank() -> SourceQuery(
            mode = QueryMode.POPULAR,
            period = popularPeriod(period),
            page = next,
        )
        args.mode == PICACG_MODE_CATEGORY -> SourceQuery(
            mode = QueryMode.TAGS,
            tags = listOf(SourceTag("category", category)),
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
