package com.hippo.ehviewer.ui.screen

import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.serialization.saved
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingSource
import androidx.paging.PagingSource.LoadParams
import androidx.paging.PagingSource.LoadResult
import androidx.paging.PagingState
import androidx.paging.cachedIn
import androidx.savedstate.compose.serialization.serializers.MutableStateSerializer
import com.ehviewer.core.model.BaseGalleryInfo
import com.ehviewer.core.util.withIOContext
import com.hippo.ehviewer.block.AutoBlockContinuationPendingException
import com.hippo.ehviewer.block.AutoBlockStore
import com.hippo.ehviewer.client.EhEngine
import com.hippo.ehviewer.client.data.ListUrlBuilder
import com.hippo.ehviewer.client.data.ListUrlBuilder.Companion.MODE_SUBSCRIPTION
import com.hippo.ehviewer.client.data.ListUrlBuilder.Companion.MODE_TOPLIST
import com.hippo.ehviewer.client.data.ListUrlBuilder.Companion.MODE_WHATS_HOT
import com.hippo.ehviewer.client.parser.GalleryListParser
import com.hippo.ehviewer.ui.main.sectionRequest
import com.hippo.ehviewer.ui.tools.prevKeyAfterLoad
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

class GalleryListViewModel(lub: ListUrlBuilder, savedStateHandle: SavedStateHandle) : ViewModel() {
    val urlBuilder by savedStateHandle.saved(MutableStateSerializer()) {
        mutableStateOf(lub)
    }

    /** 当前 PagingSource；自动屏蔽规则变化时 invalidate，下一次加载会按新规则过滤。 */
    @Volatile
    private var pagingSource: PagingSource<String, BaseGalleryInfo>? = null

