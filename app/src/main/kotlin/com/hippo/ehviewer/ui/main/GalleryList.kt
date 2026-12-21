package com.hippo.ehviewer.ui.main

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.plus
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridItemScope
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ShapeDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.itemContentType
import androidx.paging.compose.itemKey
import com.ehviewer.core.i18n.R
import com.ehviewer.core.model.BaseGalleryInfo
import com.ehviewer.core.ui.component.FastScrollLazyVerticalGrid
import com.ehviewer.core.ui.component.FastScrollLazyVerticalStaggeredGrid
import com.ehviewer.core.ui.icons.EhIcons
import com.ehviewer.core.ui.icons.big.SadAndroid
import com.ehviewer.core.util.launch
import com.hippo.ehviewer.Settings
import com.hippo.ehviewer.block.AutoBlockContinuationPendingException
import com.hippo.ehviewer.client.exception.NoHitsFoundException
import com.hippo.ehviewer.coil.PrefetchAround
import com.hippo.ehviewer.collectAsState
import com.hippo.ehviewer.error.ErrorClassification
import com.hippo.ehviewer.error.ErrorKind
import com.hippo.ehviewer.error.ErrorMapper
import com.hippo.ehviewer.ktbuilder.imageRequest
import com.hippo.ehviewer.ui.common.ErrorNotice
import com.hippo.ehviewer.ui.common.pageErrorActions
import com.hippo.ehviewer.ui.common.pageErrorHandlers
import com.hippo.ehviewer.ui.common.rateLimitWaitSeconds
import com.hippo.ehviewer.ui.common.rememberRateLimitRetryBlocked
import com.hippo.ehviewer.ui.screen.collectDetailSizeAsState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** 从分页 refresh/append 错误里选出等待最久的限流错误；普通错误返回 null。 */
internal fun slowestRateLimitError(errors: List<Throwable?>): Pair<Throwable, ErrorClassification>? = errors
    .filterNotNull()
    .filterNot { it is AutoBlockContinuationPendingException }
    .mapNotNull { error ->
        val classification = ErrorMapper.classify(error)
        if (classification.kind == ErrorKind.RATE_LIMITED) error to classification else null
    }.maxByOrNull { rateLimitWaitSeconds(it.second.retryAfterSeconds) }

/**
 * E 站 Paging 列表的限流门禁：refresh 或 append 任一处是限流错误且倒计时未结束时为 true。
 * 供下拉刷新、搜索栏刷新、快捷菜单的随机/刷新/跳页/末页统一判断，避免绕过错误区按钮。
 * 用原始 Throwable 作为重置标识：新的异常实例即使同为 30 秒也会重新开始倒计时。
 */
@Composable
fun rememberGalleryListRateLimitBlocked(data: LazyPagingItems<*>): Boolean {
    val rateLimited = slowestRateLimitError(
        listOf(
            (data.loadState.refresh as? LoadState.Error)?.error,
            (data.loadState.append as? LoadState.Error)?.error,
        ),
    )
    return rememberRateLimitRetryBlocked(
        retryAfterSeconds = rateLimited?.second?.retryAfterSeconds,
        enabled = rateLimited != null,
        resetKey = rateLimited?.first,
    )
}

