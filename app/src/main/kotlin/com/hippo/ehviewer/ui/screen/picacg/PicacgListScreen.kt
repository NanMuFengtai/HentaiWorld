package com.hippo.ehviewer.ui.screen.picacg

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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ehviewer.core.i18n.R
import com.ehviewer.core.model.SiteKey
import com.ehviewer.core.source.SourceGallery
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
import com.hippo.ehviewer.ui.destinations.PicacgAccountScreenDestination
import com.hippo.ehviewer.ui.destinations.PicacgDetailScreenDestination
import com.hippo.ehviewer.ui.destinations.SourceResearchScreenDestination
import com.hippo.ehviewer.ui.main.LocalSourcePager
import com.hippo.ehviewer.ui.main.hostedSourceTabStrip
import com.hippo.ehviewer.ui.screen.SearchBarScreen
import com.hippo.ehviewer.ui.screen.research.openUnifiedSearch
import com.hippo.ehviewer.ui.tools.rememberPullRefresh
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.annotation.RootGraph
import com.ramcosta.composedestinations.navigation.DestinationsNavigator

private val PICACG_PERIODS = listOf("today", "week", "month")

/**
 * 哔咔列表页：最新 / 热门 / 分类 / 搜索。
 *
 * 必须登录：没登录时不发请求，整页只有一个「去登录」——
 * 这跟其他源不一样，用户第一次进来要能看懂。
 */
@Destination<RootGraph>
@Composable
fun AnimatedVisibilityScope.PicacgListScreen(
    navigator: DestinationsNavigator,
    args: PicacgListArgs = PicacgListArgs(),
    vm: PicacgListViewModel = viewModel(key = com.hippo.ehviewer.ui.main.LocalSectionKey.current) { PicacgListViewModel(args) },
) = Screen(navigator) {
    val gridState = rememberLazyGridState()
    val headerReset = com.hippo.ehviewer.ui.main.rememberHeaderRefreshReset()
    com.hippo.ehviewer.ui.main.SourcePagerScrollToTopEffect { gridState.scrollToItem(0) }
    val searchFieldState = rememberTextFieldState(args.initialQuery)
    var searchBarExpanded by rememberSaveable { mutableStateOf(false) }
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

    // 从账号页回来时刷新登录态：刚登录的话，列表要自动拉起来
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) vm.onResume()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(gridState, vm) {
        snapshotFlow { gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1 }
            .collect { last ->
                if (vm.items.isNotEmpty() && !retryBlockedState.value && last >= vm.items.size - 6) vm.loadMore()
            }
    }

    val sourceName = stringResource(R.string.search_source_picacg)
    val listTitle = when {
        vm.appliedQuery.isNotBlank() -> stringResource(
            R.string.picacg_title_with_source,
            vm.appliedQuery,
            sourceName,
        )
        args.mode == PICACG_MODE_POPULAR -> stringResource(
            R.string.picacg_title_with_middle,
            stringResource(R.string.picacg_popular),
            picacgPeriodLabel(vm.period),
            sourceName,
        )
        args.mode == PICACG_MODE_CATEGORY -> stringResource(
            R.string.picacg_title_with_middle,
            stringResource(R.string.picacg_category),
            vm.category.ifBlank { sourceName },
            sourceName,
        )
        args.mode == PICACG_MODE_FAVORITES -> stringResource(
            R.string.picacg_title_with_source,
            stringResource(R.string.picacg_favorites),
            sourceName,
        )
        else -> stringResource(
            R.string.picacg_title_with_source,
            stringResource(R.string.picacg_site),
            sourceName,
        )
    }
    val searchHint = stringResource(R.string.picacg_search_hint)

    SearchBarScreen(
        onApplySearch = { text ->
            navigator.openUnifiedSearch(SiteKey.PICACG, text)
        },
        expanded = searchBarExpanded,
        onExpandedChange = {
            searchBarExpanded = it
            if (!it) vm.onResume()
        },
        title = listTitle,
        searchFieldHint = searchHint,
        searchFieldState = searchFieldState,
        onRefresh = pullRefresh::refresh,
        isRefreshing = pullRefresh.isRefreshing,
        collapseResetKey = headerReset.token,
        topStrip = hostedSourceTabStrip(),
    ) { contentPadding ->
        Column(
            modifier = Modifier
                .padding(contentPadding)
                .fillMaxSize(),

        ) {
            if (!vm.signedIn) {
                PicacgLoginGate(
                    onLogin = { navigator.navigate(PicacgAccountScreenDestination) },
                )
                return@Column
            }

            if (args.mode == PICACG_MODE_POPULAR && vm.appliedQuery.isBlank()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(PICACG_PERIODS) { period ->
                        FilterChip(
                            selected = vm.period == period,
                            onClick = {
                                headerReset.request()
                                vm.choosePeriod(period)
                            },
                            label = { Text(text = picacgPeriodLabel(period)) },
                        )
                    }
                }
            }

            if (args.mode == PICACG_MODE_CATEGORY && vm.appliedQuery.isBlank() && vm.categories.isNotEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(vm.categories) { name ->
                        FilterChip(
                            selected = vm.category == name,
                            onClick = {
                                headerReset.request()
                                vm.chooseCategory(name)
                            },
                            label = { Text(text = name) },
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
                        onLogin = errorLoginHandler(navigator, SiteKey.PICACG),
                        onSwitchSource = switchSourceHandler(navigator, SiteKey.PICACG, switchQuery),
                        onViewDownloads = finishedDownloadsHandler(navigator),
                        modifier = Modifier.padding(24.dp),
                    )
                }
                vm.items.isEmpty() && args.mode == PICACG_MODE_FAVORITES -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    item {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = stringResource(R.string.picacg_favorites_empty_title),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.picacg_favorites_empty_message),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                vm.items.isEmpty() -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    item { Text(text = stringResource(R.string.picacg_empty)) }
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
                        PicacgCard(item) {
                            navigator.navigate(PicacgDetailScreenDestination(item.id))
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

/** 未登录时的整页提示：不重试、不空列表，只给一个明确的去处。 */
@Composable
private fun PicacgLoginGate(onLogin: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(R.string.picacg_login_required_title),
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.picacg_login_required_message),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.detail_go_sign_in),
                modifier = Modifier
                    .clip(MaterialTheme.shapes.small)
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .clickable(onClick = onLogin)
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
    }
}

@Composable
private fun Centered(content: @Composable () -> Unit) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
}

@Composable
private fun PicacgCard(item: SourceGallery, onClick: () -> Unit) {
    val pagesUnit = stringResource(R.string.unit_pages)
    val chaptersUnit = stringResource(R.string.unit_chapters)
    val metaText = joinMeta(
        pagesMetaText(item.pageCount, item.chapterCount, pagesUnit, chaptersUnit),
        item.subtitle,
    )
    Column(modifier = Modifier.clickable(onClick = onClick)) {
        PicacgImage(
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
