package com.hippo.ehviewer.ui.screen.research

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.ehviewer.core.i18n.R
import com.ehviewer.core.model.BaseGalleryInfo
import com.ehviewer.core.model.SiteKey
import com.ehviewer.core.source.SourceGallery
import com.hippo.ehviewer.error.ErrorAction
import com.hippo.ehviewer.error.ErrorContext
import com.hippo.ehviewer.error.ErrorKind
import com.hippo.ehviewer.nhentai.NhentaiApi
import com.hippo.ehviewer.nhentai.NhentaiCdn
import com.hippo.ehviewer.search.GalleryKey
import com.hippo.ehviewer.search.LocalMirror
import com.hippo.ehviewer.search.LocalMirrorState
import com.hippo.ehviewer.ui.DrawerHandle
import com.hippo.ehviewer.ui.Screen
import com.hippo.ehviewer.ui.common.PageErrorNotice
import com.hippo.ehviewer.ui.common.UiError
import com.hippo.ehviewer.ui.common.errorLoginHandler
import com.hippo.ehviewer.ui.common.finishedDownloadsHandler
import com.hippo.ehviewer.ui.common.isRateLimitRetryAction
import com.hippo.ehviewer.ui.common.joinMeta
import com.hippo.ehviewer.ui.common.localizedErrorNoticeMessage
import com.hippo.ehviewer.ui.common.pageErrorActions
import com.hippo.ehviewer.ui.common.pagesMetaText
import com.hippo.ehviewer.ui.common.rateLimitCountdownLabel
import com.hippo.ehviewer.ui.common.rateLimitCountdownText
import com.hippo.ehviewer.ui.common.rateLimitWaitSeconds
import com.hippo.ehviewer.ui.common.rememberRateLimitCountdown
import com.hippo.ehviewer.ui.common.sourceGridCells
import com.hippo.ehviewer.ui.common.sourceGridContentPadding
import com.hippo.ehviewer.ui.common.sourceGridSpacing
import com.hippo.ehviewer.ui.destinations.HitomiDetailScreenDestination
import com.hippo.ehviewer.ui.destinations.HtmangaDetailScreenDestination
import com.hippo.ehviewer.ui.destinations.JmDetailScreenDestination
import com.hippo.ehviewer.ui.destinations.NhentaiDetailScreenDestination
import com.hippo.ehviewer.ui.destinations.PicacgDetailScreenDestination
import com.hippo.ehviewer.ui.destinations.SearchPageScreenDestination
import com.hippo.ehviewer.ui.main.NavigationIcon
import com.hippo.ehviewer.ui.main.requestOf
import com.hippo.ehviewer.ui.navToDetail
import com.hippo.ehviewer.ui.screen.asDst
import com.hippo.ehviewer.ui.screen.hitomi.HitomiCover
import com.hippo.ehviewer.ui.screen.hitomi.HitomiDetailArgs
import com.hippo.ehviewer.ui.screen.htmanga.HtmangaDetailArgs
import com.hippo.ehviewer.ui.screen.jm.JmDetailArgs
import com.hippo.ehviewer.ui.screen.nhentai.NhentaiDetailArgs
import com.hippo.ehviewer.ui.screen.picacg.PicacgImage
import com.hippo.ehviewer.ui.tools.RetryButton
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.annotation.RootGraph
import com.ramcosta.composedestinations.navigation.DestinationsNavigator

/**
 * 每段自动翻页的上限（3 页上下）。
 *
 * 为什么不是无限自动翻：段是竖着堆的，第一段一直延长的话，后面的源（尤其禁漫）永远滚不到。
 * 到上限后段尾给「继续加载」按钮，用户想往下翻自己点。
 */
private const val AUTO_PAGE_LIMIT = 75

/**
 * 换源重搜结果页。
 *
 * 一次只展示一个源，卡片带 E/N/H 角标，`key = "site:id"` 防两站同 id 串味；
 * 顶栏 chip 换源，不写 `Settings.contentSource`——退出这一页回原站。
 */