@Composable
context(_: CoroutineScope, _: Context)
fun GalleryList(
    modifier: Modifier = Modifier,
    data: LazyPagingItems<BaseGalleryInfo>,
    contentModifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues.Zero,
    listMode: Int,
    detailListState: LazyGridState = rememberLazyGridState(),
    detailItemContent: @Composable (LazyGridItemScope.(BaseGalleryInfo) -> Unit),
    thumbListState: LazyStaggeredGridState = rememberLazyStaggeredGridState(),
    thumbItemContent: @Composable (LazyStaggeredGridItemScope.(BaseGalleryInfo) -> Unit),
    searchBarOffsetY: () -> Int,
    scrollToTopOnRefresh: Boolean = true,
    onRefresh: () -> Unit,
    onLoading: () -> Unit,
    errorLogin: (() -> Unit)? = null,
    errorBack: (() -> Unit)? = null,
    errorSwitchSource: (() -> Unit)? = null,
    errorViewDownloads: (() -> Unit)? = null,
) {
    val marginH = dimensionResource(id = com.hippo.ehviewer.R.dimen.gallery_list_margin_h)
    val marginV = dimensionResource(id = com.hippo.ehviewer.R.dimen.gallery_list_margin_v)
    val rateLimitBlocked = rememberGalleryListRateLimitBlocked(data)

    var isRefreshing by remember { mutableStateOf(false) }
    val refreshState = rememberPullToRefreshState()
    Box(
        modifier = modifier.pullToRefresh(
            isRefreshing = isRefreshing,
            state = refreshState,
            enabled = data.loadState.refresh is LoadState.NotLoading && !rateLimitBlocked,
        ) {
            isRefreshing = true
            launch {
                if (rateLimitBlocked) {
                    isRefreshing = false
                    return@launch
                }
                if (data.loadState.prepend.endOfPaginationReached) {
                    onRefresh()
                } else {
                    data.retry()
                }
                // 最多等 8 秒：分页卡在 Loading 时也不让指示器一直转、把手势占住
                withTimeoutOrNull(8_000L) {
                    snapshotFlow { data.loadState }.drop(1).first { state ->
                        state.prepend !is LoadState.Loading && state.refresh !is LoadState.Loading
                    }
                }
                isRefreshing = false
            }
        },
    ) {
        val showLoadStateIndicator = when (val state = data.loadState.append) {
            LoadState.Loading -> true
            is LoadState.Error -> state.error !is NoHitsFoundException
            is LoadState.NotLoading -> false
        }
        if (listMode == 0) {
            val columnWidth by collectDetailSizeAsState()
            FastScrollLazyVerticalGrid(
                columns = GridCells.Adaptive(columnWidth),
                modifier = contentModifier.fillMaxSize(),
                state = detailListState,
                contentPadding = contentPadding + PaddingValues(marginH, marginV),
                verticalArrangement = Arrangement.spacedBy(dimensionResource(com.hippo.ehviewer.R.dimen.gallery_list_interval)),
                horizontalArrangement = Arrangement.spacedBy(dimensionResource(com.hippo.ehviewer.R.dimen.gallery_list_interval)),
            ) {
                items(
                    count = data.itemCount,
                    key = data.itemKey(key = { item -> item.gid }),
                    contentType = data.itemContentType(),
                ) { index ->
                    val info = data[index]
                    if (info != null) {
                        detailItemContent(info)
                        PrefetchAround(data, index, 5) { imageRequest(it) }
                    }
                }
                if (showLoadStateIndicator) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        GalleryAppendFooter(
                            data = data,
                            rateLimitBlocked = rateLimitBlocked,
                            errorLogin = errorLogin,
                            errorSwitchSource = errorSwitchSource,
                            errorViewDownloads = errorViewDownloads,
                        )
                    }
                }
            }
        } else {
            val gridInterval = dimensionResource(com.hippo.ehviewer.R.dimen.gallery_grid_interval)
            val thumbColumns by Settings.thumbColumns.collectAsState()
            FastScrollLazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Fixed(thumbColumns),
                modifier = contentModifier.fillMaxSize(),
                state = thumbListState,
                contentPadding = contentPadding + PaddingValues(marginH, marginV),
                verticalItemSpacing = gridInterval,
                horizontalArrangement = Arrangement.spacedBy(gridInterval),
            ) {
                items(
                    count = data.itemCount,
                    key = data.itemKey(key = { item -> item.gid }),
                    contentType = data.itemContentType(),
                ) { index ->
                    val info = data[index]
                    if (info != null) {
                        thumbItemContent(info)
                        PrefetchAround(data, index, 10) { imageRequest(it) }
                    }
                }
                if (showLoadStateIndicator) {
                    item(span = StaggeredGridItemSpan.FullLine) {
                        GalleryAppendFooter(
                            data = data,
                            rateLimitBlocked = rateLimitBlocked,
                            errorLogin = errorLogin,
                            errorSwitchSource = errorSwitchSource,
                            errorViewDownloads = errorViewDownloads,
                        )
                    }
                }
            }
        }

        when (val state = data.loadState.refresh) {
            is LoadState.Loading -> if (!isRefreshing && scrollToTopOnRefresh) {
                LaunchedEffect(Unit) {
                    onLoading()
                }
                LaunchedEffect(Unit) {
                    if (listMode == 0) {
                        detailListState.scrollToItem(0)
                    } else {
                        thumbListState.scrollToItem(0)
                    }
                }
                Surface {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularWavyProgressIndicator()
                    }
                }
            }
            is LoadState.Error -> {
                val classification = ErrorMapper.classify(state.error, hasOfflineDownloads = errorViewDownloads != null)
                Surface {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        ErrorNotice(
                            classification = classification,
                            actionHandlers = pageErrorHandlers(
                                onRetry = { if (!rateLimitBlocked) data.retry() },
                                onBack = errorBack,
                                onLogin = errorLogin,
                                onSwitchSource = errorSwitchSource,
                                onViewDownloads = errorViewDownloads,
                            ),
                            actions = pageErrorActions(classification, hasSwitchSourceQuery = errorSwitchSource != null),
                            rateLimitKey = state.error,
                            modifier = Modifier.padding(24.dp),
                        )
                    }
                }
            }
            is LoadState.NotLoading -> if (data.itemCount == 0 && data.loadState.append is LoadState.NotLoading) {
                // Only for local favorites as empty gallery lists from network are treated as error
                ErrorTip(modifier = Modifier.widthIn(max = 228.dp), text = stringResource(id = R.string.gallery_list_empty_hit))
            }
        }

        PullToRefreshDefaults.LoadingIndicator(
            state = refreshState,
            isRefreshing = isRefreshing,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = contentPadding.calculateTopPadding())
                .offset { IntOffset(0, searchBarOffsetY()) },
        )
    }
}

