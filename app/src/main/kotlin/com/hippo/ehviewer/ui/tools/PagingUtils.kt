package com.hippo.ehviewer.ui.tools

import androidx.paging.PagingSource.LoadParams
import androidx.paging.PagingSource.LoadParams.Append
import androidx.paging.PagingSource.LoadParams.Prepend
import androidx.paging.PagingSource.LoadParams.Refresh
import androidx.paging.PagingSource.LoadResult
import androidx.paging.PagingState

inline fun <K : Any, V : Any, R : LoadResult.Page<K, V>, T> Result<T>.foldToLoadResult(
    onSuccess: (value: T) -> R,
) = fold(
    onSuccess = onSuccess,
    onFailure = { LoadResult.Error(it) },
)

fun <Value : Any> PagingState<Int, Value>.getClippedRefreshKey() = when (val anchorPosition = anchorPosition) {
    null -> null
    else -> maxOf(0, anchorPosition - (config.initialLoadSize / 2))
}

fun getOffset(params: LoadParams<Int>, key: Int, itemCount: Int) = when (params) {
    is Prepend -> if (key < params.loadSize) 0 else key - params.loadSize
    is Append -> key
    is Refresh -> if (key >= itemCount) maxOf(0, itemCount - params.loadSize) else key
}

fun getLimit(params: LoadParams<Int>, key: Int) = when (params) {
    is Prepend -> if (key < params.loadSize) key else params.loadSize
    else -> params.loadSize
}

/**
 * E-Hentai 列表的 `prev` 是「更新的一页」游标。
 *
 * 刷新（首页、随机 `range=`、跳页 `seek=`、末页 `prev=1`）拿到的结果里，`prev` 仍然非空；
 * 如果把它交给 Paging，列表停在顶部（第一个可见项索引 < prefetchDistance）会不断自动
 * Prepend，每页回来后又停在顶部，page 2→3→… 无限拉，几十页后 OOM（12-16 实测）。
 * 所以刷新结果一律不暴露 prev（之后也就不会再触发 Prepend）；只有真正的 Prepend 加载
 * 才保留 prev 链。向下的 next（更旧一页）不受影响。
 */
fun <K : Any> prevKeyAfterLoad(params: LoadParams<K>, resultPrev: String?): String? = if (params is Prepend) resultPrev else null
