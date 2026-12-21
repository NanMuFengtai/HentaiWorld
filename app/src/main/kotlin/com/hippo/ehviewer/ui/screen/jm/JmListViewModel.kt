package com.hippo.ehviewer.ui.screen.jm

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hippo.ehviewer.jm.JmApi
import com.hippo.ehviewer.ui.common.UiError
import com.hippo.ehviewer.ui.common.toUiError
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

    fun ensureLoaded() {
        if (started) return
        started = true
        reload()
    }

    fun reload() {
        if (loading) return
        loading = true
        error = null
        viewModelScope.launch {
            com.hippo.ehviewer.ui.main.sectionRequest("jm-home", 1)
            runCatching { JmApi.list(1, category, order, query) }
                .onSuccess {
                    items = it.content
                    page = 1
                    endReached = it.content.isEmpty() || it.content.size < 30 ||
                        (it.total in 1..9999 && items.size >= it.total)
                }
                .onFailure { error = it.toUiError(it.message ?: it.javaClass.simpleName) }
            loading = false
        }
    }

    fun loadMore() {
        if (loading || endReached) return
        loading = true
        error = null
        viewModelScope.launch {
            com.hippo.ehviewer.ui.main.sectionRequest("jm-home", page + 1)
            runCatching { JmApi.list(page + 1, category, order, query) }
                .onSuccess {
                    page += 1
                    val seen = items.map { it.id }.toHashSet()
                    items = items + it.content.filter { item -> seen.add(item.id) }
                    endReached = it.content.isEmpty()
                }
                .onFailure { error = it.toUiError(it.message ?: it.javaClass.simpleName) }
            loading = false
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