@Composable
private fun GalleryAppendFooter(
    data: LazyPagingItems<BaseGalleryInfo>,
    rateLimitBlocked: Boolean,
    errorLogin: (() -> Unit)?,
    errorSwitchSource: (() -> Unit)?,
    errorViewDownloads: (() -> Unit)?,
) {
    val append = data.loadState.append
    if (append is LoadState.Error && append.error is AutoBlockContinuationPendingException) {
        ContinueLoadRow(
            text = stringResource(R.string.more),
            onClick = { if (!rateLimitBlocked) data.retry() },
        )
    } else {
        LoadStateIndicator(
            state = append,
            retry = { if (!rateLimitBlocked) data.retry() },
            onLogin = errorLogin,
            onSwitchSource = errorSwitchSource,
            onViewDownloads = errorViewDownloads,
        )
    }
}

@Composable
private fun ContinueLoadRow(text: String, onClick: () -> Unit) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(MaterialTheme.shapes.small)
            .clickable(role = Role.Button) { onClick() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
    )
}

@Composable
fun ErrorTip(modifier: Modifier = Modifier, text: String, showRetryHint: Boolean = false) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = modifier,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = EhIcons.Big.Default.SadAndroid,
                contentDescription = null,
                modifier = Modifier.padding(16.dp).size(120.dp),
                tint = MaterialTheme.colorScheme.tertiary,
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
            )
            // 可点击的整块区域没有视觉提示，加一句告诉用户点一下能重新加载
            if (showRetryHint) {
                Text(
                    text = stringResource(id = R.string.action_retry),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }
}
