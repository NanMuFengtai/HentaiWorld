package com.hippo.ehviewer.ui.screen.category

import androidx.compose.runtime.mutableStateMapOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hippo.ehviewer.Sites
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * 分类页状态：按源缓存已加载的分组（返回/切回不重请求）+ 每个源的滚动位置。
 * 数据来自渔夫的 [CategoryCatalogLoader]（六源统一入口）。
 */
class CategoryViewModel : ViewModel() {

    enum class Phase { Loading, Loaded, Error }

    data class SiteUiState(
        val phase: Phase = Phase.Loading,
        val catalog: CategoryCatalog = CategoryCatalog(source = "", groups = emptyList()),
        val error: String? = null,
    )

    private val states = mutableStateMapOf<Int, SiteUiState>()
    private val scrollPositions = mutableMapOf<Int, Pair<Int, Int>>()

    fun state(site: Int): SiteUiState? = states[site]

    fun load(site: Int, force: Boolean = false) {
        val current = states[site]
        if (!force && current != null) return
        states[site] = SiteUiState(phase = Phase.Loading)
        viewModelScope.launch {
            try {
                val catalog = CategoryCatalogLoader.load(Sites.keyOf(site))
                states[site] = SiteUiState(phase = Phase.Loaded, catalog = catalog)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                states[site] = SiteUiState(phase = Phase.Error, error = e.message ?: "网络错误")
            }
        }
    }

    fun saveScroll(site: Int, index: Int, offset: Int) {
        scrollPositions[site] = index to offset
    }

    fun scrollOf(site: Int): Pair<Int, Int>? = scrollPositions[site]
}
