package com.hippo.ehviewer.ui.screen.unified

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ehviewer.core.i18n.R
import com.ehviewer.core.model.BaseGalleryInfo
import com.ehviewer.core.model.SiteKey
import com.ehviewer.core.source.SourceImage
import com.ehviewer.core.source.hitomi.HitomiSource
import com.hippo.ehviewer.Sites
import com.hippo.ehviewer.client.keyToUrl
import com.hippo.ehviewer.history.HistoryEmptyState
import com.hippo.ehviewer.history.HistoryTimeGroup
import com.hippo.ehviewer.history.UnifiedHistory
import com.hippo.ehviewer.history.UnifiedHistoryEntry
import com.hippo.ehviewer.history.groupHistoryEntries
import com.hippo.ehviewer.history.historyClearSummary
import com.hippo.ehviewer.history.historyEmptyState
import com.hippo.ehviewer.history.historyTimeText
import com.hippo.ehviewer.history.resolveHistoryCover
import com.hippo.ehviewer.ui.DrawerHandle
import com.hippo.ehviewer.ui.LocalSnackBarHostState
import com.hippo.ehviewer.ui.Screen
import com.hippo.ehviewer.ui.common.LocalizedErrorNotice
import com.hippo.ehviewer.ui.common.PageErrorNotice
import com.hippo.ehviewer.ui.common.SourceFilterChips
import com.hippo.ehviewer.ui.common.sourceNameRes
import com.hippo.ehviewer.ui.main.NavigationIcon
import com.hippo.ehviewer.ui.navToReader
import com.hippo.ehviewer.ui.tools.readerEntryPage
import com.hippo.ehviewer.util.AppLog
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.annotation.RootGraph
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val HISTORY_PAGE_LIMIT = 300

/**
 * 统一历史（六源只读聚合）：顶栏搜索/清空、来源筛选、时间分组、行内继续阅读。
 *
 * 来源筛选是页面会话状态，不写 `Settings.contentSource`；清空按当前筛选范围调用
 * `UnifiedHistory.clear(source)` / `clearAll()`，只删历史，不动进度/收藏/下载/搜索历史。
 */
