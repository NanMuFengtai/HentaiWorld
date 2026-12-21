package com.hippo.ehviewer.ui.screen.jm

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.twotone.ArrowDropDown
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.ehviewer.core.i18n.R
import com.ehviewer.core.model.SiteKey
import com.hippo.ehviewer.jm.JmApi
import com.hippo.ehviewer.jm.JmAuth
import com.hippo.ehviewer.ui.DrawerHandle
import com.hippo.ehviewer.ui.Screen
import com.hippo.ehviewer.ui.common.PageErrorNotice
import com.hippo.ehviewer.ui.common.errorLoginHandler
import com.hippo.ehviewer.ui.common.finishedDownloadsHandler
import com.hippo.ehviewer.ui.common.rememberRateLimitRetryBlocked
import com.hippo.ehviewer.ui.common.sourceGridCells
import com.hippo.ehviewer.ui.common.sourceGridContentPadding
import com.hippo.ehviewer.ui.common.sourceGridSpacing
import com.hippo.ehviewer.ui.common.switchSourceHandler
import com.hippo.ehviewer.ui.destinations.JmDetailScreenDestination
import com.hippo.ehviewer.ui.destinations.SearchPageScreenDestination
import com.hippo.ehviewer.ui.main.LocalSourcePager
import com.hippo.ehviewer.ui.main.hostedSourceTabStrip
import com.hippo.ehviewer.ui.screen.SearchBarScreen
import com.hippo.ehviewer.ui.screen.jmListSearchPrefill
import com.hippo.ehviewer.ui.tools.rememberPullRefresh
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.annotation.RootGraph
import com.ramcosta.composedestinations.navigation.DestinationsNavigator

