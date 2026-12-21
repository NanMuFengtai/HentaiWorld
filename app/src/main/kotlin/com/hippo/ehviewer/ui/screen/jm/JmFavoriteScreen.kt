package com.hippo.ehviewer.ui.screen.jm

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewModelScope
import coil3.compose.AsyncImage
import com.ehviewer.core.model.SiteKey
import com.hippo.ehviewer.jm.JmApi
import com.hippo.ehviewer.jm.JmAuth
import com.hippo.ehviewer.ui.Screen
import com.hippo.ehviewer.ui.common.PageErrorNotice
import com.hippo.ehviewer.ui.common.UiError
import com.hippo.ehviewer.ui.common.errorLoginHandler
import com.hippo.ehviewer.ui.common.finishedDownloadsHandler
import com.hippo.ehviewer.ui.common.rememberRateLimitRetryBlocked
import com.hippo.ehviewer.ui.common.sourceGridCells
import com.hippo.ehviewer.ui.common.sourceGridContentPadding
import com.hippo.ehviewer.ui.common.sourceGridSpacing
import com.hippo.ehviewer.ui.common.toUiError
import com.hippo.ehviewer.ui.destinations.JmDetailScreenDestination
import com.hippo.ehviewer.ui.destinations.JmLoginScreenDestination
import com.hippo.ehviewer.ui.main.NavigationIcon
import com.hippo.ehviewer.ui.tools.rememberPullRefresh
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.annotation.RootGraph
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import kotlinx.coroutines.launch

private class FavoritePages : androidx.lifecycle.ViewModel() {
    var items by mutableStateOf<List<JmApi.AlbumItem>>(emptyList())
    var page = 0
    var total by mutableStateOf(0)
    var loading by mutableStateOf(false)
    var error by mutableStateOf<UiError?>(null)
    var loadedOnce by mutableStateOf(false)

    fun load(reset: Boolean = false) {
        if (loading || !JmAuth.loggedIn) return
        val user = JmAuth.user
        val next = if (reset) 1 else page + 1
        loading = true
        error = null
        viewModelScope.launch {
            try {
                com.hippo.ehviewer.ui.main.sectionRequest("jm-favorites", next)
                val result = JmApi.favorites(next)
                if (user != JmAuth.user) return@launch
                items = (if (reset) result.list else items + result.list).distinctBy { it.id }
                page = next
                total = result.total
                error = null
                loadedOnce = true
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e.toUiError(e.message ?: "载入失败")
            } finally {
                loading = false
            }
        }
    }
}

/** 我的收藏：登录后从 /favorite 拉，三列网格 + 滚动加载。 */
@Destination<RootGraph>
@Composable
fun AnimatedVisibilityScope.JmFavoriteScreen(navigator: DestinationsNavigator) = Screen(navigator) {
    val gridState = rememberLazyGridState()
    val headerReset = com.hippo.ehviewer.ui.main.rememberHeaderRefreshReset()
    com.hippo.ehviewer.ui.main.SourcePagerScrollToTopEffect { gridState.scrollToItem(0) }
    val vm = androidx.lifecycle.viewmodel.compose.viewModel(key = "jm-favorites:${JmAuth.user?.uid}") { FavoritePages() }
    val items = vm.items
    val total = vm.total
    val error = vm.error
    val loading = vm.loading
    val loadedOnce = vm.loadedOnce || error != null
    val loggedIn = JmAuth.loggedIn
    val retryBlocked = rememberRateLimitRetryBlocked(error)
    val retryBlockedState = rememberUpdatedState(retryBlocked)
    LaunchedEffect(vm) {
        if (!vm.loadedOnce) vm.load()
    }
    LaunchedEffect(gridState, vm) {
        snapshotFlow { gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1 }
            .collect { last ->
                if (!retryBlockedState.value && last >= 0 && last >= vm.items.size - 6 && vm.items.size < vm.total) {
                    vm.load()
                }
            }
    }

    val hostPadding = com.hippo.ehviewer.ui.main.LocalSourcePagerHostPadding.current
    // 下拉指示器只跟「用户拉过」走，不直接绑 loading；带 8 秒上限，卡住时不会一直转。
    val pullRefresh = rememberPullRefresh(
        isLoading = { vm.loading },
        onRefresh = {
            if (!retryBlocked) {
                headerReset.request()
                vm.load(reset = true)
            }
        },
    )
    Scaffold(
        topBar = {
            if (hostPadding == null) {
                TopAppBar(
                    title = { Text(if (total > 0) "我的收藏（$total）" else "我的收藏") },
                    navigationIcon = { NavigationIcon() },
                )
            }
        },
    ) { standalonePadding ->
        val padding = hostPadding ?: standalonePadding
        PullToRefreshBox(isRefreshing = pullRefresh.isRefreshing, onRefresh = pullRefresh::refresh, modifier = Modifier.padding(padding).fillMaxSize()) {
            when {
                !loggedIn -> Column(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("登录后才能看收藏", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = { navigator.navigate(JmLoginScreenDestination) }) {
                        Text("去登录")
                    }
                }
                items.isEmpty() && loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                items.isEmpty() && loadedOnce -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    if (error != null) {
                        PageErrorNotice(
                            raw = error.message,
                            rateLimited = error.rateLimited,
                            retryAfterSeconds = error.retryAfterSeconds,
                            rateLimitKey = error,
                            onRetry = { vm.load(reset = true) },
                            onBack = if (hostPadding == null) ({ navigator.popBackStack() }) else null,
                            onLogin = errorLoginHandler(navigator, SiteKey.JM),
                            onViewDownloads = finishedDownloadsHandler(navigator),
                            modifier = Modifier.padding(24.dp),
                        )
                    } else {
                        Text("还没有收藏")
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
                    items(items, key = { it.id }) { item ->
                        FavoriteCard(item) {
                            navigator.navigate(JmDetailScreenDestination(JmDetailArgs(item.albumId)))
                        }
                    }
                    if (loading) {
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
private fun FavoriteCard(item: JmApi.AlbumItem, onClick: () -> Unit) {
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