@Destination<RootGraph>
@Composable
fun AnimatedVisibilityScope.SourceResearchScreen(
    navigator: DestinationsNavigator,
    source: String = SiteKey.HITOMI,
    query: String = "",
    /** 只用于标题/空态的干净展示文字（例如 E-Hentai 标签去掉语法）；为空沿用 [query]。 */
    displayQuery: String = "",
    /** 只搜这一家（搜索页选单源时用），不进「全部源」聚合视图。 */
    only: Boolean = false,
    /** 编辑「只看禁漫」结果时保持该视图。 */
    jmOnly: Boolean = false,
    /** 搜索页选定的排序值（各源自己的口径，见 SearchFilterOptions.sortOf）。 */
    sort: String = "",
    /** E 站分类 key，逗号分隔。 */
    categories: String = "",
    /** 语言标签（chinese/japanese/…）。 */
    language: String = "",
    minStars: Int = 0,
    pagesFrom: Int = 0,
    pagesTo: Int = 0,
    includeDeleted: Boolean = false,
    vm: SourceResearchViewModel = viewModel {
        val filter = SearchFilter(
            target = source,
            sort = sort.takeIf { it.isNotBlank() },
            categories = categories.split(',').filter { it.isNotBlank() }.toSet(),
            language = language.takeIf { it.isNotBlank() },
            minStars = minStars.takeIf { it > 0 },
            pagesFrom = pagesFrom.takeIf { it > 0 },
            pagesTo = pagesTo.takeIf { it > 0 },
            includeDeleted = includeDeleted,
        )
        val effective = filter.takeIf {
            it.sort != null || it.categories.isNotEmpty() || it.language != null ||
                it.minStars != null || it.pagesFrom != null || it.pagesTo != null || it.includeDeleted
        }
        SourceResearchViewModel(researchSourceOfSiteKey(source), query, only, effective, startJmOnly = jmOnly)
    },
) = Screen(navigator) {
    val current = vm.current
    val state = vm.stateOf(current)
    val shownQuery = displayQuery.ifBlank { query }
    val refreshRateLimit = buildList {
        when {
            vm.showJmOnly -> {
                vm.jm.firstError?.let(::add)
                vm.jm.pageError?.let(::add)
            }
            vm.showAll -> {
                ResearchSource.entries.forEach {
                    val sourceState = vm.stateOf(it)
                    sourceState.firstError?.let(::add)
                    sourceState.pageError?.let(::add)
                }
                vm.jm.firstError?.let(::add)
                vm.jm.pageError?.let(::add)
            }
            else -> {
                state.firstError?.let(::add)
                state.pageError?.let(::add)
            }
        }
    }.filter { it.rateLimited }.maxByOrNull { rateLimitWaitSeconds(it.retryAfterSeconds) }
    val refreshCountdown = rememberRateLimitCountdown(
        retryAfterSeconds = refreshRateLimit?.retryAfterSeconds,
        enabled = refreshRateLimit != null,
        resetKey = refreshRateLimit,
    )
    val refreshBlocked = refreshRateLimit != null && refreshCountdown.active

    DrawerHandle(true)

    // 只启动一次：从详情/阅读器返回不重跑加载，保留来源/筛选/已加载内容/滚动位置。
    LaunchedEffect(Unit) { vm.ensureStarted() }

    val editKeywordLabel = stringResource(R.string.search_edit_keyword)
    fun openEditSearch() {
        val f = vm.filter
        val initialTarget = when {
            vm.showAll -> ""
            vm.showJmOnly -> SiteKey.JM
            else -> current.siteKey
        }
        navigator.navigate(
            SearchPageScreenDestination(
                initialQuery = query,
                initialTarget = initialTarget,
                initialSort = f?.sort.orEmpty(),
                initialLanguage = f?.language.orEmpty(),
                initialCategories = f?.categories?.joinToString(",").orEmpty(),
                initialMinStars = f?.minStars ?: 0,
                initialPagesFrom = f?.pagesFrom?.toString().orEmpty(),
                initialPagesTo = f?.pagesTo?.toString().orEmpty(),
                initialIncludeDeleted = f?.includeDeleted == true,
                editingResult = true,
                editOrigin = source,
                editJmOnly = vm.showJmOnly,
            ),
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(MaterialTheme.shapes.small)
                            .clickable(role = Role.Button, onClickLabel = editKeywordLabel) { openEditSearch() }
                            .semantics(mergeDescendants = true) { contentDescription = editKeywordLabel },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            val currentName = when {
                                vm.showAll -> "全部源"
                                vm.showJmOnly -> "禁漫"
                                else -> current.displayName
                            }
                            Text(
                                text = "搜「$shownQuery」· $currentName",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = when {
                                    vm.showAll -> "六个源一起搜，按源分段"
                                    vm.showJmOnly -> "只看禁漫，结果不混排"
                                    else -> "换源重搜，结果不混排"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = { NavigationIcon() },
                actions = {
                    IconButton(onClick = { vm.retry() }, enabled = !refreshBlocked) {
                        Icon(imageVector = Icons.Default.Refresh, contentDescription = stringResource(R.string.refresh))
                    }
                },
            )
        },
    ) { contentPadding ->
        Column(modifier = Modifier.padding(contentPadding).fillMaxSize()) {
            SourceResearchChips(
                allSelected = vm.showAll,
                jmSelected = vm.showJmOnly,
                current = current,
                onSelect = vm::switchTo,
                onSelectJm = vm::switchToJm,
                onSelectAll = { vm.loadAll() },
            )

            if (vm.showAll) {
                AllSourcesGrid(
                    vm = vm,
                    queryText = shownQuery,
                    navigator = navigator,
                    onOpen = { open(navigator, it) },
                    onOpenJm = { id -> navigator.navigate(JmDetailScreenDestination(JmDetailArgs(id))) },
                    onEditQuery = ::openEditSearch,
                )
                return@Column
            }
            if (vm.showJmOnly) {
                JmOnlyGrid(
                    vm = vm,
                    queryText = shownQuery,
                    navigator = navigator,
                    onOpenJm = { id -> navigator.navigate(JmDetailScreenDestination(JmDetailArgs(id))) },
                    onEditQuery = ::openEditSearch,
                )
                return@Column
            }

            val gridState = rememberViewportGridState(
                key = "single:${state.source.name}",
                savedIndex = state.scrollIndex,
                savedOffset = state.scrollOffset,
            ) { index, offset ->
                state.scrollIndex = index
                state.scrollOffset = offset
            }
            LaunchedEffect(gridState, current, state.items.size) {
                snapshotFlow { gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1 }
                    .collect { last ->
                        if (!state.pendingContinuation && state.items.isNotEmpty() && last >= state.items.size - 6) vm.loadMore()
                    }
            }

            // 单源视图也要画那两个标记：和「全部源」用同一套查询，只是 key 只来自当前这一源
            val marks = rememberLocalMarks(
                buildList { state.items.forEach { item -> LocalMirror.keyOf(state.source.siteKey, item.id)?.let(::add) } },
            )
            fun markOf(id: String): LocalMirrorState = LocalMirror.keyOf(state.source.siteKey, id)?.let { marks[it] } ?: LocalMirrorState()

            val mapping = state.mapping
            val unsupported = mapping?.unsupported
            mapping?.notices?.forEach { notice ->
                Text(
                    text = notice,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
                )
            }

            when {
                unsupported != null -> Centered {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = stringResource(R.string.search_unsupported_query),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = stringResource(R.string.search_try_other_source),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(
                                onClick = ::openEditSearch,
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text(text = stringResource(R.string.search_edit_keyword))
                            }
                            TextButton(
                                onClick = { vm.loadAll() },
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text(text = stringResource(R.string.search_try_another_source))
                            }
                        }
                    }
                }
                state.items.isEmpty() && state.loading -> Centered { CircularProgressIndicator() }
                state.items.isEmpty() && state.firstError != null -> Centered {
                    PageErrorNotice(
                        raw = state.firstError?.message,
                        rateLimited = state.firstError?.rateLimited == true,
                        retryAfterSeconds = state.firstError?.retryAfterSeconds,
                        rateLimitKey = state.firstError,
                        onRetry = { vm.reload(current) },
                        onBack = { navigator.popBackStack() },
                        hasSwitchSourceQuery = query.isNotBlank(),
                        onLogin = errorLoginHandler(navigator, current.siteKey),
                        onSwitchSource = if (query.isNotBlank()) ({ vm.loadAll() }) else null,
                        onViewDownloads = finishedDownloadsHandler(navigator),
                        actionLabels = mapOf(ErrorAction.RETRY to R.string.search_reload),
                        loading = state.loading,
                        modifier = Modifier.padding(24.dp),
                    )
                }
                state.items.isEmpty() && state.loaded && state.pendingContinuation -> Centered {
                    if (state.pageError != null) {
                        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                            PageErrorFooter(
                                enabled = !state.loading,
                                rawError = state.pageError,
                                onRetry = { vm.continuePending(current) },
                                onLogin = errorLoginHandler(navigator, current.siteKey),
                            )
                        }
                    } else {
                        ContinueLoadRow(
                            text = "继续加载 ${current.displayName}",
                            onClick = { vm.continuePending(current) },
                        )
                    }
                }
                state.items.isEmpty() && state.loaded -> Centered {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = stringResource(R.string.search_source_no_result, current.displayName, shownQuery),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.search_try_another_source),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                else -> LazyVerticalGrid(
                    columns = sourceGridCells(),
                    state = gridState,
                    contentPadding = sourceGridContentPadding(),
                    horizontalArrangement = Arrangement.spacedBy(sourceGridSpacing),
                    verticalArrangement = Arrangement.spacedBy(sourceGridSpacing),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(state.items, key = { it.key }) { item ->
                        ResearchCard(item, markOf(item.id)) { open(navigator, item) }
                    }
                    if (state.loading) {
                        item(span = { GridItemSpan(maxLineSpan) }, key = "loading-single") {
                            Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        }
                    } else if (state.pageError != null) {
                        item(span = { GridItemSpan(maxLineSpan) }, key = "page-error-single") {
                            PageErrorFooter(
                                enabled = !state.loading,
                                rawError = state.pageError,
                                onRetry = { vm.retryFailedPage(current) },
                                onLogin = errorLoginHandler(navigator, current.siteKey),
                            )
                        }
                    } else if (state.pendingContinuation) {
                        item(span = { GridItemSpan(maxLineSpan) }, key = "continue-pending-single") {
                            ContinueLoadRow(
                                text = if (state.items.isEmpty()) {
                                    "继续加载 ${current.displayName}"
                                } else {
                                    "继续加载 ${current.displayName}（已 ${state.items.size} 条）"
                                },
                                onClick = { vm.continuePending(current) },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 换源 chip 行。当前源高亮，点别的源带走同一个查询。 */
@Composable
private fun SourceResearchChips(
    allSelected: Boolean,
    jmSelected: Boolean,
    current: ResearchSource,
    onSelect: (ResearchSource) -> Unit,
    onSelectJm: () -> Unit,
    onSelectAll: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilterChip(
            selected = allSelected,
            onClick = onSelectAll,
            label = { Text(text = "全部源") },
        )
        ResearchSource.entries.forEach { source ->
            FilterChip(
                selected = !allSelected && !jmSelected && source == current,
                onClick = { onSelect(source) },
                label = { Text(text = source.displayName) },
            )
        }
        FilterChip(
            selected = jmSelected,
            onClick = onSelectJm,
            label = { Text(text = "禁漫") },
        )
    }
}

/**
 * 「只看禁漫」：顶栏筛选点禁漫后只显示这一段，翻页/重试都走禁漫自己的状态。
 */
@Composable
private fun JmOnlyGrid(
    vm: SourceResearchViewModel,
    queryText: String,
    navigator: DestinationsNavigator,
    onOpenJm: (Long) -> Unit,
    onEditQuery: () -> Unit,
) {
    val jm = vm.jm
    val marks = rememberLocalMarks(
        buildList {
            jm.items.forEach { album ->
                LocalMirror.keyOf(SiteKey.JM, album.albumId.toString())?.let(::add)
            }
        },
    )
    fun markOf(id: String): LocalMirrorState = LocalMirror.keyOf(SiteKey.JM, id)?.let { marks[it] } ?: LocalMirrorState()
    val gridState = rememberViewportGridState(
        key = "jm-only",
        savedIndex = jm.scrollIndex,
        savedOffset = jm.scrollOffset,
    ) { index, offset ->
        jm.scrollIndex = index
        jm.scrollOffset = offset
    }
    LaunchedEffect(gridState, vm, jm.items.size) {
        snapshotFlow { gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1 }
            .collect { last ->
                if (!jm.pendingContinuation && jm.items.isNotEmpty() && last >= jm.items.size - 6) vm.loadMoreJm()
            }
    }
    when {
        jm.items.isEmpty() && jm.firstError != null -> Centered {
            PageErrorNotice(
                raw = jm.firstError?.message,
                rateLimited = jm.firstError?.rateLimited == true,
                retryAfterSeconds = jm.firstError?.retryAfterSeconds,
                rateLimitKey = jm.firstError,
                onRetry = { vm.reloadJm() },
                onBack = { navigator.popBackStack() },
                hasSwitchSourceQuery = queryText.isNotBlank(),
                onLogin = errorLoginHandler(navigator, SiteKey.JM),
                onSwitchSource = if (queryText.isNotBlank()) ({ vm.loadAll() }) else null,
                onViewDownloads = finishedDownloadsHandler(navigator),
                actionLabels = mapOf(ErrorAction.RETRY to R.string.search_reload),
                loading = jm.loading,
                modifier = Modifier.padding(24.dp),
            )
        }
        jm.items.isEmpty() && jm.loading -> Centered { CircularProgressIndicator() }
        jm.items.isEmpty() && jm.loaded && jm.pendingContinuation -> Centered {
            if (jm.pageError != null) {
                Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    PageErrorFooter(
                        enabled = !jm.loading,
                        rawError = jm.pageError,
                        onRetry = { vm.continuePendingJm() },
                        onLogin = errorLoginHandler(navigator, SiteKey.JM),
                    )
                }
            } else {
                ContinueLoadRow(
                    text = "继续加载 禁漫",
                    onClick = { vm.continuePendingJm() },
                )
            }
        }
        jm.items.isEmpty() && jm.loaded -> Centered {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = stringResource(R.string.search_source_no_result, "禁漫", queryText),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                TextButton(
                    onClick = onEditQuery,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(text = stringResource(R.string.search_edit_keyword))
                }
            }
        }
        jm.items.isEmpty() -> Centered { CircularProgressIndicator() }
        else -> LazyVerticalGrid(
            state = gridState,
            columns = sourceGridCells(),
            contentPadding = sourceGridContentPadding(),
            horizontalArrangement = Arrangement.spacedBy(sourceGridSpacing),
            verticalArrangement = Arrangement.spacedBy(sourceGridSpacing),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "jm-only-header") {
                SourceHeaderRow(
                    name = "禁漫",
                    hint = stringResource(R.string.search_loaded_count, jm.items.size),
                )
            }
            items(jm.items, key = { "jm-${it.albumId}" }) { item ->
                JmResearchCard(item, markOf(item.albumId.toString())) { onOpenJm(item.albumId) }
            }
            if (jm.loading) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "loading-jm-only") {
                    LoadingMoreIndicator()
                }
            } else if (jm.pageError != null) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "page-error-jm-only") {
                    PageErrorFooter(
                        enabled = !jm.loading,
                        rawError = jm.pageError,
                        onRetry = { vm.retryFailedPageJm() },
                        onLogin = errorLoginHandler(navigator, SiteKey.JM),
                    )
                }
            } else if (jm.pendingContinuation) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "continue-pending-jm-only") {
                    ContinueLoadRow(
                        text = if (jm.items.isEmpty()) {
                            "继续加载 禁漫"
                        } else {
                            "继续加载 禁漫（已 ${jm.items.size} 条）"
                        },
                        onClick = { vm.continuePendingJm() },
                    )
                }
            } else if (jm.hasMore && jm.items.size >= AUTO_PAGE_LIMIT) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "more-jm-only") {
                    ContinueLoadRow(
                        text = "继续加载 禁漫（已 ${jm.items.size} 条）",
                        onClick = { vm.loadMoreJm() },
                    )
                }
            }
        }
    }
}