@Destination<RootGraph>
@Composable
fun AnimatedVisibilityScope.JmListScreen(
    navigator: DestinationsNavigator,
    query: String = "",
    /** 搜索页带过来的排序（mr/mv/mv_w/mv_m/mv_t/mp/tf），空串用默认。 */
    order: String = "",
    /** 分类页点标签带过来的分类（c= 参数，如 doujin / hanman / another_cosplay），空串用默认。 */
    category: String = "",
    vm: JmListViewModel = viewModel { JmListViewModel(category.ifBlank { JmApi.CATEGORY_ALL }) },
) = Screen(navigator) {
    val gridState = rememberLazyGridState()
    val headerReset = com.hippo.ehviewer.ui.main.rememberHeaderRefreshReset()
    com.hippo.ehviewer.ui.main.SourcePagerScrollToTopEffect { gridState.scrollToItem(0) }
    var orderMenuOpen by remember { mutableStateOf(false) }
    val retryBlocked = rememberRateLimitRetryBlocked(vm.error)
    val retryBlockedState = rememberUpdatedState(retryBlocked)

    // 顶部收不收只看列表滚到哪：离开列表顶部超过一屏的 1/6 就收起，回到顶部附近就露出。
    // 方向判据在快速甩动时会被回弹带偏（冒烟 S11 反复红），位置判据是确定的。
    // 转圈只跟「用户拉过」走，且带超时上限（不超过 8 秒）：绑 vm.loading 时源一卡住就会一直转，
    // PullToRefreshBox 会因此吞掉竖向手势（连上滑都不响应）。
    val pullRefresh = rememberPullRefresh(
        isLoading = { vm.loading },
        onRefresh = {
            if (!retryBlocked) {
                headerReset.request()
                vm.refreshOrContinue()
            }
        },
    )
    LaunchedEffect(vm.loading, vm.items.isEmpty()) {
        if (vm.loading && vm.items.isEmpty()) headerReset.request()
    }

    DrawerHandle(true)
    // 搜索页/详情页带进来的关键词与排序：一次生效，别拆两次调用（reload 有 loading 闸门）
    LaunchedEffect(query, order, category) {
        JmAuth.load()
        if (query.isNotBlank() || order.isNotBlank() || category.isNotBlank()) {
            vm.applySearch(query, order, category)
        } else {
            vm.ensureLoaded()
        }
    }

    LaunchedEffect(gridState, vm) {
        snapshotFlow { gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1 }
            .collect { last ->
                if (vm.items.isNotEmpty() && !retryBlockedState.value && last >= vm.items.size - 6) vm.loadMore()
            }
    }

    SearchBarScreen(
        // 顶栏只当入口：点它进独立搜索页（带当前查询/目标禁漫/当前排序），
        // 不再原地展开旧搜索栏（旧栏会把一套源标签和旧建议样式翻出来，用户 12-17 报的）。
        onApplySearch = {},
        expanded = false,
        onExpandedChange = {},
        title = vm.query.takeIf { it.isNotBlank() }?.let { "${stringResource(R.string.jm_site)} · $it" }
            ?: stringResource(R.string.jm_site),
        searchFieldHint = stringResource(R.string.jm_search_hint),
        onRefresh = pullRefresh::refresh,
        isRefreshing = pullRefresh.isRefreshing,
        collapseResetKey = headerReset.token,
        topStrip = hostedSourceTabStrip(),
        onOpenSearchPage = {
            val prefill = jmListSearchPrefill(vm.query, vm.order)
            navigator.navigate(
                SearchPageScreenDestination(
                    initialQuery = prefill.query,
                    initialTarget = prefill.targetSiteKey.orEmpty(),
                    initialSort = prefill.sort,
                ),
            )
        },
        // 折叠态不留按钮；下拉刷新走列表。
        trailingIcon = {},
    ) { contentPadding ->
        Column(
            modifier = Modifier
                .padding(contentPadding)
                .fillMaxSize(),

        ) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(JmApi.categories, key = { it.second }) { (name, value) ->
                    FilterChip(
                        selected = vm.category == value,
                        onClick = {
                            headerReset.request()
                            vm.chooseCategory(value)
                        },
                        label = { Text(text = name) },
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box {
                    Text(
                        text = JmApi.orders.firstOrNull { it.second == vm.order }?.first ?: "最新",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(MaterialTheme.shapes.small)
                            .clickable { orderMenuOpen = true }
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                    )
                    Icon(
                        imageVector = Icons.TwoTone.ArrowDropDown,
                        contentDescription = null,
                        modifier = Modifier.align(Alignment.CenterEnd).padding(start = 40.dp),
                    )
                    DropdownMenu(expanded = orderMenuOpen, onDismissRequest = { orderMenuOpen = false }) {
                        JmApi.orders.forEach { (name, value) ->
                            DropdownMenuItem(
                                text = { Text(text = name) },
                                onClick = {
                                    orderMenuOpen = false
                                    headerReset.request()
                                    vm.chooseOrder(value)
                                },
                            )
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                if (vm.query.isNotBlank()) {
                    Text(
                        text = "「${vm.query}」",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            val failure = vm.error
            val errorBack: (() -> Unit)? = if (LocalSourcePager.current == null) ({ navigator.popBackStack() }) else null
            val switchQuery = vm.query.trim()
            when {
                vm.items.isEmpty() && vm.loading -> Centered { CircularProgressIndicator() }
                vm.items.isEmpty() && failure != null -> Centered {
                    PageErrorNotice(
                        raw = failure.message,
                        rateLimited = failure.rateLimited,
                        retryAfterSeconds = failure.retryAfterSeconds,
                        rateLimitKey = failure,
                        onRetry = {
                            headerReset.request()
                            vm.reload()
                        },
                        onBack = errorBack,
                        hasSwitchSourceQuery = switchQuery.isNotBlank(),
                        onLogin = errorLoginHandler(navigator, SiteKey.JM),
                        onSwitchSource = switchSourceHandler(navigator, SiteKey.JM, switchQuery),
                        onViewDownloads = finishedDownloadsHandler(navigator),
                        modifier = Modifier.padding(24.dp),
                    )
                }
                vm.items.isEmpty() -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    item { Text(text = stringResource(R.string.jm_empty)) }
                }
                else -> LazyVerticalGrid(
                    columns = sourceGridCells(),
                    state = gridState,
                    contentPadding = sourceGridContentPadding(),
                    horizontalArrangement = Arrangement.spacedBy(sourceGridSpacing),
                    verticalArrangement = Arrangement.spacedBy(sourceGridSpacing),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(vm.items, key = { it.id }) { item ->
                        JmCard(item) {
                            navigator.navigate(JmDetailScreenDestination(JmDetailArgs(item.albumId)))
                        }
                    }
                    if (vm.loading) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Centered(content: @Composable () -> Unit) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
}

@Composable
private fun JmCard(item: JmApi.AlbumItem, onClick: () -> Unit) {
    Column(modifier = Modifier.clickable(onClick = onClick)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.72f)
                .clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            AsyncImage(
                model = JmApi.coverCandidates(item.albumId).first(),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = item.name,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = item.author.ifBlank { item.category.title },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
