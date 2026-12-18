package com.hippo.ehviewer.ui.screen.unified

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ehviewer.core.model.SiteKey
import com.ehviewer.core.source.SourceImage
import com.ehviewer.core.source.hitomi.HitomiSource
import com.hippo.ehviewer.Sites
import com.hippo.ehviewer.client.keyToUrl
import com.hippo.ehviewer.error.ErrorContext
import com.hippo.ehviewer.error.ErrorMapper
import com.hippo.ehviewer.history.UnifiedHistory
import com.hippo.ehviewer.history.UnifiedHistoryEntry
import com.hippo.ehviewer.history.resolveHistoryCover
import com.hippo.ehviewer.ui.DrawerHandle
import com.hippo.ehviewer.ui.LocalSnackBarHostState
import com.hippo.ehviewer.ui.Screen
import com.hippo.ehviewer.ui.common.ErrorNotice
import com.hippo.ehviewer.ui.common.LocalizedErrorNotice
import com.hippo.ehviewer.ui.common.SourceFilterChips
import com.hippo.ehviewer.ui.main.NavigationIcon
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.annotation.RootGraph
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * 合并历史：六源的阅读记录合成一张列表，每行带源标记，可按源筛。
 *
 * 数据来自 `UnifiedHistory`（只读聚合，各源仍读自己那份存储）。
 */
@Destination<RootGraph>
@Composable
fun AnimatedVisibilityScope.UnifiedHistoryScreen(navigator: DestinationsNavigator) = Screen(navigator) {
    DrawerHandle(true)
    var selected by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var entries by remember { mutableStateOf<List<UnifiedHistoryEntry>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val snackbarHostState = LocalSnackBarHostState.current

    LaunchedEffect(selected) {
        loading = true
        error = null
        try {
            // hitomi / 绅士漫画只有进度没有历史：先拿进度表的旧记录补一层，否则这版之前读的全看不见
            try {
                UnifiedHistory.backfillProgressHistory()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                com.hippo.ehviewer.util.AppLog.w("UnifiedHistory", "补历史失败", e)
            }
            entries = UnifiedHistory.recent(
                offset = 0,
                limit = 300,
                sources = selected.map { Sites.keyOf(it) }.toSet().ifEmpty { null },
            )
        } catch (e: CancellationException) {
            // 快速切过滤器会取消旧请求；别把取消失败写成页面错误盖住新筛选的结果
            throw e
        } catch (e: Exception) {
            error = e.message ?: "读取历史失败"
        }
        loading = false
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(id = com.ehviewer.core.i18n.R.string.history)) },
                navigationIcon = { NavigationIcon() },
            )
        },
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {
            SourceFilterChips(
                selected = selected,
                onToggle = { site ->
                    selected = if (site in selected) selected - site else selected + site
                },
                onClear = { selected = emptySet() },
            )
            Box(modifier = Modifier.fillMaxSize()) {
                when {
                    loading -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                    error != null -> LocalizedErrorNotice(
                        raw = error,
                        modifier = Modifier.align(Alignment.Center).padding(24.dp),
                    )
                    entries.isEmpty() -> UnifiedEmpty("还没有阅读记录")
                    else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(entries, key = { it.key }) { entry ->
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
                            UnifiedRow(
                                site = entry.siteIndex,
                                title = entry.title,
                                subtitle = buildString {
                                    if (entry.total > 0) {
                                        append("第 ")
                                        append((entry.page + 1).coerceAtMost(entry.total))
                                        append("/")
                                        append(entry.total)
                                        append(" 页")
                                    } else {
                                        append("未记录进度")
                                    }
                                    humanTime(entry.updatedAt / 1000).takeIf { it.isNotBlank() }?.let {
                                        append(" · ")
                                        append(it)
                                    }
                                },
                                coverUrl = coverUrl,
                                coverImage = coverImage,
                                onClick = {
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
                                },
                            )
                            UnifiedRowDivider()
                        }
                    }
                }
            }
        }
    }
}
