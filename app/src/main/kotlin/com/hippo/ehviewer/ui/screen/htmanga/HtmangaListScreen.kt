package com.hippo.ehviewer.ui.screen.htmanga

import androidx.compose.animation.AnimatedVisibilityScope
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
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ehviewer.core.i18n.R
import com.ehviewer.core.model.SiteKey
import com.ehviewer.core.source.SourceGallery
import com.ehviewer.core.source.htmanga.HtmangaEndpoints
import com.hippo.ehviewer.Settings
import com.hippo.ehviewer.htmanga.HtmangaRepository
import com.hippo.ehviewer.htmanga.htmangaCardMeta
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
import com.hippo.ehviewer.ui.destinations.HtmangaDetailScreenDestination
import com.hippo.ehviewer.ui.destinations.SourceResearchScreenDestination
import com.hippo.ehviewer.ui.main.LocalSourcePager
import com.hippo.ehviewer.ui.main.hostedSourceTabStrip
import com.hippo.ehviewer.ui.screen.SearchBarScreen
import com.hippo.ehviewer.ui.screen.research.openUnifiedSearch
import com.hippo.ehviewer.ui.tools.rememberPullRefresh
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.annotation.RootGraph
import com.ramcosta.composedestinations.navigation.DestinationsNavigator

@Destination<RootGraph>
@Composable
fun AnimatedVisibilityScope.HtmangaListScreen(
    navigator: DestinationsNavigator,
    args: HtmangaListArgs = HtmangaListArgs(),
    vm: HtmangaListViewModel = viewModel { HtmangaListViewModel(args) },
) = Screen(navigator) {
    val gridState = rememberLazyGridState()
    val headerReset = com.hippo.ehviewer.ui.main.rememberHeaderRefreshReset()
    com.hippo.ehviewer.ui.main.SourcePagerScrollToTopEffect { gridState.scrollToItem(0) }
    val searchFieldState = rememberTextFieldState(args.initialQuery)
    var searchBarExpanded by rememberSaveable { mutableStateOf(false) }
    var domainDialog by remember { mutableStateOf(false) }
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

    DrawerHandle(!searchBarExpanded)

    LaunchedEffect(Unit) { vm.ensureLoaded() }

    LaunchedEffect(gridState, vm) {
        snapshotFlow { gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1 }
            .collect { last ->
                if (vm.items.isNotEmpty() && !retryBlockedState.value && last >= vm.items.size - 6) vm.loadMore()
            }
    }

    if (domainDialog) {
        HtmangaDomainDialog(onDismiss = { domainDialog = false })
    }

    SearchBarScreen(
        onApplySearch = { text ->
            // 纯数字当作品 id 直接进详情（wnacg 的 id 是纯数字，方便贴编号）
            val id = text.trim()
            if (id.length in 4..10 && id.all { it.isDigit() }) {
                navigator.navigate(HtmangaDetailScreenDestination(HtmangaDetailArgs(id)))
            } else {
                navigator.openUnifiedSearch(SiteKey.HTMANGA, text)
            }
        },
        expanded = searchBarExpanded,
        onExpandedChange = { searchBarExpanded = it },
        title = when {
            vm.appliedQuery.isNotBlank() -> vm.appliedQuery
            vm.category >= 0 -> HtmangaEndpoints.categories.firstOrNull { it.id == vm.category }?.title ?: "分类"
            else -> "最新"
        },
        searchFieldHint = "搜标题关键词，如 汉化",
        searchFieldState = searchFieldState,
        onRefresh = pullRefresh::refresh,
        isRefreshing = pullRefresh.isRefreshing,
        collapseResetKey = headerReset.token,
        topStrip = hostedSourceTabStrip(),
        // 折叠态不留按钮；刷新和域名设置挪到展开态。
        trailingIcon = {},
        expandedTrailing = {
            IconButton(
                onClick = {
                    headerReset.request()
                    vm.refreshOrContinue()
                },
                enabled = !retryBlocked,
            ) {
                Icon(imageVector = Icons.Default.Refresh, contentDescription = "刷新")
            }
            IconButton(onClick = { domainDialog = true }) {
                Icon(imageVector = Icons.Default.Settings, contentDescription = "wnacg 域名")
            }
        },
    ) { contentPadding ->
        Column(
            modifier = Modifier
                .padding(contentPadding)
                .fillMaxSize(),

        ) {
            if (vm.appliedQuery.isBlank()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(HtmangaEndpoints.categories, key = { it.id }) { category ->
                        FilterChip(
                            selected = vm.category == category.id,
                            onClick = {
                                headerReset.request()
                                vm.chooseCategory(category.id)
                            },
                            label = { Text(text = category.title) },
                        )
                    }
                }
            }
            val failure = vm.error
            val errorBack: (() -> Unit)? = if (LocalSourcePager.current == null) ({ navigator.popBackStack() }) else null
            val switchQuery = vm.appliedQuery.trim()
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
                        onLogin = errorLoginHandler(navigator, SiteKey.HTMANGA),
                        onSwitchSource = switchSourceHandler(navigator, SiteKey.HTMANGA, switchQuery),
                        onViewDownloads = finishedDownloadsHandler(navigator),
                        modifier = Modifier.padding(24.dp),
                    )
                }
                vm.items.isEmpty() -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    item { Text(text = "没有结果") }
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
                        HtmangaCard(item) {
                            navigator.navigate(HtmangaDetailScreenDestination(HtmangaDetailArgs(item.id)))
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
private fun HtmangaCard(item: SourceGallery, onClick: () -> Unit) {
    val pagesUnit = stringResource(R.string.unit_pages)
    val chaptersUnit = stringResource(R.string.unit_chapters)
    Column(modifier = Modifier.clickable(onClick = onClick)) {
        HtmangaCover(
            image = item.cover,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.72f)
                .clip(MaterialTheme.shapes.medium),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = item.title,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        val metaText = htmangaCardText(
            htmangaCardMeta(item.pageCount, item.chapterCount, pagesUnit, chaptersUnit),
            item.kind,
        )
        if (metaText != null) {
            Text(
                text = metaText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** 站点域名兜底：官方有备用镜像，被墙/被拦时可以手填一个。 */
@Composable
private fun HtmangaDomainDialog(onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(Settings.htmangaBaseUrl.value) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = "wnacg 域名") },
        text = {
            Column {
                Text(
                    text = "留空用默认 www.wnacg.com；访问不了时填备用镜像，例如 https://www.wnacg.ru。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    label = { Text(text = "https://…") },
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    Settings.htmangaBaseUrl.value = text.trim()
                    // 立刻重建源实例
                    runCatching { HtmangaRepository.source() }
                    onDismiss()
                },
            ) {
                Text(text = "保存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(text = "取消") }
        },
    )
}