/**
 * 「全部源」聚合视图。
 *
 * 只把有结果或首屏加载中的段铺进主结果区，按固定源序（五个 ResearchSource + 禁漫）排列；
 * 不支持/未找到/首屏失败折叠到结果末尾的「其他来源」，默认收起。
 * 完全没有任何结果时直接显示空态和逐源状态，不折叠。
 */
@Composable
private fun AllSourcesGrid(
    vm: SourceResearchViewModel,
    queryText: String,
    navigator: DestinationsNavigator,
    onOpen: (ResearchItem) -> Unit,
    onOpenJm: (Long) -> Unit,
    onEditQuery: () -> Unit,
) {
    val marks = rememberLocalMarks(
        buildList {
            ResearchSource.entries.forEach { source ->
                vm.stateOf(source).items.forEach { item ->
                    LocalMirror.keyOf(source.siteKey, item.id)?.let(::add)
                }
            }
            vm.jm.items.forEach { album ->
                LocalMirror.keyOf(SiteKey.JM, album.albumId.toString())?.let(::add)
            }
        },
    )
    fun markOf(site: String, id: String): LocalMirrorState = LocalMirror.keyOf(site, id)?.let { marks[it] } ?: LocalMirrorState()

    Column(modifier = Modifier.fillMaxSize()) {
        vm.timeoutNotice?.let { notice ->
            Text(
                text = notice,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }

        val jm = vm.jm
        val sourcePhases = ResearchSource.entries.map { source ->
            val state = vm.stateOf(source)
            source to sourcePhase(
                hasItems = state.items.isNotEmpty(),
                loading = state.loading,
                loaded = state.loaded,
                firstError = state.firstError?.message,
                canSearch = state.mapping?.canSearch != false,
                pendingContinuation = state.pendingContinuation,
            )
        }
        val jmPhase = sourcePhase(
            hasItems = jm.items.isNotEmpty(),
            loading = jm.loading,
            loaded = jm.loaded,
            firstError = jm.firstError?.message,
            canSearch = true,
            pendingContinuation = jm.pendingContinuation,
        )
        val allPhases = sourcePhases.map { it.second } + jmPhase
        val visibleSources = sourcePhases.filter { isMainSection(it.second) }
        val jmVisible = isMainSection(jmPhase)
        val totalResults = visibleSources.sumOf { (source, _) -> vm.stateOf(source).items.size } +
            if (jmVisible) jm.items.size else 0
        val anyLoading = sourcePhases.any { (source, _) -> vm.stateOf(source).loading } || jm.loading
        val counts = foldedCounts(allPhases)

        if (showAllSourcesEmptyState(allPhases, totalResults, anyLoading)) {
            val allUnsupported = allSourcesUnsupported(allPhases)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = stringResource(R.string.search_no_results_title, queryText),
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(
                        if (allUnsupported) R.string.search_all_unsupported else R.string.search_no_match,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
                Spacer(Modifier.height(16.dp))
                sourcePhases.forEach { (source, phase) ->
                    SourceStatusRow(
                        name = source.displayName,
                        phase = phase,
                        failureTitle = failureTitleOf(vm.stateOf(source).firstError),
                        rawError = vm.stateOf(source).firstError,
                        onRetry = if (phase == SourcePhase.FailedFirst) {
                            { vm.reload(source) }
                        } else {
                            null
                        },
                        onLogin = errorLoginHandler(navigator, source.siteKey),
                    )
                }
                SourceStatusRow(
                    name = "禁漫",
                    phase = jmPhase,
                    failureTitle = failureTitleOf(vm.jm.firstError),
                    rawError = vm.jm.firstError,
                    onRetry = if (jmPhase == SourcePhase.FailedFirst) {
                        { vm.reloadJm() }
                    } else {
                        null
                    },
                    onLogin = errorLoginHandler(navigator, SiteKey.JM),
                )
                Spacer(Modifier.height(16.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = onEditQuery,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(text = stringResource(R.string.search_edit_keyword))
                    }
                    if (vm.filter?.hasActiveFilters == true) {
                        TextButton(
                            onClick = { vm.clearFilters() },
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text(text = stringResource(R.string.search_clear_filters))
                        }
                    }
                }
            }
            return@Column
        }

        val gridState = rememberViewportGridState(
            key = "all-sources",
            savedIndex = vm.allScrollIndex,
            savedOffset = vm.allScrollOffset,
        ) { index, offset ->
            vm.allScrollIndex = index
            vm.allScrollOffset = offset
        }

        // 每一段各自到底各自翻页：按「最后可见 index 落在哪一段」算，六源互不阻塞。
        // 段占用 = 段头 1 + 已加载条数 + 段尾 1（加载/分页失败/继续加载，有的话）；
        // 主结果区开头在已有结果时有一行汇总，也要计入游标。
        LaunchedEffect(gridState, vm) {
            snapshotFlow { gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1 }
                .collect { last ->
                    if (last < 0) return@collect
                    val liveSources = ResearchSource.entries.filter { source ->
                        val state = vm.stateOf(source)
                        isMainSection(
                            sourcePhase(
                                hasItems = state.items.isNotEmpty(),
                                loading = state.loading,
                                loaded = state.loaded,
                                firstError = state.firstError?.message,
                                canSearch = state.mapping?.canSearch != false,
                                pendingContinuation = state.pendingContinuation,
                            ),
                        )
                    }
                    val liveJm = vm.jm
                    val liveJmVisible = isMainSection(
                        sourcePhase(
                            hasItems = liveJm.items.isNotEmpty(),
                            loading = liveJm.loading,
                            loaded = liveJm.loaded,
                            firstError = liveJm.firstError?.message,
                            canSearch = true,
                            pendingContinuation = liveJm.pendingContinuation,
                        ),
                    )
                    val liveTotal = liveSources.sumOf { vm.stateOf(it).items.size } +
                        if (liveJmVisible) liveJm.items.size else 0
                    var cursor = if (liveTotal > 0) 1 else 0
                    for (source in liveSources) {
                        val state = vm.stateOf(source)
                        val footer = state.loading || state.pageError != null ||
                            state.pendingContinuation ||
                            (state.hasMore && state.items.size >= AUTO_PAGE_LIMIT)
                        val span = 1 + state.items.size + if (footer) 1 else 0
                        if (last < cursor + span) {
                            if (!state.pendingContinuation && state.items.size < AUTO_PAGE_LIMIT && state.pageError == null) vm.loadMore(source)
                            return@collect
                        }
                        cursor += span
                    }
                    if (liveJmVisible) {
                        val footer = liveJm.loading || liveJm.pageError != null ||
                            liveJm.pendingContinuation ||
                            (liveJm.hasMore && liveJm.items.size >= AUTO_PAGE_LIMIT)
                        val span = 1 + liveJm.items.size + if (footer) 1 else 0
                        if (last < cursor + span && !liveJm.pendingContinuation && liveJm.items.size < AUTO_PAGE_LIMIT && liveJm.pageError == null) {
                            vm.loadMoreJm()
                        }
                    }
                }
        }

        LazyVerticalGrid(
            state = gridState,
            columns = sourceGridCells(),
            contentPadding = sourceGridContentPadding(),
            horizontalArrangement = Arrangement.spacedBy(sourceGridSpacing),
            verticalArrangement = Arrangement.spacedBy(sourceGridSpacing),
            modifier = Modifier.fillMaxSize(),
        ) {
            if (totalResults > 0) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "all-summary") {
                    val summary = resultsSummary(totalResults, anyLoading, allSourcesUnsupported(allPhases))
                    val text = when (summary) {
                        ResultsSummary.FoundStillSearching -> stringResource(
                            R.string.search_found_still_searching,
                            totalResults,
                        )
                        else -> stringResource(R.string.search_found_results, totalResults)
                    }
                    Text(
                        text = text,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                    )
                }
            }

            visibleSources.forEach { (source, _) ->
                val state = vm.stateOf(source)
                item(span = { GridItemSpan(maxLineSpan) }, key = "section-${source.name}") {
                    SourceSectionHeader(source = source, state = state)
                }
                items(state.items, key = { it.key }) { item ->
                    ResearchCard(item, markOf(source.siteKey, item.id)) { onOpen(item) }
                }
                if (state.loading) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "loading-${source.name}") {
                        LoadingMoreIndicator()
                    }
                } else if (state.pageError != null) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "page-error-${source.name}") {
                        PageErrorFooter(
                            enabled = !state.loading,
                            rawError = state.pageError,
                            onRetry = {
                                if (state.pendingContinuation && state.items.isEmpty()) {
                                    vm.continuePending(source)
                                } else {
                                    vm.retryFailedPage(source)
                                }
                            },
                            onLogin = errorLoginHandler(navigator, source.siteKey),
                        )
                    }
                } else if (state.pendingContinuation) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "continue-pending-${source.name}") {
                        ContinueLoadRow(
                            text = if (state.items.isEmpty()) {
                                "继续加载 ${source.displayName}"
                            } else {
                                "继续加载 ${source.displayName}（已 ${state.items.size} 条）"
                            },
                            onClick = { vm.continuePending(source) },
                        )
                    }
                } else if (state.hasMore && state.items.size >= AUTO_PAGE_LIMIT) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "more-${source.name}") {
                        ContinueLoadRow(
                            text = "继续加载 ${source.displayName}（已 ${state.items.size} 条）",
                            onClick = { vm.loadMore(source) },
                        )
                    }
                }
            }

            if (jmVisible) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "section-jm") {
                    SourceHeaderRow(
                        name = "禁漫",
                        hint = when {
                            jm.items.isNotEmpty() -> stringResource(R.string.search_loaded_count, jm.items.size)
                            jm.pendingContinuation -> ""
                            else -> stringResource(R.string.search_searching)
                        },
                    )
                }
                items(jm.items, key = { "jm-${it.albumId}" }) { item ->
                    JmResearchCard(item, markOf(SiteKey.JM, item.albumId.toString())) { onOpenJm(item.albumId) }
                }
                if (jm.loading) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "loading-jm") {
                        LoadingMoreIndicator()
                    }
                } else if (jm.pageError != null) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "page-error-jm") {
                        PageErrorFooter(
                            enabled = !jm.loading,
                            rawError = jm.pageError,
                            onRetry = {
                                if (jm.pendingContinuation && jm.items.isEmpty()) {
                                    vm.continuePendingJm()
                                } else {
                                    vm.retryFailedPageJm()
                                }
                            },
                            onLogin = errorLoginHandler(navigator, SiteKey.JM),
                        )
                    }
                } else if (jm.pendingContinuation) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "continue-pending-jm") {
                        ContinueLoadRow(
                            text = if (jm.items.isEmpty()) {
                                "继续加载 禁漫"
                            } else {
                                "继续加载 禁漫（已 ${jm.items.size} 条）"
                            },
                            onClick = { vm.continuePendingJm() },
                        )
                    }
                } else if (jm.hasMore && jm.items.size >= AUTO_PAGE_LIMIT) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "more-jm") {
                        ContinueLoadRow(
                            text = "继续加载 禁漫（已 ${jm.items.size} 条）",
                            onClick = { vm.loadMoreJm() },
                        )
                    }
                }
            }

            if (counts.hasAny) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "folded-summary") {
                    OtherSourcesToggle(
                        counts = counts,
                        expanded = vm.otherSourcesExpanded,
                        onToggle = { vm.otherSourcesExpanded = !vm.otherSourcesExpanded },
                    )
                }
                if (vm.otherSourcesExpanded) {
                    sourcePhases.forEach { (source, phase) ->
                        if (isFoldedSection(phase)) {
                            item(span = { GridItemSpan(maxLineSpan) }, key = "folded-${source.name}") {
                                SourceStatusRow(
                                    name = source.displayName,
                                    phase = phase,
                                    failureTitle = failureTitleOf(vm.stateOf(source).firstError),
                                    rawError = vm.stateOf(source).firstError,
                                    onRetry = if (phase == SourcePhase.FailedFirst) {
                                        { vm.reload(source) }
                                    } else {
                                        null
                                    },
                                    onLogin = errorLoginHandler(navigator, source.siteKey),
                                )
                            }
                        }
                    }
                    if (isFoldedSection(jmPhase)) {
                        item(span = { GridItemSpan(maxLineSpan) }, key = "folded-jm") {
                            SourceStatusRow(
                                name = "禁漫",
                                phase = jmPhase,
                                failureTitle = failureTitleOf(vm.jm.firstError),
                                rawError = vm.jm.firstError,
                                onRetry = if (jmPhase == SourcePhase.FailedFirst) {
                                    { vm.reloadJm() }
                                } else {
                                    null
                                },
                                onLogin = errorLoginHandler(navigator, SiteKey.JM),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun rememberViewportGridState(
    key: String,
    savedIndex: Int,
    savedOffset: Int,
    onScroll: (Int, Int) -> Unit,
): LazyGridState {
    val state = remember(key) { LazyGridState(savedIndex, savedOffset) }
    LaunchedEffect(key, state) {
        snapshotFlow { state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset }
            .collect { (index, offset) -> onScroll(index, offset) }
    }
    return state
}

@Composable
private fun SourceHeaderRow(name: String, hint: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(text = name, style = MaterialTheme.typography.titleSmall)
        Text(
            text = hint,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun failureTitleOf(error: UiError?): String? {
    if (error == null || error.message.isBlank()) return null
    val notice = localizedErrorNoticeMessage(
        raw = error.message,
        context = ErrorContext.GENERAL,
        rateLimited = error.rateLimited,
        retryAfterSeconds = error.retryAfterSeconds,
    )
    return if (notice.titleText != null && notice.classification.kind == ErrorKind.UNKNOWN) {
        notice.titleText
    } else {
        stringResource(notice.classification.titleRes)
    }
}

@Composable
private fun phaseLabel(phase: SourcePhase, failureTitle: String? = null): String = when (phase) {
    SourcePhase.Unsupported -> stringResource(R.string.search_unsupported_query)
    SourcePhase.NotFound -> stringResource(R.string.search_not_found)
    SourcePhase.FailedFirst -> failureTitle?.takeIf { it.isNotBlank() } ?: stringResource(R.string.search_load_failed)
    SourcePhase.LoadingFirst -> stringResource(R.string.search_searching)
    SourcePhase.Results -> ""
}

@Composable
private fun SourceStatusRow(
    name: String,
    phase: SourcePhase,
    onRetry: (() -> Unit)?,
    rawError: UiError? = null,
    onLogin: (() -> Unit)? = null,
    failureTitle: String? = null,
) {
    val failureNotice = rawError?.let {
        localizedErrorNoticeMessage(
            raw = it.message,
            context = ErrorContext.GENERAL,
            rateLimited = it.rateLimited,
            retryAfterSeconds = it.retryAfterSeconds,
        )
    }
    val failureRateLimited = failureNotice?.classification?.kind == ErrorKind.RATE_LIMITED
    val failureCountdown = rememberRateLimitCountdown(
        retryAfterSeconds = failureNotice?.classification?.retryAfterSeconds,
        enabled = failureRateLimited && phase == SourcePhase.FailedFirst,
        resetKey = rawError?.token ?: 0L,
    )
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = name,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = phaseLabel(phase, failureTitle),
            style = MaterialTheme.typography.labelSmall,
            color = if (phase == SourcePhase.FailedFirst) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val primary = if (phase == SourcePhase.FailedFirst && failureNotice != null) {
            val handlers = buildMap {
                onRetry?.let {
                    put(ErrorAction.RETRY, it)
                    put(ErrorAction.RETRY_LATER, it)
                }
                onLogin?.let { put(ErrorAction.LOGIN, it) }
            }
            pageErrorActions(
                failureNotice.classification,
                hasSwitchSourceQuery = false,
            ).firstOrNull { it in handlers }?.let { it to handlers.getValue(it) }
        } else {
            null
        }
        if (primary != null) {
            val retryBlocked = failureRateLimited && failureCountdown.active && isRateLimitRetryAction(primary.first)
            val label = if (retryBlocked) {
                rateLimitCountdownText(
                    rateLimitCountdownLabel(failureCountdown.remainingSeconds, failureCountdown.approximate),
                ).orEmpty()
            } else if (failureRateLimited && primary.first == ErrorAction.RETRY_LATER) {
                stringResource(R.string.action_retry)
            } else {
                stringResource(primary.first.labelRes)
            }
            Spacer(Modifier.width(8.dp))
            RetryButton(
                onClick = primary.second,
                enabled = !retryBlocked,
                text = label,
            )
        }
    }
}

@Composable
private fun otherSourcesSummary(counts: FoldedCounts): String {
    val base = stringResource(R.string.search_other_sources)
    val unsupported = counts.unsupported.takeIf { it > 0 }?.let {
        stringResource(R.string.search_count_unsupported, it)
    }
    val notFound = counts.notFound.takeIf { it > 0 }?.let {
        stringResource(R.string.search_count_not_found, it)
    }
    val failed = counts.failed.takeIf { it > 0 }?.let {
        stringResource(R.string.search_count_failed, it)
    }
    return listOfNotNull(base, unsupported, notFound, failed).joinToString(" · ")
}

@Composable
private fun OtherSourcesToggle(counts: FoldedCounts, expanded: Boolean, onToggle: () -> Unit) {
    val actionLabel = stringResource(
        if (expanded) R.string.search_collapse_other else R.string.search_expand_other,
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(MaterialTheme.shapes.small)
            .clickable(role = Role.Button, onClickLabel = actionLabel) { onToggle() }
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = otherSourcesSummary(counts),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun LoadingMoreIndicator() {
    Box(Modifier.fillMaxWidth().padding(6.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(modifier = Modifier.size(16.dp))
    }
}

@Composable
private fun PageErrorFooter(
    enabled: Boolean,
    rawError: UiError?,
    onRetry: () -> Unit,
    onLogin: (() -> Unit)? = null,
) {
    val message = rawError?.let {
        localizedErrorNoticeMessage(
            raw = it.message,
            context = ErrorContext.GENERAL,
            rateLimited = it.rateLimited,
            retryAfterSeconds = it.retryAfterSeconds,
        )
    }
    val rateLimited = message?.classification?.kind == ErrorKind.RATE_LIMITED
    val countdown = rememberRateLimitCountdown(
        retryAfterSeconds = message?.classification?.retryAfterSeconds,
        enabled = rateLimited,
        resetKey = rawError?.token ?: 0L,
    )
    val handlers = buildMap {
        put(ErrorAction.RETRY, onRetry)
        put(ErrorAction.RETRY_LATER, onRetry)
        onLogin?.let { put(ErrorAction.LOGIN, it) }
    }
    val primary = message?.let { notice ->
        pageErrorActions(notice.classification, hasSwitchSourceQuery = false).firstOrNull { it in handlers }
    } ?: ErrorAction.RETRY
    val retryBlocked = rateLimited && countdown.active && isRateLimitRetryAction(primary)
    val label = if (retryBlocked) {
        rateLimitCountdownText(rateLimitCountdownLabel(countdown.remainingSeconds, countdown.approximate)).orEmpty()
    } else if (primary == ErrorAction.RETRY) {
        stringResource(R.string.search_retry_page)
    } else if (rateLimited && primary == ErrorAction.RETRY_LATER) {
        stringResource(R.string.action_retry)
    } else {
        stringResource(primary.labelRes)
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.search_next_page_failed),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.weight(1f),
        )
        RetryButton(
            onClick = handlers.getValue(primary),
            enabled = enabled && !retryBlocked,
            text = label,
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

/** 禁漫在聚合结果里的卡片：封面走禁漫自己的候选域名，跟它列表页一致。 */
@Composable
private fun JmResearchCard(
    item: com.hippo.ehviewer.jm.JmApi.AlbumItem,
    mark: LocalMirrorState,
    onClick: () -> Unit,
) {
    Column(modifier = Modifier.clickable(onClick = onClick)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.72f)
                .clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            AsyncImage(
                model = com.hippo.ehviewer.jm.JmApi.coverCandidates(item.albumId).first(),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
            LocalMarkRow(mark, modifier = Modifier.align(Alignment.TopEnd))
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

/**
 * 订阅这一页所有结果的本地状态，返回 `GalleryKey → 状态`。
 *
 * 数据源是 [LocalMirror.observe]：它挂了收藏变更（`FavouriteStatusRouter`）与下载变更
 * （`DownloadManager.notifyFlow`），用户在详情页点了收藏、或者起了下载，回到列表时
 * 标记会自己变，不需要重进页面。
 *
 * [keys] 变了（加载出新的一页、换了搜索词）就重启一次订阅；key 一样就不重订。
 */
@Composable
private fun rememberLocalMarks(keys: List<GalleryKey>): Map<GalleryKey, LocalMirrorState> {
    var marks by remember { mutableStateOf(emptyMap<GalleryKey, LocalMirrorState>()) }
    LaunchedEffect(keys) {
        if (keys.isEmpty()) {
            marks = emptyMap()
            return@LaunchedEffect
        }
        LocalMirror.observe(keys).collect { marks = it }
    }
    return marks
}

/**
 * 卡片右上角的两个小标：已收藏（心）/ 已下载（箭头）。
 *
 * 刻意做小、半透明底：搜索结果是拿来扫的，标记只在「你已经有了这本」时出现，
 * 没有标记就是最常见的情况，不能让它抢封面和标题的注意力。
 * contentDescription 写死中文，方便冒烟脚本用 uiautomator 认。
 */
@Composable
private fun LocalMarkRow(mark: LocalMirrorState, modifier: Modifier = Modifier) {
    if (!mark.marked) return
    Row(modifier = modifier.padding(4.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        if (mark.favorited) {
            LocalMarkBadge(contentDescription = "已收藏") {
                Icon(
                    imageVector = Icons.Default.Favorite,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(11.dp),
                )
            }
        }
        if (mark.downloaded) {
            LocalMarkBadge(contentDescription = "已下载") {
                Icon(
                    imageVector = Icons.Default.Download,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(11.dp),
                )
            }
        }
    }
}

@Composable
private fun LocalMarkBadge(contentDescription: String, icon: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .size(18.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.88f))
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        icon()
    }
}

@Composable
private fun SourceSectionHeader(source: ResearchSource, state: SourceListState) {
    val hint = when {
        state.items.isNotEmpty() -> stringResource(R.string.search_loaded_count, state.items.size)
        state.loading -> stringResource(R.string.search_searching)
        else -> ""
    }
    SourceHeaderRow(name = source.displayName, hint = hint)
}

@Composable
private fun Centered(content: @Composable () -> Unit) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
}

private fun open(navigator: DestinationsNavigator, item: ResearchItem) {
    when (item.source) {
        ResearchSource.EH -> {
            val info = item.payload as? BaseGalleryInfo ?: return
            with(navigator) { navToDetail(info) }
        }
        ResearchSource.NHENTAI -> navigator.navigate(NhentaiDetailScreenDestination(NhentaiDetailArgs(item.id.toLongOrNull() ?: return)))
        ResearchSource.HITOMI -> navigator.navigate(HitomiDetailScreenDestination(HitomiDetailArgs(item.id)))
        ResearchSource.HTMANGA -> navigator.navigate(HtmangaDetailScreenDestination(HtmangaDetailArgs(item.id)))
        // 哔咔的 id 是 24 位十六进制字符串，详情页直接吃字符串
        ResearchSource.PICACG -> navigator.navigate(PicacgDetailScreenDestination(item.id))
    }
}

@Composable
private fun ResearchCard(item: ResearchItem, mark: LocalMirrorState, onClick: () -> Unit) {
    Column(modifier = Modifier.clickable(onClick = onClick)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.72f)
                .clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            when (item.source) {
                ResearchSource.EH -> {
                    val info = item.payload as? BaseGalleryInfo
                    if (info != null) {
                        AsyncImage(
                            model = requestOf(info),
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                        )
                    }
                }
                ResearchSource.NHENTAI -> {
                    val gallery = item.payload as? NhentaiApi.GalleryItem
                    val url = remember(gallery?.thumbnail) { gallery?.let { NhentaiCdn.thumb(it.thumbnail) } }
                    if (url != null) {
                        AsyncImage(
                            model = url,
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                        )
                    }
                }
                ResearchSource.HITOMI -> {
                    val gallery = item.payload as? SourceGallery
                    HitomiCover(image = gallery?.cover, modifier = Modifier.fillMaxSize())
                }
                ResearchSource.HTMANGA -> {
                    // 绅士漫画的图没有防盗链，直接交给 Coil
                    val gallery = item.payload as? SourceGallery
                    AsyncImage(
                        model = gallery?.cover?.primaryUrl,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                }
                ResearchSource.PICACG -> {
                    // 走 picacg 现有封面组件（Coil）
                    val gallery = item.payload as? SourceGallery
                    PicacgImage(image = gallery?.cover, modifier = Modifier.fillMaxSize())
                }
            }
            SourceBadge(
                label = item.source.label,
                modifier = Modifier.align(Alignment.TopStart).padding(4.dp),
            )
            LocalMarkRow(mark, modifier = Modifier.align(Alignment.TopEnd))
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = item.title,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        val metaText = joinMeta(
            pagesMetaText(
                pages = item.pages,
                chapters = if (item.source == ResearchSource.HTMANGA) item.chapterCount else null,
                pagesUnit = stringResource(R.string.unit_pages),
                chaptersUnit = stringResource(R.string.unit_chapters),
            ),
            item.language,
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

/** 卡片左上角的来源角标。 */
@Composable
private fun SourceBadge(label: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(MaterialTheme.shapes.extraSmall)
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f))
            .padding(horizontal = 5.dp, vertical = 1.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}