    // Use a smaller prefetch distance to avoid prepending an additional page after jumping
    val data = Pager(PagingConfig(25, prefetchDistance = 20)) {
        object : PagingSource<String, BaseGalleryInfo>() {
            init {
                pagingSource = this
            }

            private val sequence = AtomicInteger()
            private val continuation = AutoBlockContinuationState<BaseGalleryInfo>()

            override fun getRefreshKey(state: PagingState<String, BaseGalleryInfo>): String? = null

            override suspend fun load(params: LoadParams<String>): LoadResult<String, BaseGalleryInfo> = withIOContext {
                // 用本地副本拼 URL，不改共享 urlBuilder 的 prev/next/page；刷新才能稳定从首页/起始页开始。
                val base = urlBuilder.value.copy()
                val autoBlockActive = AutoBlockStore.snapshot().isNotEmpty()
                if (base.mode == MODE_TOPLIST) {
                    loadToplist(params, base, autoBlockActive)
                } else {
                    loadNormal(params, base, autoBlockActive)
                }
            }

            private suspend fun loadNormal(
                params: LoadParams<String>,
                base: ListUrlBuilder,
                autoBlockActive: Boolean,
            ): LoadResult<String, BaseGalleryInfo> {
                val tab = when (base.mode) {
                    MODE_SUBSCRIPTION -> "eh-subscription"
                    MODE_WHATS_HOT -> "eh-popular"
                    else -> "eh-home"
                }
                val initialUrl = base.copy().apply {
                    if (params is LoadParams.Refresh) params.key?.let { setIndex(it, isNext = false) }
                }.build()
                suspend fun fetchSlice(key: String?): ContinuationSlice<BaseGalleryInfo> {
                    val url = if (key == null) {
                        initialUrl
                    } else {
                        base.copy().apply { setIndex(key, isNext = true) }.build()
                    }
                    sectionRequest(tab, sequence.incrementAndGet(), params is LoadParams.Refresh)
                    val result = EhEngine.getGalleryList(url)
                    return ContinuationSlice(result.galleryInfoList, result.prev, result.next)
                }

                // Prepend 不跟 next 续取；自动屏蔽未启用时完全走旧的单页路径。
                if (params is LoadParams.Prepend || !autoBlockActive) {
                    val directUrl = when (params) {
                        is LoadParams.Prepend -> base.copy().apply { setIndex(params.key, isNext = false) }.build()
                        is LoadParams.Append -> base.copy().apply { setIndex(params.key, isNext = true) }.build()
                        is LoadParams.Refresh -> initialUrl
                    }
                    sectionRequest(tab, sequence.incrementAndGet(), params is LoadParams.Refresh)
                    val result = try {
                        EhEngine.getGalleryList(directUrl)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Throwable) {
                        return LoadResult.Error(e)
                    }
                    return LoadResult.Page(
                        result.galleryInfoList,
                        prevKeyAfterLoad(params, result.prev),
                        result.next,
                    )
                }

                val outcome = continuation.load(
                    fromRefresh = params is LoadParams.Refresh,
                    startKey = if (params is LoadParams.Append) params.key else null,
                    fetch = { key -> fetchSlice(key) },
                )
                return when (outcome) {
                    is ContinuationOutcome.Loaded -> LoadResult.Page(
                        outcome.slice.items,
                        prevKeyAfterLoad(params, outcome.slice.prevKey),
                        outcome.slice.nextKey,
                    )
                    is ContinuationOutcome.Exhausted -> LoadResult.Page(
                        emptyList(),
                        prevKeyAfterLoad(params, outcome.slice.prevKey),
                        outcome.slice.nextKey,
                    )
                    is ContinuationOutcome.Pending -> if (outcome.fromRefresh) {
                        // 交空页且带 nextKey：Paging 会立刻追加一次，由状态机的 Gate 无请求地停成 append Error。
                        LoadResult.Page(emptyList(), prevKey = null, nextKey = outcome.nextKey)
                    } else {
                        LoadResult.Error(AutoBlockContinuationPendingException())
                    }
                    is ContinuationOutcome.Gate -> LoadResult.Error(AutoBlockContinuationPendingException())
                    is ContinuationOutcome.Failed -> LoadResult.Error(outcome.error)
                }
            }

            private suspend fun loadToplist(
                params: LoadParams<String>,
                base: ListUrlBuilder,
                autoBlockActive: Boolean,
            ): LoadResult<String, BaseGalleryInfo> {
                val startPage = when (params) {
                    is LoadParams.Refresh, is LoadParams.Append, is LoadParams.Prepend ->
                        params.key?.toIntOrNull() ?: base.page
                }
                suspend fun fetchPage(page: Int): Pair<List<BaseGalleryInfo>, Boolean> {
                    val url = base.copy().apply { this.page = page }.build()
                    sectionRequest("eh-toplist", page, params is LoadParams.Refresh)
                    val result = EhEngine.getGalleryList(url)
                    // 旧 EhFilter/服务端空页仍返回 emptyResult（无 next）；自动屏蔽清空的页才保留 toplist 页码游标。
                    return result.galleryInfoList to (result === GalleryListParser.emptyResult)
                }
                suspend fun fetchSlice(key: String?): ContinuationSlice<BaseGalleryInfo> {
                    val page = key?.toIntOrNull() ?: startPage
                    val (items, oldFilteredEmpty) = fetchPage(page)
                    val next = if (oldFilteredEmpty) null else (page + 1).takeIf { it <= TOPLIST_PAGES }?.toString()
                    val prev = (page - 1).takeIf { it > 0 }?.toString()
                    return ContinuationSlice(items, prev, next)
                }

                if (params is LoadParams.Prepend || !autoBlockActive) {
                    val (items, _) = try {
                        fetchPage(startPage)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Throwable) {
                        return LoadResult.Error(e)
                    }
                    val prev = (startPage - 1).takeIf { it > 0 }?.toString()
                    val next = (startPage + 1).takeIf { it <= TOPLIST_PAGES }?.toString()
                    return LoadResult.Page(items, prev, next)
                }

                val outcome = continuation.load(
                    fromRefresh = params is LoadParams.Refresh,
                    startKey = if (params is LoadParams.Append) params.key else startPage.toString(),
                    fetch = { key -> fetchSlice(key) },
                )

                // 首页（或从第 1 页发起的刷新）整批无可见项时不暴露 prev，避免空页往更小页码自动 Prepend。
                fun prevOf(slice: ContinuationSlice<BaseGalleryInfo>): String? = if (params is LoadParams.Refresh && startPage <= 1) null else slice.prevKey
                return when (outcome) {
                    is ContinuationOutcome.Loaded -> LoadResult.Page(
                        outcome.slice.items,
                        prevOf(outcome.slice),
                        outcome.slice.nextKey,
                    )
                    is ContinuationOutcome.Exhausted -> LoadResult.Page(
                        emptyList(),
                        prevOf(outcome.slice),
                        outcome.slice.nextKey,
                    )
                    is ContinuationOutcome.Pending -> if (outcome.fromRefresh) {
                        LoadResult.Page(emptyList(), prevKey = null, nextKey = outcome.nextKey)
                    } else {
                        LoadResult.Error(AutoBlockContinuationPendingException())
                    }
                    is ContinuationOutcome.Gate -> LoadResult.Error(AutoBlockContinuationPendingException())
                    is ContinuationOutcome.Failed -> LoadResult.Error(outcome.error)
                }
            }
        }
    }.flow.cachedIn(viewModelScope)

    init {
        viewModelScope.launch {
            // StateFlow 的首个值是当前规则；跳过它，避免首次收集就多余 invalidate 一次。
            AutoBlockStore.rules.drop(1).collect {
                pagingSource?.invalidate()
            }
        }
    }
}
