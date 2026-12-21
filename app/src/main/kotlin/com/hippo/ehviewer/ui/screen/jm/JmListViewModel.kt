package com.hippo.ehviewer.ui.screen.jm

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hippo.ehviewer.block.AutoBlockStore
import com.hippo.ehviewer.jm.JmApi
import com.hippo.ehviewer.ui.common.AutoBlockFeed
import com.hippo.ehviewer.ui.common.ListRequestGate
import com.hippo.ehviewer.ui.common.UiError
import com.hippo.ehviewer.ui.common.shouldContinueAfterFilteredPage
import com.hippo.ehviewer.ui.common.shouldContinueFromCurrentList
import com.hippo.ehviewer.ui.common.toUiError
import com.hippo.ehviewer.ui.screen.jmAutoBlockTags
import com.hippo.ehviewer.ui.screen.jmAutoBlockTitle
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** 禁漫列表页状态：分类、排序、搜索、分页都在这里，跟着导航记录存活。 */
class JmListViewModel(initialCategory: String = JmApi.CATEGORY_ALL) : ViewModel() {

    var category by mutableStateOf(initialCategory)
        private set

    var order by mutableStateOf("mr")
        private set

    var query by mutableStateOf("")
        private set

    var items by mutableStateOf<List<JmApi.AlbumItem>>(emptyList())
        private set

    var loading by mutableStateOf(false)
        private set

    var error by mutableStateOf<UiError?>(null)
        private set

    private var page = 0
    private var endReached = false
    private var started = false
    private var job: Job? = null
    private val requestGate = ListRequestGate()
    private var filterContinuationPending = false
    private val blockFeed = AutoBlockFeed(::jmAutoBlockTitle, ::jmAutoBlockTags).apply {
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
        job?.cancel()
        val token = requestGate.begin()
        loading = true
        error = null
        filterContinuationPending = false
        job = viewModelScope.launch {
            fetchPages(startPage = 1, reset = true, token = token)
        }
    }

    fun loadMore() {
        if (loading || endReached) return
        val token = requestGate.begin()
        loading = true
        error = null
        job = viewModelScope.launch {
            fetchPages(startPage = page + 1, reset = false, token = token)
        }
    }

    /** 下拉刷新：可见项被规则滤空但原始项仍有下一页时，从当前进度有界续载；否则正常重载。 */
    fun refreshOrContinue() {
        if (loading) return
        if (shouldContinueFromCurrentList(items.size, blockFeed.rawItems.size, !endReached && error == null, filterContinuationPending)) {
            loadMore()
        } else {
            reload()
        }
    }

    private suspend fun fetchPages(startPage: Int, reset: Boolean, token: Long) {
        var next = startPage
        var continued = 0
        var resetPending = reset
        // 整个续载循环用进入时的参数快照；加载中切分类/排序/搜索会取消旧请求并开新代次。
        val requestCategory = category
        val requestOrder = order
        val requestQuery = query
        try {
            while (true) {
                if (!requestGate.isCurrent(token)) return
                com.hippo.ehviewer.ui.main.sectionRequest("jm-home", next)
                val result = JmApi.list(next, requestCategory, requestOrder, requestQuery)
                if (!requestGate.isCurrent(token)) return
                val incomingVisible = blockFeed.visibleCountIn(result.content)
                val mergedRaw = if (resetPending) {
                    result.content
                } else {
                    val seen = blockFeed.rawItems.map { it.id }.toHashSet()
                    blockFeed.rawItems + result.content.filter { item -> seen.add(item.id) }
                }
                items = blockFeed.updateRaw(mergedRaw)
                page = next
                endReached = result.content.isEmpty() || result.content.size < 30 ||
                    (result.total in 1..9999 && blockFeed.rawItems.size >= result.total)
                resetPending = false
                val canContinue = shouldContinueAfterFilteredPage(incomingVisible, !endReached, continued)
                filterContinuationPending = incomingVisible == 0 && !endReached && !canContinue
                if (!canContinue) break
                continued += 1
                next += 1
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Throwable) {
            if (!requestGate.isCurrent(token)) return
            error = e.toUiError(e.message ?: e.javaClass.simpleName)
        } finally {
            if (requestGate.finish(token)) {
                loading = false
            }
        }
    }

    fun chooseCategory(value: String) {
        if (value == category) return
        category = value
        reload()
    }

    fun chooseOrder(value: String) {
        if (value == order) return
        order = value
        reload()
    }

    fun search(text: String) {
        query = text.trim()
        reload()
    }

    /**
     * 搜索页带过来的「关键词 + 排序」一起生效。
     *
     * 别拆成两次调用：`reload()` 有 `if (loading) return` 的闸门，先 chooseOrder 再 search
     * 会被前一次请求挡掉，表现为「只在默认列表里，没搜」。
     */
    fun applySearch(text: String, orderValue: String, categoryValue: String = "") {
        query = text.trim()
        if (orderValue.isNotBlank()) order = orderValue
        if (categoryValue.isNotBlank()) category = categoryValue
        reload()
    }
}
