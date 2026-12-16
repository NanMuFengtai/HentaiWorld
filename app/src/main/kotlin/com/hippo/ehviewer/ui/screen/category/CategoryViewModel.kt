package com.hippo.ehviewer.ui.screen.category

import androidx.compose.runtime.mutableStateMapOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ehviewer.core.source.SourceException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * 分类页状态：按源缓存已加载的分组（30 分钟内的返回不重请求）+ 每个源的滚动位置。
 * 从结果页返回或切源再切回来都复用这里，不重新请求。
 */
class CategoryViewModel : ViewModel() {

    enum class Phase { Loading, Loaded, NeedsLogin, Error }

    data class SiteUiState(
        val phase: Phase = Phase.Loading,
        val data: CategoryPageData = CategoryPageData(),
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
                val data = CategoryRepository.load(site)
                states[site] = if (data.requiresLogin) {
                    SiteUiState(phase = Phase.NeedsLogin, data = data)
                } else {
                    SiteUiState(phase = Phase.Loaded, data = data)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: SourceException.Unauthorized) {
                states[site] = SiteUiState(phase = Phase.NeedsLogin, data = CategoryPageData(requiresLogin = true), error = e.message)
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