@Destination<RootGraph>
@Composable
fun AnimatedVisibilityScope.UnifiedHistoryScreen(navigator: DestinationsNavigator) = Screen(navigator) {
    DrawerHandle(true)
    // 来源筛选为单选，存选中站点索引（-1 = 全部）；进详情/阅读器返回后保留本页筛选与搜索词。
    var selectedSite by rememberSaveable { mutableStateOf(-1) }
    val selected = remember(selectedSite) {
        if (selectedSite >= 0) setOf(selectedSite) else emptySet()
    }
    var query by rememberSaveable { mutableStateOf("") }
    var searchExpanded by rememberSaveable { mutableStateOf(false) }
    var focusSearchRequest by remember { mutableStateOf(false) }
    var entries by remember { mutableStateOf<List<UnifiedHistoryEntry>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var totalCount by remember { mutableStateOf(0) }
    var sourceCount by remember { mutableStateOf(0) }
    var loadTrigger by remember { mutableStateOf(0) }
    var showClearDialog by remember { mutableStateOf(false) }
    var clearing by remember { mutableStateOf(false) }
    var clearError by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val snackbarHostState = LocalSnackBarHostState.current
    val selectedSource = selectedSite.takeIf { it >= 0 }
    val keyword = query.trim()
    val focusRequester = remember { FocusRequester() }
    val clearSummary = remember(selectedSource, totalCount, sourceCount) {
        historyClearSummary(selectedSource, totalCount, sourceCount)
    }

    LaunchedEffect(searchExpanded, focusSearchRequest) {
        if (searchExpanded && focusSearchRequest) {
            runCatching { focusRequester.requestFocus() }
            focusSearchRequest = false
        }
    }

    // 进入页面只补一次 hitomi/绅士漫画的旧进度历史；清空后不重复补（clear-marks 仍在）。
    LaunchedEffect(Unit) {
        try {
            UnifiedHistory.backfillProgressHistory()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w("UnifiedHistory", "补历史失败", e)
        }
        loadTrigger += 1
    }

    LaunchedEffect(selected, keyword, loadTrigger) {
        if (loadTrigger == 0) return@LaunchedEffect
        loading = true
        error = null
        try {
            if (keyword.isNotBlank()) delay(200)
            val keys = selected.map { Sites.keyOf(it) }.toSet().ifEmpty { null }
            val list = if (keyword.isBlank()) {
                UnifiedHistory.recent(offset = 0, limit = HISTORY_PAGE_LIMIT, sources = keys)
            } else {
                UnifiedHistory.search(keyword, offset = 0, limit = HISTORY_PAGE_LIMIT, sources = keys)
            }
            val all = UnifiedHistory.count(null)
            val filtered = if (keys == null) all else UnifiedHistory.count(keys)
            entries = list
            totalCount = all
            sourceCount = filtered
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.message ?: "读取历史失败"
        }
        loading = false
    }

    val selectedSourceName = selectedSource?.let { stringResource(sourceNameRes(it)) }
    val clearAllMessage = stringResource(R.string.history_cleared_all)
    val clearSourceMessage = selectedSourceName?.let { stringResource(R.string.history_cleared_source, it) }
    val clearHistory: (Boolean) -> Unit = clearHistory@{ clearAllSources ->
        if (clearing) return@clearHistory
        val targetSource = selectedSource
        clearing = true
        scope.launch {
            try {
                val message = if (clearAllSources || targetSource == null) {
                    UnifiedHistory.clearAll()
                    clearAllMessage
                } else {
                    UnifiedHistory.clear(Sites.keyOf(targetSource))
                    clearSourceMessage ?: clearAllMessage
                }
                loading = true
                loadTrigger += 1
                showClearDialog = false
                // 清空已完成就释放锁，不把 Snackbar 展示时长算进「清空中」。
                clearing = false
                snackbarHostState.showSnackbar(message)
            } catch (e: CancellationException) {
                clearing = false
                throw e
            } catch (e: Throwable) {
                showClearDialog = false
                clearing = false
                clearError = e.message ?: "清空历史失败"
            } finally {
                clearing = false
            }
        }
    }
    val openDetail: (UnifiedHistoryEntry) -> Unit = { entry ->
        if (!navigator.openUnifiedDetail(
                site = entry.siteIndex,
                galleryId = entry.galleryId,
                gid = entry.gid,
                token = entry.token,
            )
        ) {
            scope.launch {
                snackbarHostState.showSnackbar("缺少访问令牌，请重新同步或进站内收藏")
            }
        }
    }
    val continueReading: (UnifiedHistoryEntry) -> Unit = { entry ->
        val startPage = if (entry.hasProgress) readerEntryPage(entry.page, entry.total) else 0
        // 复用 1.0.303 的 navToReader 起页/章节语义；gidText 保留哔咔完整 24 位 id。
        val info = BaseGalleryInfo(
            site = entry.source,
            gid = entry.gid,
            gidText = entry.galleryId,
            token = entry.token.orEmpty(),
            title = entry.title,
            pages = entry.total,
        )
        with(navigator) { navToReader(info, startPage) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(R.string.history)) },
                navigationIcon = { NavigationIcon() },
                actions = {
                    IconButton(
                        onClick = {
                            if (searchExpanded) {
                                searchExpanded = false
                                val hadKeyword = keyword.isNotBlank()
                                query = ""
                                if (hadKeyword) loading = true
                            } else {
                                searchExpanded = true
                                focusSearchRequest = true
                            }
                        },
                    ) {
                        Icon(
                            imageVector = if (searchExpanded) Icons.Default.Close else Icons.Default.Search,
                            contentDescription = stringResource(
                                if (searchExpanded) R.string.history_close_search else R.string.history_search,
                            ),
                        )
                    }
                    TextButton(
                        onClick = { showClearDialog = true },
                        enabled = totalCount > 0 && !loading && !clearing,
                    ) {
                        Text(text = stringResource(R.string.history_clear))
                    }
                },
            )
        },
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {
            if (searchExpanded) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { newQuery ->
                        val keywordChanged = newQuery.trim() != keyword
                        query = newQuery
                        if (keywordChanged) loading = true
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .focusRequester(focusRequester),
                    placeholder = { Text(text = stringResource(R.string.history_search_placeholder)) },
                    leadingIcon = { Icon(imageVector = Icons.Default.Search, contentDescription = null) },
                    trailingIcon = if (query.isNotEmpty()) {
                        {
                            IconButton(onClick = {
                                val hadKeyword = keyword.isNotBlank()
                                query = ""
                                if (hadKeyword) loading = true
                            }) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = stringResource(R.string.history_clear_search),
                                )
                            }
                        }
                    } else {
                        null
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                )
            }
            SourceFilterChips(
                selected = selected,
                onToggle = { site ->
                    // 历史清空范围按「全部 / 某一个来源」设计：这里单选，再点当前源回到全部。
                    selectedSite = if (selectedSite == site) -1 else site
                    loading = true
                },
                onClear = {
                    if (selectedSite >= 0) {
                        selectedSite = -1
                        loading = true
                    }
                },
                allLabel = stringResource(R.string.history_all_sources),
            )
            Box(modifier = Modifier.fillMaxSize()) {
                when {
                    loading -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                    error != null -> PageErrorNotice(
                        raw = error,
                        onRetry = { loadTrigger += 1 },
                        onBack = { navigator.popBackStack() },
                        modifier = Modifier.align(Alignment.Center).padding(24.dp),
                    )
                    else -> {
                        val empty = historyEmptyState(entries.size, keyword, selectedSource, totalCount)
                        if (empty != null) {
                            when (empty) {
                                HistoryEmptyState.ALL_EMPTY -> HistoryEmptyStateView(
                                    title = stringResource(R.string.history_empty_title),
                                    summary = stringResource(R.string.history_empty_summary),
                                )
                                HistoryEmptyState.SOURCE_EMPTY -> HistoryEmptyStateView(
                                    title = selectedSourceName?.let {
                                        stringResource(R.string.history_source_empty, it)
                                    } ?: stringResource(R.string.history_empty_title),
                                    actionLabel = stringResource(R.string.history_show_all_sources),
                                    onAction = {
                                        selectedSite = -1
                                        loading = true
                                    },
                                )
                                HistoryEmptyState.SEARCH_EMPTY -> HistoryEmptyStateView(
                                    title = stringResource(R.string.history_no_search_result),
                                    actionLabel = stringResource(R.string.history_clear_search),
                                    onAction = {
                                        query = ""
                                        loading = true
                                    },
                                )
                            }
                        } else {
                            val nowMillis = remember(entries) { System.currentTimeMillis() }
                            if (keyword.isBlank()) {
                                val sections = remember(entries, nowMillis) {
                                    groupHistoryEntries(entries, nowMillis)
                                }
                                LazyColumn(modifier = Modifier.fillMaxSize()) {
                                    sections.forEach { section ->
                                        item(key = "history-group-${section.group.name}") {
                                            Text(
                                                text = stringResource(historyGroupTitleRes(section.group)),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
                                            )
                                        }
                                        items(section.entries, key = { it.key }) { entry ->
                                            HistoryEntryItem(
                                                entry = entry,
                                                nowMillis = nowMillis,
                                                yesterdayLabel = stringResource(R.string.yesterday),
                                                onClick = { openDetail(entry) },
                                                onContinue = { continueReading(entry) },
                                            )
                                            UnifiedRowDivider()
                                        }
                                    }
                                }
                            } else {
                                LazyColumn(modifier = Modifier.fillMaxSize()) {
                                    items(entries, key = { it.key }) { entry ->
                                        HistoryEntryItem(
                                            entry = entry,
                                            nowMillis = nowMillis,
                                            yesterdayLabel = stringResource(R.string.yesterday),
                                            onClick = { openDetail(entry) },
                                            onContinue = { continueReading(entry) },
                                        )
                                        UnifiedRowDivider()
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { if (!clearing) showClearDialog = false },
            title = { Text(text = stringResource(R.string.history_clear_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (clearSummary.singleSource) {
                            stringResource(R.string.history_clear_source_body, selectedSourceName.orEmpty())
                        } else {
                            stringResource(R.string.history_clear_all_body, Sites.all.size, clearSummary.totalCount)
                        },
                    )
                    if (clearSummary.singleSource) {
                        TextButton(
                            onClick = { clearHistory(true) },
                            enabled = clearSummary.canClearAll && !clearing,
                            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.history_clear_all_sources_action,
                                    clearSummary.totalCount,
                                ),
                            )
                        }
                    }
                }
            },
            confirmButton = {
                if (clearSummary.singleSource) {
                    TextButton(
                        onClick = { clearHistory(false) },
                        enabled = clearSummary.sourceCount > 0 && !clearing,
                    ) {
                        Text(
                            text = stringResource(
                                R.string.history_clear_source_action,
                                selectedSourceName.orEmpty(),
                                clearSummary.sourceCount,
                            ),
                        )
                    }
                } else {
                    TextButton(
                        onClick = { clearHistory(true) },
                        enabled = clearSummary.totalCount > 0 && !clearing,
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) {
                        Text(text = stringResource(R.string.history_clear_all_confirm))
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }, enabled = !clearing) {
                    Text(text = stringResource(R.string.history_cancel))
                }
            },
        )
    }

    clearError?.let { raw ->
        AlertDialog(
            onDismissRequest = { clearError = null },
            title = { Text(text = stringResource(R.string.history_clear_title)) },
            text = { LocalizedErrorNotice(raw = raw) },
            confirmButton = {
                TextButton(onClick = { clearError = null }) {
                    Text(text = stringResource(R.string.history_cancel))
                }
            },
        )
    }
}

@Composable
private fun HistoryEntryItem(
    entry: UnifiedHistoryEntry,
    nowMillis: Long,
    yesterdayLabel: String,
    onClick: () -> Unit,
    onContinue: () -> Unit,
) {
    val needsCover = entry.coverUrl.isNullOrBlank() &&
        entry.thumbKey.isNullOrBlank() &&
        (entry.source == SiteKey.HITOMI || entry.source == SiteKey.HTMANGA)
    val resolvedCover by produceState<SourceImage?>(
        initialValue = null,
        key1 = entry.key,
        key2 = needsCover,
    ) {
        if (needsCover) value = resolveHistoryCover(entry)
    }
    val coverUrl = resolvedCover?.primaryUrl
        ?: entry.coverUrl
        ?: entry.thumbKey?.let(::keyToUrl)
    val coverImage = resolvedCover?.takeIf { it.headers.isNotEmpty() }
        ?: entry.coverUrl?.takeIf { entry.source == SiteKey.HITOMI }?.let {
            SourceImage(urls = listOf(it), headers = HitomiSource.imageHeaders())
        }
    UnifiedHistoryRow(
        entry = entry,
        coverUrl = coverUrl,
        coverImage = coverImage,
        timeText = historyTimeText(entry.updatedAt, nowMillis, yesterdayLabel = yesterdayLabel),
        onClick = onClick,
        onContinue = onContinue,
    )
}

@Composable
private fun HistoryEmptyStateView(
    title: String,
    summary: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        if (!summary.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = summary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        if (actionLabel != null && onAction != null) {
            Spacer(modifier = Modifier.height(12.dp))
            TextButton(onClick = onAction, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(text = actionLabel)
            }
        }
    }
}

private fun historyGroupTitleRes(group: HistoryTimeGroup): Int = when (group) {
    HistoryTimeGroup.TODAY -> R.string.history_group_today
    HistoryTimeGroup.YESTERDAY -> R.string.yesterday
    HistoryTimeGroup.RECENT_SEVEN_DAYS -> R.string.history_group_recent_seven_days
    HistoryTimeGroup.EARLIER -> R.string.history_group_earlier
}
