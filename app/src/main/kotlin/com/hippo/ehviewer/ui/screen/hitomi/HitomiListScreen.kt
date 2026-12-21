package com.hippo.ehviewer.ui.screen.hitomi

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
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ehviewer.core.i18n.R
import com.ehviewer.core.model.SiteKey
import com.ehviewer.core.source.SourceGallery
import com.hippo.ehviewer.Settings
import com.hippo.ehviewer.hitomi.HitomiRepository
import com.hippo.ehviewer.ui.DrawerHandle
import com.hippo.ehviewer.ui.Screen
import com.hippo.ehviewer.ui.common.PageErrorNotice
import com.hippo.ehviewer.ui.common.errorLoginHandler
import com.hippo.ehviewer.ui.common.finishedDownloadsHandler
import com.hippo.ehviewer.ui.common.joinMeta
import com.hippo.ehviewer.ui.common.pagesMetaText
import com.hippo.ehviewer.ui.common.rememberRateLimitRetryBlocked
import com.hippo.ehviewer.ui.common.sourceGridCells
import com.hippo.ehviewer.ui.common.sourceGridContentPadding
import com.hippo.ehviewer.ui.common.sourceGridSpacing
import com.hippo.ehviewer.ui.common.switchSourceHandler
import com.hippo.ehviewer.ui.destinations.HitomiDetailScreenDestination
import com.hippo.ehviewer.ui.destinations.SourceResearchScreenDestination
import com.hippo.ehviewer.ui.main.LocalSourcePager
import com.hippo.ehviewer.ui.main.hostedSourceTabStrip
import com.hippo.ehviewer.ui.screen.SearchBarScreen
import com.hippo.ehviewer.ui.screen.research.openUnifiedSearch
import com.hippo.ehviewer.ui.tools.rememberPullRefresh
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.annotation.RootGraph
import com.ramcosta.composedestinations.navigation.DestinationsNavigator

private val HITOMI_PERIODS = listOf("today", "week", "month", "year")

@Destination<RootGraph>
@Composable
fun AnimatedVisibilityScope.HitomiListScreen(
    navigator: DestinationsNavigator,
    args: HitomiListArgs = HitomiListArgs(),
    vm: HitomiListViewModel = viewModel(key = com.hippo.ehviewer.ui.main.LocalSectionKey.current) { HitomiListViewModel(args) },
) = Screen(navigator) {
    val gridState = rememberLazyGridState()
    val headerReset = com.hippo.ehviewer.ui.main.rememberHeaderRefreshReset()
    com.hippo.ehviewer.ui.main.SourcePagerScrollToTopEffect { gridState.scrollToItem(0) }
    val searchFieldState = rememberTextFieldState(args.initialQuery)
    var searchBarExpanded by rememberSaveable { mutableStateOf(false) }
    var domainDialog by remember { mutableStateOf(false) }
    val retryBlocked = rememberRateLimitRetryBlocked(vm.error)
    val retryBlockedState = rememberUpdatedState(retryBlocked)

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
        HitomiDomainDialog(onDismiss = { domainDialog = false })
    }

    SearchBarScreen(
        onApplySearch = { text ->
            // 纯数字当画廊编号直接跳详情（hitomi 的 id 就是数字，方便贴编号打开）
            val id = text.trim()
            if (id.length in 5..10 && id.all { it.isDigit() }) {
                navigator.navigate(HitomiDetailScreenDestination(HitomiDetailArgs(id)))
            } else {
                navigator.openUnifiedSearch(SiteKey.HITOMI, text)
            }
        },
        expanded = searchBarExpanded,
        onExpandedChange = { searchBarExpanded = it },
        title = when {
            vm.appliedQuery.isNotBlank() -> vm.appliedQuery
            args.mode == HITOMI_MODE_POPULAR -> "热门 · ${hitomiPeriodLabel(vm.period)}"
            args.mode == HITOMI_MODE_TAGS -> args.tagName
            else -> "最新"
        },
        searchFieldHint = "搜标签，如 female:big breasts",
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
                Icon(imageVector = Icons.Default.Settings, contentDescription = "hitomi 域名")
            }
        },
    ) { contentPadding ->
        Column(
            modifier = Modifier
                .padding(contentPadding)
                .fillMaxSize(),

        ) {
            if (args.mode == HITOMI_MODE_POPULAR && vm.appliedQuery.isBlank()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(HITOMI_PERIODS) { period ->
                        FilterChip(
                            selected = vm.period == period,
                            onClick = {
                                headerReset.request()
                                vm.choosePeriod(period)
                            },
                            label = { Text(text = hitomiPeriodLabel(period)) },
                        )
                    }
                }
            }
            val failure = vm.error
            val errorBack: (() -> Unit)? = if (LocalSourcePager.current == null) ({ navigator.popBackStack() }) else null
            val switchQuery = vm.appliedQuery.ifBlank {
                if (args.mode == HITOMI_MODE_TAGS) args.tagName else ""
            }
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
                        onLogin = errorLoginHandler(navigator, SiteKey.HITOMI),
                        onSwitchSource = switchSourceHandler(navigator, SiteKey.HITOMI, switchQuery),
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
                        HitomiCard(item) {
                            navigator.navigate(HitomiDetailScreenDestination(HitomiDetailArgs(item.id)))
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
private fun HitomiCard(item: SourceGallery, onClick: () -> Unit) {
    val pagesUnit = stringResource(R.string.unit_pages)
    val chaptersUnit = stringResource(R.string.unit_chapters)
    val metaText = joinMeta(
        pagesMetaText(item.pageCount, item.chapterCount, pagesUnit, chaptersUnit),
        item.language,
    )
    Column(modifier = Modifier.clickable(onClick = onClick)) {
        HitomiCover(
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

/**
 * 静态域名兜底。
 *
 * 正常情况用首页自动发现的域名；发现失败（比如首页被拦）时手填一个，
 * 存进 Settings.hitomiDomain，下一次请求会重建源实例。
 */
@Composable
private fun HitomiDomainDialog(onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(Settings.hitomiDomain.value) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = "hitomi 域名") },
        text = {
            Column {
                Text(
                    text = "留空自动发现。发现失败时填静态资源域名，例如 gold-usergeneratedcontent.net。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    label = { Text(text = "域名") },
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    Settings.hitomiDomain.value = text.trim()
                    // 立刻换一个新实例并清掉旧缓存，省得用户还要杀进程
                    runCatching { HitomiRepository.source() }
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
